//! `pocketzap-sync`: Offline-first Outbox coalescing, exponential backoff retry,
//! last-write-wins (LWW) remote merge with tombstones, and guest-to-account claim.

use std::sync::Arc;

use pocketzap_domain::{OutboxEntry, OutboxOp, OutboxState, SyncEntity, SyncEnvelope, GUEST_OWNER};
use pocketzap_storage::{StorageError, StoreRepository, StoredRecord};
use serde_json::Value;
use thiserror::Error;

pub const MAX_ATTEMPTS: u32 = 8;
pub const RETRY_BASE_MS: i64 = 5_000;
pub const RETRY_MAX_MS: i64 = 5 * 60 * 1_000;

#[derive(Debug, Error)]
pub enum SyncError {
    #[error("storage error: {0}")]
    Storage(#[from] StorageError),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MergeOutcome {
    AppliedUpsert,
    AppliedDelete,
    IgnoredStale,
}

/// Compute exponential retry delay (5s doubling, capped at 5m).
pub fn next_retry_delay_ms(attempts: u32) -> i64 {
    let shift = attempts.saturating_sub(1).min(20);
    let backoff = RETRY_BASE_MS.saturating_mul(1_i64 << shift);
    backoff.min(RETRY_MAX_MS)
}

pub struct SyncEngine {
    store: Arc<dyn StoreRepository>,
}

#[derive(Debug, Clone)]
pub struct EnqueueMutation<'a> {
    pub entity: SyncEntity,
    pub entity_id: &'a str,
    pub op: OutboxOp,
    pub owner: &'a str,
    pub payload: Option<Value>,
    pub updated_at: i64,
    pub now_ms: i64,
}

impl SyncEngine {
    pub fn new(store: Arc<dyn StoreRepository>) -> Self {
        Self { store }
    }

    /// Enqueue a local mutation, coalescing any superseded entry for the same `(entity, entity_id, owner)`.
    pub fn enqueue(&self, m: EnqueueMutation<'_>) -> Result<OutboxEntry, SyncError> {
        let existing = self.store.list_outbox()?;
        for stale in existing
            .into_iter()
            .filter(|e| e.entity == m.entity && e.entity_id == m.entity_id && e.owner == m.owner)
        {
            self.store.delete_outbox(&stale.id)?;
        }

        let entry = OutboxEntry {
            id: format!("out_{}_{}_{}", m.now_ms, m.entity.as_str(), m.entity_id),
            entity: m.entity,
            entity_id: m.entity_id.to_string(),
            op: m.op,
            owner: m.owner.to_string(),
            payload: m.payload,
            updated_at: m.updated_at,
            state: OutboxState::Pending,
            attempts: 0,
            next_attempt_at: None,
            last_error: None,
            event_id: None,
            created_at: m.now_ms,
        };
        self.store.put_outbox(entry.clone())?;
        Ok(entry)
    }

    /// Pending outbox entries ready for delivery for `owner` at `now_ms`.
    pub fn due_pending(&self, owner: &str, now_ms: i64) -> Result<Vec<OutboxEntry>, SyncError> {
        let all = self.store.list_outbox()?;
        Ok(all
            .into_iter()
            .filter(|e| {
                e.owner == owner
                    && e.state == OutboxState::Pending
                    && e.next_attempt_at.is_none_or(|ts| ts <= now_ms)
            })
            .collect())
    }

    pub fn mark_published(
        &self,
        mut entry: OutboxEntry,
        event_id: String,
    ) -> Result<(), SyncError> {
        entry.state = OutboxState::Done;
        entry.last_error = None;
        entry.event_id = Some(event_id);
        self.store.put_outbox(entry)?;
        Ok(())
    }

    pub fn mark_failed(
        &self,
        mut entry: OutboxEntry,
        error_msg: String,
        now_ms: i64,
    ) -> Result<OutboxEntry, SyncError> {
        entry.attempts += 1;
        entry.last_error = Some(error_msg);
        entry.state = if entry.attempts >= MAX_ATTEMPTS {
            OutboxState::Failed
        } else {
            OutboxState::Pending
        };
        entry.next_attempt_at = Some(now_ms + next_retry_delay_ms(entry.attempts));
        self.store.put_outbox(entry.clone())?;
        Ok(entry)
    }

    /// Last-write-wins merge for an incoming NIP-78 `SyncEnvelope`.
    pub fn merge_remote_envelope(
        &self,
        owner: &str,
        envelope: SyncEnvelope,
    ) -> Result<MergeOutcome, SyncError> {
        let local = self.store.get_record(envelope.entity, &envelope.id)?;
        if let Some(existing) = local {
            if existing.updated_at >= envelope.updated_at {
                return Ok(MergeOutcome::IgnoredStale);
            }
        }

        if envelope.deleted {
            self.store.delete_record(envelope.entity, &envelope.id)?;
            return Ok(MergeOutcome::AppliedDelete);
        }

        let mut payload = match envelope.data {
            Some(Value::Object(map)) => Value::Object(map),
            _ => Value::Object(serde_json::Map::new()),
        };
        if let Some(obj) = payload.as_object_mut() {
            obj.insert("id".into(), Value::String(envelope.id.clone()));
            obj.insert("owner".into(), Value::String(owner.to_string()));
            obj.insert("updatedAt".into(), Value::Number(envelope.updated_at.into()));
        }
        self.store.put_record(StoredRecord {
            entity: envelope.entity,
            id: envelope.id,
            owner: owner.to_string(),
            updated_at: envelope.updated_at,
            payload,
        })?;
        Ok(MergeOutcome::AppliedUpsert)
    }

