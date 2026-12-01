//! `pocketzap-ffi`: Typed cross-platform Contract Facade consumed by iOS, macOS,
//! Android, Windows, and Linux native apps.

pub mod c_api;

use std::collections::BTreeMap;
use std::path::Path;
use std::sync::{Arc, RwLock};

use pocketzap_domain::{
    asset_positions, balances_by_currency, cash_balance, default_categories,
    evaluate_budget_progress, period_totals_in_range, AssetPosition, Budget, BudgetProgress,
    Category, DomainError, InvestmentAsset, JournalEntry, LedgerAccount, OutboxOp, OwnerScope,
    PeriodTotals, RecurringRule, SyncEntity, SyncStatusSnapshot, Transaction, GUEST_OWNER,
};
use pocketzap_nostr::DEFAULT_RELAYS;
use pocketzap_storage::{
    InMemoryStoreRepository, SqliteStoreRepository, StorageError, StoreRepository, StoredRecord,
};
use pocketzap_sync::{EnqueueMutation, SyncEngine, SyncError};
use serde::{Deserialize, Serialize};
use thiserror::Error;

#[derive(Debug, Error)]
pub enum ContractError {
    #[error(transparent)]
    Domain(#[from] DomainError),
    #[error(transparent)]
    Storage(#[from] StorageError),
    #[error(transparent)]
    Sync(#[from] SyncError),
    #[error("serialization error: {0}")]
    Serde(#[from] serde_json::Error),
    #[error("internal lock error: {0}")]
    Internal(String),
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CoreConfig {
    /// SQLite database file path; `None` or empty uses in-memory storage (for tests/previews).
    pub db_path: Option<String>,
    #[serde(default)]
    pub relay_urls: Vec<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DashboardSnapshot {
    pub owner: String,
    pub primary_cash_balance: f64,
    pub balances_by_currency: BTreeMap<String, f64>,
    pub period_totals: PeriodTotals,
    pub asset_positions: BTreeMap<String, AssetPosition>,
    pub sync: SyncStatusSnapshot,
}

/// Root shared engine handle instantiated once per native app process.
pub struct PocketZapCore {
    store: Arc<dyn StoreRepository>,
    sync: SyncEngine,
    owner: RwLock<OwnerScope>,
    relays: RwLock<Vec<String>>,
}

impl PocketZapCore {
    pub fn try_new(config: CoreConfig) -> Result<Self, ContractError> {
        let store: Arc<dyn StoreRepository> = match config.db_path.as_deref() {
            Some(path) if !path.trim().is_empty() => {
                Arc::new(SqliteStoreRepository::open(Path::new(path))?)
            }
            _ => Arc::new(InMemoryStoreRepository::default()),
        };

        let relays = if config.relay_urls.is_empty() {
            DEFAULT_RELAYS.iter().map(|s| (*s).to_string()).collect()
        } else {
            config.relay_urls
        };

        let sync = SyncEngine::new(store.clone());
        Ok(Self {
            store,
            sync,
            owner: RwLock::new(OwnerScope::Guest),
            relays: RwLock::new(relays),
        })
    }

    pub fn active_owner(&self) -> Result<String, ContractError> {
        let guard = self
            .owner
            .read()
            .map_err(|_| ContractError::Internal("owner read lock".into()))?;
        Ok(guard.as_str().to_string())
    }

    pub fn set_active_owner(&self, owner: &str, claim_guest: bool, now_ms: i64) -> Result<usize, ContractError> {
        let scope = OwnerScope::from_owner_str(owner);
        let claimed = if claim_guest && !scope.is_guest() {
            self.sync.claim_guest_records(scope.as_str(), now_ms)?
        } else {
            0
        };
        let mut guard = self
            .owner
            .write()
            .map_err(|_| ContractError::Internal("owner write lock".into()))?;
        *guard = scope;
        Ok(claimed)
    }

    pub fn relays(&self) -> Result<Vec<String>, ContractError> {
        let guard = self
            .relays
            .read()
            .map_err(|_| ContractError::Internal("relays read lock".into()))?;
        Ok(guard.clone())
    }

    // ---- Accounts & Assets -------------------------------------------------

    pub fn upsert_account(&self, account: LedgerAccount, now_ms: i64) -> Result<LedgerAccount, ContractError> {
        account.validate()?;
        self.save_and_queue(SyncEntity::Account, &account.id, &account.owner, account.updated_at, &account, now_ms)?;
        Ok(account)
    }

    pub fn list_accounts(&self) -> Result<Vec<LedgerAccount>, ContractError> {
        self.list_typed(SyncEntity::Account)
    }

    pub fn upsert_asset(&self, asset: InvestmentAsset, now_ms: i64) -> Result<InvestmentAsset, ContractError> {
        asset.validate()?;
        self.save_and_queue(SyncEntity::Asset, &asset.id, &asset.owner, asset.updated_at, &asset, now_ms)?;
        Ok(asset)
    }

    pub fn list_assets(&self) -> Result<Vec<InvestmentAsset>, ContractError> {
        self.list_typed(SyncEntity::Asset)
    }

    // ---- Transactions ------------------------------------------------------

    pub fn upsert_transaction(&self, tx: Transaction, now_ms: i64) -> Result<Transaction, ContractError> {
        let accounts = self.list_accounts()?;
        tx.validate(&accounts)?;
        self.save_and_queue(SyncEntity::Transaction, &tx.id, &tx.owner, tx.updated_at, &tx, now_ms)?;
        Ok(tx)
    }

    pub fn delete_transaction(&self, id: &str, now_ms: i64) -> Result<(), ContractError> {
        self.delete_and_queue(SyncEntity::Transaction, id, now_ms)
    }

    pub fn list_transactions(&self) -> Result<Vec<Transaction>, ContractError> {
        self.list_typed(SyncEntity::Transaction)
    }

    // ---- Journal -----------------------------------------------------------

    pub fn upsert_journal(&self, entry: JournalEntry, now_ms: i64) -> Result<JournalEntry, ContractError> {
        entry.validate()?;
        self.save_and_queue(SyncEntity::Journal, &entry.id, &entry.owner, entry.updated_at, &entry, now_ms)?;
        Ok(entry)
    }

    pub fn delete_journal(&self, id: &str, now_ms: i64) -> Result<(), ContractError> {
        self.delete_and_queue(SyncEntity::Journal, id, now_ms)
    }

    pub fn list_journal(&self) -> Result<Vec<JournalEntry>, ContractError> {
        self.list_typed(SyncEntity::Journal)
    }

    // ---- Categories, Budgets, Recurring ------------------------------------

    pub fn list_categories(&self) -> Result<Vec<Category>, ContractError> {
        let mut all = default_categories();
        all.extend(self.list_typed::<Category>(SyncEntity::Category)?);
        Ok(all)
    }

    pub fn upsert_category(&self, category: Category, now_ms: i64) -> Result<Category, ContractError> {
        category.validate()?;
        self.save_and_queue(SyncEntity::Category, &category.id, &category.owner, category.updated_at, &category, now_ms)?;
        Ok(category)
    }

    pub fn upsert_budget(&self, budget: Budget, now_ms: i64) -> Result<Budget, ContractError> {
        budget.validate()?;
        self.save_and_queue(SyncEntity::Budget, &budget.id, &budget.owner, budget.updated_at, &budget, now_ms)?;
        Ok(budget)
    }

    pub fn list_budgets(&self) -> Result<Vec<Budget>, ContractError> {
        self.list_typed(SyncEntity::Budget)
    }

    pub fn evaluate_budget(&self, budget_id: &str, spent: f64) -> Result<BudgetProgress, ContractError> {
        let budget = self
            .list_budgets()?
            .into_iter()
            .find(|b| b.id == budget_id)
            .ok_or_else(|| DomainError::NotFound(format!("budget:{budget_id}")))?;
        Ok(evaluate_budget_progress(&budget, spent))
    }

    pub fn upsert_recurring(&self, rule: RecurringRule, now_ms: i64) -> Result<RecurringRule, ContractError> {
        rule.validate()?;
        self.save_and_queue(SyncEntity::Recurring, &rule.id, &rule.owner, rule.updated_at, &rule, now_ms)?;
        Ok(rule)
    }

    pub fn list_recurring(&self) -> Result<Vec<RecurringRule>, ContractError> {
        self.list_typed(SyncEntity::Recurring)
    }

    // ---- Dashboard & Sync Snapshot -----------------------------------------

    pub fn dashboard_snapshot(
        &self,
        period_start_ms: i64,
        period_end_ms: i64,
    ) -> Result<DashboardSnapshot, ContractError> {
        let owner = self.active_owner()?;
        let txs = self.list_transactions()?;
        let accounts = self.list_accounts()?;
        let pending = self.sync.due_pending(&owner, i64::MAX)?.len();

        Ok(DashboardSnapshot {
            owner: owner.clone(),
            primary_cash_balance: cash_balance(&txs, &accounts),
            balances_by_currency: balances_by_currency(&txs, &accounts),
            period_totals: period_totals_in_range(&txs, period_start_ms, period_end_ms),
            asset_positions: asset_positions(&txs),
            sync: SyncStatusSnapshot {
                online: owner != GUEST_OWNER,
                status: "idle".into(),
                pending,
                last_synced_at: 0,
                error: String::new(),
            },
        })
    }

    // ---- Internal helpers --------------------------------------------------

    fn save_and_queue<T: Serialize>(
        &self,
        entity: SyncEntity,
        id: &str,
        owner: &str,
        updated_at: i64,
        value: &T,
        now_ms: i64,
    ) -> Result<(), ContractError> {
        let payload = serde_json::to_value(value)?;
        self.store.put_record(StoredRecord {
            entity,
            id: id.to_string(),
            owner: owner.to_string(),
            updated_at,
            payload: payload.clone(),
        })?;
        self.sync.enqueue(EnqueueMutation {
            entity,
            entity_id: id,
            op: OutboxOp::Upsert,
            owner,
            payload: Some(payload),
            updated_at,
            now_ms,
        })?;
        Ok(())
    }

    fn delete_and_queue(&self, entity: SyncEntity, id: &str, now_ms: i64) -> Result<(), ContractError> {
        let owner = self.active_owner()?;
        self.store.delete_record(entity, id)?;
        self.sync.enqueue(EnqueueMutation {
            entity,
            entity_id: id,
            op: OutboxOp::Delete,
            owner: &owner,
            payload: None,
            updated_at: now_ms,
            now_ms,
        })?;
        Ok(())
    }

    fn list_typed<T: for<'de> Deserialize<'de>>(&self, entity: SyncEntity) -> Result<Vec<T>, ContractError> {
        let owner = self.active_owner()?;
        let rows = self.store.list_records(entity, &owner)?;
        let mut out = Vec::with_capacity(rows.len());
        for row in rows {
            out.push(serde_json::from_value(row.payload)?);
        }
        Ok(out)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use pocketzap_domain::{CurrencyCode, TxType};

    #[test]
    fn end_to_end_guest_to_account_claim_and_dashboard() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        assert_eq!(core.active_owner().unwrap(), GUEST_OWNER);

        core.upsert_account(
            LedgerAccount {
                id: "acc_1".into(),
                owner: GUEST_OWNER.into(),
                name: "Lightning".into(),
                currency: CurrencyCode::Sats,
                opening_balance: 1_000.0,
                is_default: true,
                created_at: 10,
                updated_at: 10,
            },
            10,
        )
        .unwrap();

        core.upsert_transaction(
            Transaction {
                id: "tx_1".into(),
                owner: GUEST_OWNER.into(),
                tx_type: TxType::Income,
                amount: 210.0,
                unit: CurrencyCode::Sats,
                fiat_amount: None,
                fiat_currency: None,
                sats_amount: Some(210),
                description: Some("Morning zap".into()),
                category: Some("tips".into()),
                direction: None,
                account_id: Some("acc_1".into()),
                from_account_id: None,
                to_account_id: None,
                asset_id: None,
                asset_quantity: None,
                sender: None,
                sender_pubkey: None,
                recipient: None,
                bolt11: None,
                preimage: None,
                event_id: None,
                relay: None,
                is_manual: true,
                created_at: 1_700_000_000_000,
                updated_at: 1_700_000_000_000,
            },
            1_700_000_000_000,
        )
        .unwrap();

        let claimed = core.set_active_owner("npub_alice", true, 1_700_000_005_000).unwrap();
        assert_eq!(claimed, 2);

        let snap = core
            .dashboard_snapshot(1_699_000_000_000, 1_701_000_000_000)
            .unwrap();
        assert_eq!(snap.owner, "npub_alice");
        assert_eq!(snap.primary_cash_balance, 1_210.0);
        assert_eq!(snap.period_totals.income, 210.0);
        assert_eq!(snap.sync.pending, 2);
    }
}
