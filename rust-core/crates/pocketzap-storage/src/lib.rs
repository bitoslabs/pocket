//! `pocketzap-storage`: Local-first persistence with SQLite WAL + In-Memory repositories.

pub mod memory_repo;
pub mod sqlite_repo;

use pocketzap_domain::{OutboxEntry, SyncEntity};
use serde_json::Value;
use thiserror::Error;

pub use memory_repo::InMemoryStoreRepository;
pub use sqlite_repo::SqliteStoreRepository;

#[derive(Debug, Error)]
pub enum StorageError {
    #[error("sqlite error: {0}")]
    Sqlite(#[from] rusqlite::Error),
    #[error("serialization error: {0}")]
    Serde(#[from] serde_json::Error),
    #[error("lock poisoned: {0}")]
    Lock(String),
}

/// Stored entity record envelope persisted per `(entity, id)`.
#[derive(Debug, Clone)]
pub struct StoredRecord {
    pub entity: SyncEntity,
    pub id: String,
    pub owner: String,
    pub updated_at: i64,
    pub payload: Value,
}

/// Unified storage contract implemented by both SQLite WAL (production) and InMemory (tests).
pub trait StoreRepository: Send + Sync {
    fn put_record(&self, record: StoredRecord) -> Result<(), StorageError>;
    fn get_record(
        &self,
        entity: SyncEntity,
        id: &str,
    ) -> Result<Option<StoredRecord>, StorageError>;
    fn delete_record(&self, entity: SyncEntity, id: &str) -> Result<(), StorageError>;
    fn list_records(
        &self,
        entity: SyncEntity,
        active_owner: &str,
    ) -> Result<Vec<StoredRecord>, StorageError>;

    // Outbox persistence
    fn put_outbox(&self, entry: OutboxEntry) -> Result<(), StorageError>;
    fn delete_outbox(&self, id: &str) -> Result<(), StorageError>;
    fn list_outbox(&self) -> Result<Vec<OutboxEntry>, StorageError>;

    // Key-value metadata (e.g. sync_cursor_<pubkey>, theme, currency, relays)
    fn put_meta(&self, key: &str, value: &str) -> Result<(), StorageError>;
    fn get_meta(&self, key: &str) -> Result<Option<String>, StorageError>;

    /// Delete every stored record, outbox entry, and metadata key. Used by the
    /// native "Erase all data" actions to return to a fresh guest workspace.
    fn clear_all(&self) -> Result<(), StorageError>;
}