    /// Claim all `guest` records into `account_pubkey` on login and queue them for sync.
    pub fn claim_guest_records(
        &self,
        account_pubkey: &str,
        now_ms: i64,
    ) -> Result<usize, SyncError> {
        let entities = [
            SyncEntity::Transaction,
            SyncEntity::Budget,
            SyncEntity::Category,
            SyncEntity::Recurring,
            SyncEntity::Journal,
            SyncEntity::Account,
            SyncEntity::Asset,
            SyncEntity::Preferences,
            SyncEntity::Goal,
        ];
        let mut claimed = 0usize;
        for entity in entities {
            let guest_rows = self.store.list_records(entity, GUEST_OWNER)?;
            for mut row in guest_rows {
                row.owner = account_pubkey.to_string();
                row.updated_at = now_ms;
                if let Some(obj) = row.payload.as_object_mut() {
                    obj.insert("owner".into(), Value::String(account_pubkey.to_string()));
                    obj.insert("updatedAt".into(), Value::Number(now_ms.into()));
                }
                let id = row.id.clone();
                let payload = row.payload.clone();
                self.store.put_record(row)?;
                self.enqueue(EnqueueMutation {
                    entity,
                    entity_id: &id,
                    op: OutboxOp::Upsert,
                    owner: account_pubkey,
                    payload: Some(payload),
                    updated_at: now_ms,
                    now_ms,
                })?;
                claimed += 1;
            }
        }
        Ok(claimed)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use pocketzap_storage::InMemoryStoreRepository;
    use serde_json::json;

    #[test]
    fn coalesces_repeated_edits_and_deletes() {
        let store = Arc::new(InMemoryStoreRepository::default());
        let engine = SyncEngine::new(store.clone());

        engine
            .enqueue(EnqueueMutation {
                entity: SyncEntity::Journal,
                entity_id: "j1",
                op: OutboxOp::Upsert,
                owner: "pk_a",
                payload: Some(json!({"title": "v1"})),
                updated_at: 100,
                now_ms: 100,
            })
            .unwrap();
        engine
            .enqueue(EnqueueMutation {
                entity: SyncEntity::Journal,
                entity_id: "j1",
                op: OutboxOp::Delete,
                owner: "pk_a",
                payload: None,
                updated_at: 200,
                now_ms: 200,
            })
            .unwrap();

        let pending = engine.due_pending("pk_a", 250).unwrap();
        assert_eq!(pending.len(), 1);
        assert_eq!(pending[0].op, OutboxOp::Delete);
    }

    #[test]
    fn merge_lww_and_tombstones() {
        let store = Arc::new(InMemoryStoreRepository::default());
        let engine = SyncEngine::new(store.clone());

        let r1 = engine
            .merge_remote_envelope(
                "pk_a",
                SyncEnvelope::upsert(
                    SyncEntity::Journal,
                    "j1".into(),
                    200,
                    json!({"title": "new"}),
                ),
            )
            .unwrap();
        assert_eq!(r1, MergeOutcome::AppliedUpsert);

        // Stale remote update ignored
        let r2 = engine
            .merge_remote_envelope(
                "pk_a",
                SyncEnvelope::upsert(
                    SyncEntity::Journal,
                    "j1".into(),
                    100,
                    json!({"title": "old"}),
                ),
            )
            .unwrap();
        assert_eq!(r2, MergeOutcome::IgnoredStale);

        // Newer tombstone deletes local record
        let r3 = engine
            .merge_remote_envelope(
                "pk_a",
                SyncEnvelope::tombstone(SyncEntity::Journal, "j1".into(), 300),
            )
            .unwrap();
        assert_eq!(r3, MergeOutcome::AppliedDelete);
        assert!(store
            .get_record(SyncEntity::Journal, "j1")
            .unwrap()
            .is_none());
    }

    #[test]
    fn merge_hydrates_missing_id_owner_and_updated_at() {
        let store = Arc::new(InMemoryStoreRepository::default());
        let engine = SyncEngine::new(store.clone());

        // Matches web `_buildJournalEvent`, which omits `id`, `owner`, `updatedAt` inside `data`.
        let outcome = engine
            .merge_remote_envelope(
                "pk_web",
                SyncEnvelope::upsert(
                    SyncEntity::Journal,
                    "journal_legacy_1".into(),
                    1_700_000_000_000,
                    json!({
                        "title": "From Web",
                        "text": "Legacy entry",
                        "tag": "personal",
                        "tags": ["personal"],
                        "created_at": 1_700_000_000
                    }),
                ),
            )
            .unwrap();
        assert_eq!(outcome, MergeOutcome::AppliedUpsert);

        let stored = store
            .get_record(SyncEntity::Journal, "journal_legacy_1")
            .unwrap()
            .unwrap();
        assert_eq!(stored.payload["id"], json!("journal_legacy_1"));
        assert_eq!(stored.payload["owner"], json!("pk_web"));
        assert_eq!(stored.payload["updatedAt"], json!(1_700_000_000_000_i64));
    }
}
