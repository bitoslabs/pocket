use std::path::Path;
use std::sync::Mutex;

use pocketzap_domain::{owner_visible, OutboxEntry, SyncEntity};
use rusqlite::{params, Connection, OptionalExtension};

use crate::{StorageError, StoreRepository, StoredRecord};

const SCHEMA_SQL: &str = r#"
PRAGMA journal_mode = WAL;
PRAGMA synchronous = NORMAL;
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS entities (
    entity TEXT NOT NULL,
    id TEXT NOT NULL,
    owner TEXT NOT NULL,
    updated_at INTEGER NOT NULL,
    payload_json TEXT NOT NULL,
    PRIMARY KEY (entity, id)
);

CREATE INDEX IF NOT EXISTS idx_entities_entity_owner
    ON entities (entity, owner, updated_at DESC);

CREATE TABLE IF NOT EXISTS outbox (
    id TEXT PRIMARY KEY,
    entity TEXT NOT NULL,
    entity_id TEXT NOT NULL,
    owner TEXT NOT NULL,
    state TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    entry_json TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_outbox_state_owner
    ON outbox (state, owner, created_at ASC);

CREATE TABLE IF NOT EXISTS meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
"#;

pub struct SqliteStoreRepository {
    conn: Mutex<Connection>,
}

impl SqliteStoreRepository {
    pub fn open(path: &Path) -> Result<Self, StorageError> {
        let conn = Connection::open(path)?;
        conn.execute_batch(SCHEMA_SQL)?;
        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    pub fn open_in_memory() -> Result<Self, StorageError> {
        let conn = Connection::open_in_memory()?;
        conn.execute_batch(SCHEMA_SQL)?;
        Ok(Self {
            conn: Mutex::new(conn),
        })
    }
}

impl StoreRepository for SqliteStoreRepository {
    fn put_record(&self, record: StoredRecord) -> Result<(), StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        let payload_json = serde_json::to_string(&record.payload)?;
        conn.execute(
            "INSERT INTO entities (entity, id, owner, updated_at, payload_json)
             VALUES (?1, ?2, ?3, ?4, ?5)
             ON CONFLICT(entity, id) DO UPDATE SET
               owner = excluded.owner,
               updated_at = excluded.updated_at,
               payload_json = excluded.payload_json",
            params![
                record.entity.as_str(),
                record.id,
                record.owner,
                record.updated_at,
                payload_json
            ],
        )?;
        Ok(())
    }

    fn get_record(
        &self,
        entity: SyncEntity,
        id: &str,
    ) -> Result<Option<StoredRecord>, StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        let row: Option<(String, i64, String)> = conn
            .query_row(
                "SELECT owner, updated_at, payload_json FROM entities WHERE entity = ?1 AND id = ?2",
                params![entity.as_str(), id],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
            )
            .optional()?;
        match row {
            Some((owner, updated_at, payload_json)) => Ok(Some(StoredRecord {
                entity,
                id: id.to_string(),
                owner,
                updated_at,
                payload: serde_json::from_str(&payload_json)?,
            })),
            None => Ok(None),
        }
    }

    fn delete_record(&self, entity: SyncEntity, id: &str) -> Result<(), StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        conn.execute(
            "DELETE FROM entities WHERE entity = ?1 AND id = ?2",
            params![entity.as_str(), id],
        )?;
        Ok(())
    }

    fn list_records(
        &self,
        entity: SyncEntity,
        active_owner: &str,
    ) -> Result<Vec<StoredRecord>, StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        let mut stmt = conn.prepare(
            "SELECT id, owner, updated_at, payload_json
             FROM entities
             WHERE entity = ?1
             ORDER BY updated_at DESC",
        )?;
        let rows = stmt.query_map(params![entity.as_str()], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, i64>(2)?,
                r.get::<_, String>(3)?,
            ))
        })?;

        let mut out = Vec::new();
        for row in rows {
            let (id, owner, updated_at, payload_json) = row?;
            if owner_visible(Some(&owner), active_owner) {
                out.push(StoredRecord {
                    entity,
                    id,
                    owner,
                    updated_at,
                    payload: serde_json::from_str(&payload_json)?,
                });
            }
        }
        Ok(out)
    }

    fn put_outbox(&self, entry: OutboxEntry) -> Result<(), StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        let entry_json = serde_json::to_string(&entry)?;
        let state_str = serde_json::to_string(&entry.state)?;
        conn.execute(
            "INSERT INTO outbox (id, entity, entity_id, owner, state, created_at, entry_json)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)
             ON CONFLICT(id) DO UPDATE SET
               state = excluded.state,
               entry_json = excluded.entry_json",
            params![
                entry.id,
                entry.entity.as_str(),
                entry.entity_id,
                entry.owner,
                state_str.trim_matches('"'),
                entry.created_at,
                entry_json
            ],
        )?;
        Ok(())
    }

    fn delete_outbox(&self, id: &str) -> Result<(), StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        conn.execute("DELETE FROM outbox WHERE id = ?1", params![id])?;
        Ok(())
    }

    fn list_outbox(&self) -> Result<Vec<OutboxEntry>, StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        let mut stmt = conn.prepare("SELECT entry_json FROM outbox ORDER BY created_at ASC")?;
        let rows = stmt.query_map([], |r| r.get::<_, String>(0))?;
        let mut out = Vec::new();
        for row in rows {
            out.push(serde_json::from_str(&row?)?);
        }
        Ok(out)
    }

    fn put_meta(&self, key: &str, value: &str) -> Result<(), StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        conn.execute(
            "INSERT INTO meta (key, value) VALUES (?1, ?2)
             ON CONFLICT(key) DO UPDATE SET value = excluded.value",
            params![key, value],
        )?;
        Ok(())
    }

    fn get_meta(&self, key: &str) -> Result<Option<String>, StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        Ok(conn
            .query_row("SELECT value FROM meta WHERE key = ?1", params![key], |r| {
                r.get(0)
            })
            .optional()?)
    }

    fn clear_all(&self) -> Result<(), StorageError> {
        let conn = self
            .conn
            .lock()
            .map_err(|_| StorageError::Lock("sqlite mutex".into()))?;
        conn.execute_batch(
            "DELETE FROM outbox;
             DELETE FROM entities;
             DELETE FROM meta;
             VACUUM;",
        )?;
        // Fold and truncate the WAL so erased rows do not linger in the side file.
        let _ = conn.execute_batch("PRAGMA wal_checkpoint(TRUNCATE);");
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn sqlite_roundtrip_and_owner_isolation() {
        let repo = SqliteStoreRepository::open_in_memory().unwrap();
        repo.put_record(StoredRecord {
            entity: SyncEntity::Transaction,
            id: "tx_1".into(),
            owner: "guest".into(),
            updated_at: 100,
            payload: json!({"id": "tx_1", "amount": 500}),
        })
        .unwrap();
        repo.put_record(StoredRecord {
            entity: SyncEntity::Transaction,
            id: "tx_2".into(),
            owner: "npub_alice".into(),
            updated_at: 200,
            payload: json!({"id": "tx_2", "amount": 900}),
        })
        .unwrap();

        let guest_rows = repo.list_records(SyncEntity::Transaction, "guest").unwrap();
        assert_eq!(guest_rows.len(), 1);
        assert_eq!(guest_rows[0].id, "tx_1");

        let alice_rows = repo
            .list_records(SyncEntity::Transaction, "npub_alice")
            .unwrap();
        assert_eq!(alice_rows.len(), 1);
        assert_eq!(alice_rows[0].id, "tx_2");
    }

    #[test]
    fn clear_all_wipes_records_and_meta() {
        let repo = SqliteStoreRepository::open_in_memory().unwrap();
        repo.put_record(StoredRecord {
            entity: SyncEntity::Transaction,
            id: "tx_1".into(),
            owner: "guest".into(),
            updated_at: 100,
            payload: json!({"id": "tx_1", "amount": 500}),
        })
        .unwrap();
        repo.put_meta("relays", "[]").unwrap();

        repo.clear_all().unwrap();

        assert!(repo
            .get_record(SyncEntity::Transaction, "tx_1")
            .unwrap()
            .is_none());
        assert!(repo.get_meta("relays").unwrap().is_none());
        assert!(repo
            .list_records(SyncEntity::Transaction, "guest")
            .unwrap()
            .is_empty());
        assert!(repo.list_outbox().unwrap().is_empty());
    }
}
