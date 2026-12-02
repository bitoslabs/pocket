use std::collections::HashMap;
use std::sync::RwLock;

use pocketzap_domain::{owner_visible, OutboxEntry, SyncEntity};

use crate::{StorageError, StoreRepository, StoredRecord};

#[derive(Default)]
pub struct InMemoryStoreRepository {
    records: RwLock<HashMap<(SyncEntity, String), StoredRecord>>,
    outbox: RwLock<HashMap<String, OutboxEntry>>,
    meta: RwLock<HashMap<String, String>>,
}

impl StoreRepository for InMemoryStoreRepository {
    fn put_record(&self, record: StoredRecord) -> Result<(), StorageError> {
        let mut map = self
            .records
            .write()
            .map_err(|_| StorageError::Lock("records write lock".into()))?;
        map.insert((record.entity, record.id.clone()), record);
        Ok(())
    }

    fn get_record(
        &self,
        entity: SyncEntity,
        id: &str,
    ) -> Result<Option<StoredRecord>, StorageError> {
        let map = self
            .records
            .read()
            .map_err(|_| StorageError::Lock("records read lock".into()))?;
        Ok(map.get(&(entity, id.to_string())).cloned())
    }

    fn delete_record(&self, entity: SyncEntity, id: &str) -> Result<(), StorageError> {
        let mut map = self
            .records
            .write()
            .map_err(|_| StorageError::Lock("records write lock".into()))?;
        map.remove(&(entity, id.to_string()));
        Ok(())
    }

    fn list_records(
        &self,
        entity: SyncEntity,
        active_owner: &str,
    ) -> Result<Vec<StoredRecord>, StorageError> {
        let map = self
            .records
            .read()
            .map_err(|_| StorageError::Lock("records read lock".into()))?;
        let mut list: Vec<StoredRecord> = map
            .values()
            .filter(|r| r.entity == entity && owner_visible(Some(&r.owner), active_owner))
            .cloned()
            .collect();
        list.sort_by_key(|a| std::cmp::Reverse(a.updated_at));
        Ok(list)
    }

    fn put_outbox(&self, entry: OutboxEntry) -> Result<(), StorageError> {
        let mut map = self
            .outbox
            .write()
            .map_err(|_| StorageError::Lock("outbox write lock".into()))?;
        map.insert(entry.id.clone(), entry);
        Ok(())
    }

    fn delete_outbox(&self, id: &str) -> Result<(), StorageError> {
        let mut map = self
            .outbox
            .write()
            .map_err(|_| StorageError::Lock("outbox write lock".into()))?;
        map.remove(id);
        Ok(())
    }

    fn list_outbox(&self) -> Result<Vec<OutboxEntry>, StorageError> {
        let map = self
            .outbox
            .read()
            .map_err(|_| StorageError::Lock("outbox read lock".into()))?;
        let mut list: Vec<OutboxEntry> = map.values().cloned().collect();
        list.sort_by_key(|e| e.created_at);
        Ok(list)
    }

    fn put_meta(&self, key: &str, value: &str) -> Result<(), StorageError> {
        let mut map = self
            .meta
            .write()
            .map_err(|_| StorageError::Lock("meta write lock".into()))?;
        map.insert(key.to_string(), value.to_string());
        Ok(())
    }

    fn get_meta(&self, key: &str) -> Result<Option<String>, StorageError> {
        let map = self
            .meta
            .read()
            .map_err(|_| StorageError::Lock("meta read lock".into()))?;
        Ok(map.get(key).cloned())
    }

    fn clear_all(&self) -> Result<(), StorageError> {
        self.records
            .write()
            .map_err(|_| StorageError::Lock("records write lock".into()))?
            .clear();
        self.outbox
            .write()
            .map_err(|_| StorageError::Lock("outbox write lock".into()))?
            .clear();
        self.meta
            .write()
            .map_err(|_| StorageError::Lock("meta write lock".into()))?
            .clear();
        Ok(())
    }
}
