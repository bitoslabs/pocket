//! `pocketzap-ffi`: Typed cross-platform Contract Facade consumed by iOS, macOS,
//! Android, Windows, and Linux native apps.
//!
//! Every web feature is reachable either through the typed Rust methods below or
//! through [`PocketZapCore::invoke_json`], a single stable JSON request/response
//! entry point exposed over the C ABI (`pocketzap_invoke`) so Swift, Kotlin, and
//! the desktop shells share one wire contract.

pub mod c_api;

use std::collections::BTreeMap;
use std::path::Path;
use std::sync::{Arc, Mutex, RwLock};

use pocketzap_domain::{
    account_balance, asset_positions, balances_by_currency, budget_progress_at, cash_balance,
    default_categories, evaluate_budget_progress, evaluate_goal_progress, fiat_to_sats,
    parse_d_tag, period_totals_in_range, sats_to_fiat, AssetPosition, Budget, BudgetHealth,
    BudgetPeriod, BudgetProgress, Category, CategoryType, CurrencyCode, DomainError, GoalProgress,
    InvestmentAsset, JournalEntry, LedgerAccount, OutboxOp, OwnerScope, PeriodTotals,
    RecurringRule, SavingsGoal, SyncEntity, SyncStatusSnapshot, SyncedPreferences, Transaction,
    TxType, GUEST_OWNER,
};
use pocketzap_nostr::{
    build_signed_nip65_relay_list, build_signed_sync_event, decrypt_sync_envelope_for_event,
    extract_deleted_event_ids, fetch_btc_rate, now_ms, now_secs, nwc_tx_to_transaction,
    parse_legacy_journal_dm, parse_nip65_relay_list, parse_zap_receipt, AccountInfo, CryptoError,
    EncryptionScheme, EventSigner, NostrConnectPending, NostrSigner, NwcConnection, NwcError,
    NwcInfo, PriceError, PriceQuote, RelayPool, RelayPublishResult, RelayStatus, RemoteSigner,
    SignerBackend, DEFAULT_RELAYS,
};
use pocketzap_storage::{
    InMemoryStoreRepository, SqliteStoreRepository, StorageError, StoreRepository, StoredRecord,
};
use pocketzap_sync::{EnqueueMutation, MergeOutcome, SyncEngine, SyncError};
use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use thiserror::Error;

#[derive(Debug, Error)]
pub enum ContractError {
    #[error(transparent)]
    Domain(#[from] DomainError),
    #[error(transparent)]
    Storage(#[from] StorageError),
    #[error(transparent)]
    Sync(#[from] SyncError),
    #[error(transparent)]
    Crypto(#[from] CryptoError),
    #[error(transparent)]
    Price(#[from] PriceError),
    #[error(transparent)]
    Nwc(#[from] NwcError),
    #[error("serialization error: {0}")]
    Serde(#[from] serde_json::Error),
    #[error("no signing key is loaded")]
    NoSigner,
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

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountBalance {
    pub account_id: String,
    pub balance: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncStatus {
    pub online: bool,
    pub authenticated: bool,
    pub status: String,
    pub pending: usize,
    #[serde(default)]
    pub failed: usize,
    pub last_synced_at: i64,
    pub error: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct PreferencesPatch {
    pub app_lang: Option<String>,
    pub hide_balances: Option<bool>,
    pub price_currency: Option<String>,
    pub show_fiat: Option<bool>,
    pub default_unit: Option<String>,
    pub theme: Option<String>,
    pub auto_lock_seconds: Option<u32>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct NetWorthSnapshot {
    pub currency: String,
    pub total_cash: f64,
    pub total_investments: f64,
    pub total_net_worth: f64,
    pub cash_by_currency: BTreeMap<String, f64>,
    pub asset_positions: BTreeMap<String, AssetPosition>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FlushReport {
    pub published: usize,
    pub failed: usize,
    pub pending: usize,
    pub last_synced_at: i64,
    pub error: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ProfileMetadata {
    pub name: String,
    pub display_name: String,
    pub about: String,
    pub picture: String,
    pub nip05: String,
    pub lud16: String,
    pub lud06: String,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ProfilePublishResult {
    pub published: usize,
    pub total: usize,
    pub relays: Vec<RelayPublishResult>,
}

fn profile_string(value: &Value, key: &str) -> String {
    value
        .get(key)
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .to_string()
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PullReport {
    pub fetched: usize,
    pub merged: usize,
    pub error: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackupExport {
    /// NIP-04 self-encrypted JSON backup (portable across PocketZap installs
    /// that hold the same `nsec`).
    pub ciphertext: String,
    pub exported_at: i64,
    pub counts: BTreeMap<String, usize>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackupImport {
    pub imported: usize,
    pub entities: BTreeMap<String, usize>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TransactionStats {
    pub total_income: f64,
    pub total_expenses: f64,
    pub balance: f64,
    pub invested: f64,
    pub returned: f64,
    pub net_cash_flow: f64,
    pub transaction_count: usize,
    pub income_count: usize,
    pub expense_count: usize,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CategorySpending {
    pub category_id: String,
    pub name: String,
    pub icon: String,
    pub color: String,
    pub amount: f64,
    pub count: usize,
    pub percentage: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CategoryTrend {
    pub category_id: String,
    pub total: f64,
    pub average: f64,
    pub transaction_count: usize,
    pub daily_average: f64,
    pub trend: String,
    pub daily_spending: BTreeMap<String, f64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RecurringStats {
    pub total: usize,
    pub active: usize,
    pub inactive: usize,
    pub upcoming30_days: usize,
    pub total_generated: u32,
    pub monthly_total: f64,
    pub yearly_total: f64,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct TransactionFilter {
    #[serde(rename = "type")]
    pub tx_type: Option<String>,
    pub category: Option<String>,
    pub account_id: Option<String>,
    pub unit: Option<String>,
    pub search: Option<String>,
    pub start_date: Option<i64>,
    pub end_date: Option<i64>,
    pub limit: Option<usize>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct JournalFilter {
    pub tag: Option<String>,
    pub search: Option<String>,
    pub start_date: Option<i64>,
    pub end_date: Option<i64>,
    pub limit: Option<usize>,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct RemoteConnect {
    pub pubkey: String,
    pub npub: String,
    pub session: String,
}

/// Root shared engine handle instantiated once per native app process.
pub struct PocketZapCore {
    store: Arc<dyn StoreRepository>,
    sync: SyncEngine,
    owner: RwLock<OwnerScope>,
    relays: RwLock<Vec<String>>,
    signer: RwLock<Option<SignerBackend>>,
    pending_nip46: RwLock<Option<(String, NostrConnectPending)>>,
    rates: RwLock<BTreeMap<String, PriceQuote>>,
    last_synced_at: RwLock<i64>,
    flush_lock: Mutex<()>,
}

impl PocketZapCore {
    pub fn try_new(config: CoreConfig) -> Result<Self, ContractError> {
        let store: Arc<dyn StoreRepository> = match config.db_path.as_deref() {
            Some(path) if !path.trim().is_empty() => {
                Arc::new(SqliteStoreRepository::open(Path::new(path))?)
            }
            _ => Arc::new(InMemoryStoreRepository::default()),
        };

        let sync = SyncEngine::new(store.clone());

        let stored_relays: Option<Vec<String>> = store
            .get_meta("relays")?
            .and_then(|raw| serde_json::from_str(&raw).ok());
        let relays = if !config.relay_urls.is_empty() {
            config.relay_urls
        } else if let Some(existing) = stored_relays.filter(|r| !r.is_empty()) {
            existing
        } else {
            DEFAULT_RELAYS.iter().map(|s| (*s).to_string()).collect()
        };

        let rates: BTreeMap<String, PriceQuote> = store
            .get_meta("btc_rates")?
            .and_then(|raw| serde_json::from_str(&raw).ok())
            .unwrap_or_default();
        let last_synced_at = store
            .get_meta("last_synced_at")?
            .and_then(|raw| raw.parse::<i64>().ok())
            .unwrap_or(0);

        Ok(Self {
            store,
            sync,
            owner: RwLock::new(OwnerScope::Guest),
            relays: RwLock::new(relays),
            signer: RwLock::new(None),
            pending_nip46: RwLock::new(None),
            rates: RwLock::new(rates),
            last_synced_at: RwLock::new(last_synced_at),
            flush_lock: Mutex::new(()),
        })
    }

    // ---- Workspace / owner -------------------------------------------------

    pub fn active_owner(&self) -> Result<String, ContractError> {
        let guard = self
            .owner
            .read()
            .map_err(|_| ContractError::Internal("owner read lock".into()))?;
        Ok(guard.as_str().to_string())
    }

    pub fn set_active_owner(
        &self,
        owner: &str,
        claim_guest: bool,
        at_ms: i64,
    ) -> Result<usize, ContractError> {
        let scope = OwnerScope::from_owner_str(owner);
        let claimed = if claim_guest && !scope.is_guest() {
            self.sync.claim_guest_records(scope.as_str(), at_ms)?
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

    // ---- Relay configuration ----------------------------------------------

    pub fn relays(&self) -> Result<Vec<String>, ContractError> {
        let guard = self
            .relays
            .read()
            .map_err(|_| ContractError::Internal("relays read lock".into()))?;
        Ok(guard.clone())
    }

    pub fn set_relays(&self, relays: Vec<String>) -> Result<Vec<String>, ContractError> {
        let cleaned: Vec<String> = relays
            .into_iter()
            .map(|r| r.trim().to_string())
            .filter(|r| r.starts_with("wss://") || r.starts_with("ws://"))
            .collect();
        let final_relays = if cleaned.is_empty() {
            DEFAULT_RELAYS.iter().map(|s| (*s).to_string()).collect()
        } else {
            cleaned
        };
        {
            let mut guard = self
                .relays
                .write()
                .map_err(|_| ContractError::Internal("relays write lock".into()))?;
            *guard = final_relays.clone();
        }
        self.store
            .put_meta("relays", &serde_json::to_string(&final_relays)?)?;
        if let Ok(owner) = self.active_owner() {
            if owner != GUEST_OWNER {
                let _ = self.store.put_meta(&format!("sync_cursor_{owner}"), "0");
            }
        }
        Ok(final_relays)
    }

    pub fn add_relay(&self, url: &str) -> Result<Vec<String>, ContractError> {
        let clean = url.trim().to_string();
        if !clean.starts_with("wss://") && !clean.starts_with("ws://") {
            return Err(DomainError::Validation("relay must start with wss://".into()).into());
        }
        let mut relays = self.relays()?;
        if !relays.contains(&clean) {
            relays.push(clean);
        }
        self.set_relays(relays)
    }

    pub fn remove_relay(&self, url: &str) -> Result<Vec<String>, ContractError> {
        let relays: Vec<String> = self.relays()?.into_iter().filter(|r| r != url).collect();
        self.set_relays(relays)
    }

    pub fn probe_relays(&self) -> Result<Vec<RelayStatus>, ContractError> {
        let pool = RelayPool::new(self.relays()?);
        Ok(pool.probe())
    }

    /// Fetch the active account's latest NIP-65 (`kind 10002`) relay list and
    /// merge discovered relays into the local relay configuration.
    pub fn pull_nip65_relays(&self) -> Result<Vec<String>, ContractError> {
        let pubkey = {
            let guard = self
                .signer
                .read()
                .map_err(|_| ContractError::Internal("signer read lock".into()))?;
            let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;
            signer.public_key_hex()
        };
        let pool = RelayPool::new(self.relays()?);
        let filter = json!({
            "kinds": [10002],
            "authors": [pubkey],
            "limit": 1,
        });
        let events = pool.fetch_events(&filter);
        let Some(latest) = events
            .into_iter()
            .max_by_key(|e| e.get("created_at").and_then(Value::as_i64).unwrap_or(0))
        else {
            return self.relays();
        };
        let discovered = parse_nip65_relay_list(&latest);
        if discovered.is_empty() {
            return self.relays();
        }
        let mut merged = self.relays()?;
        let mut changed = false;
        for url in discovered {
            if !merged.contains(&url) {
                merged.push(url);
                changed = true;
            }
        }
        if changed {
            self.set_relays(merged)
        } else {
            Ok(merged)
        }
    }

    /// Sign and publish the configured relays as a NIP-65 (`kind 10002`) event.
    pub fn publish_nip65_relays(&self) -> Result<ProfilePublishResult, ContractError> {
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;
        let relays = self.relays()?;
        let signed_json = build_signed_nip65_relay_list(signer, &relays, now_secs())?;
        let signed: Value = serde_json::from_str(&signed_json)?;
        let pool = RelayPool::with_timeout(relays, std::time::Duration::from_secs(8));
        let results = pool.publish_event(&signed);
        let published = results.iter().filter(|r| r.ok).count();
        Ok(ProfilePublishResult {
            published,
            total: results.len(),
            relays: results,
        })
    }

    // ---- Auth / crypto -----------------------------------------------------

    pub fn generate_account(&self, at_ms: i64) -> Result<AccountInfo, ContractError> {
        if let Ok(mut pending) = self.pending_nip46.write() {
            *pending = None;
        }
        let signer = NostrSigner::generate();
        let info = signer.generated_account_info();
        let owner = info.pubkey.clone();
        {
            let mut guard = self
                .signer
                .write()
                .map_err(|_| ContractError::Internal("signer write lock".into()))?;
            *guard = Some(SignerBackend::Local(signer));
        }
        self.set_active_owner(&owner, false, at_ms)?;
        Ok(info)
    }

    pub fn import_account(
        &self,
        secret: &str,
        claim_guest: bool,
        at_ms: i64,
    ) -> Result<AccountInfo, ContractError> {
        if let Ok(mut pending) = self.pending_nip46.write() {
            *pending = None;
        }
        let signer = NostrSigner::from_secret(secret)?;
        let info = signer.account_info();
        let owner = info.pubkey.clone();
        {
            let mut guard = self
                .signer
                .write()
                .map_err(|_| ContractError::Internal("signer write lock".into()))?;
            *guard = Some(SignerBackend::Local(signer));
        }
        self.set_active_owner(&owner, claim_guest, at_ms)?;
        Ok(info)
    }

    /// Connect a NIP-46 remote signer from a `bunker://` URL or NIP-05 address.
    /// The returned session contains only a disposable client key and signer
    /// metadata; native apps persist it in Keychain/Keystore.
    pub fn connect_remote_signer(
        &self,
        input: &str,
        claim_guest: bool,
        at_ms: i64,
    ) -> Result<RemoteConnect, ContractError> {
        let remote = RemoteSigner::connect_bunker(input)?;
        let info = remote.account_info();
        let session = remote.session_json()?;
        let owner = info.pubkey.clone();
        if let Ok(mut pending) = self.pending_nip46.write() {
            *pending = None;
        }
        {
            let mut guard = self
                .signer
                .write()
                .map_err(|_| ContractError::Internal("signer write lock".into()))?;
            *guard = Some(SignerBackend::Remote(remote));
        }
        self.set_active_owner(&owner, claim_guest, at_ms)?;
        Ok(RemoteConnect {
            pubkey: info.pubkey,
            npub: info.npub,
            session,
        })
    }

    /// Restore a previously connected NIP-46 session without a network round
    /// trip. Signing requests still require the signer app to be online.
    pub fn restore_remote_signer(
        &self,
        session: &str,
        claim_guest: bool,
        at_ms: i64,
    ) -> Result<AccountInfo, ContractError> {
        let remote = RemoteSigner::from_session_json(session)?;
        let info = remote.account_info();
        let owner = info.pubkey.clone();
        if let Ok(mut pending) = self.pending_nip46.write() {
            *pending = None;
        }
        {
            let mut guard = self
                .signer
                .write()
                .map_err(|_| ContractError::Internal("signer write lock".into()))?;
            *guard = Some(SignerBackend::Remote(remote));
        }
        self.set_active_owner(&owner, claim_guest, at_ms)?;
        Ok(info)
    }

    pub fn start_nostr_connect(&self) -> Result<Value, ContractError> {
        let relays = self.relays()?;
        let (pending, uri) = NostrConnectPending::start(relays)?;
        let id = format!("qr-{}", now_ms());
        let mut guard = self
            .pending_nip46
            .write()
            .map_err(|_| ContractError::Internal("pending NIP-46 write lock".into()))?;
        *guard = Some((id.clone(), pending));
        Ok(json!({ "id": id, "uri": uri }))
    }

    pub fn poll_nostr_connect(&self, id: &str, at_ms: i64) -> Result<Value, ContractError> {
        let (pending_id, pending) = {
            let mut guard = self
                .pending_nip46
                .write()
                .map_err(|_| ContractError::Internal("pending NIP-46 write lock".into()))?;
            match guard.take() {
                Some((stored_id, pending)) => (stored_id, pending),
                None => {
                    return Ok(json!({ "status": "missing" }));
                }
            }
        };
        if pending_id != id {
            let mut guard = self
                .pending_nip46
                .write()
                .map_err(|_| ContractError::Internal("pending NIP-46 write lock".into()))?;
            *guard = Some((pending_id, pending));
            return Ok(json!({ "status": "missing" }));
        }
        if pending.is_expired() {
            return Ok(json!({ "status": "expired" }));
        }
        match pending.poll_once()? {
            Some(remote) => {
                let info = remote.account_info();
                let session = remote.session_json()?;
                let owner = info.pubkey.clone();
                {
                    let mut guard = self
                        .signer
                        .write()
                        .map_err(|_| ContractError::Internal("signer write lock".into()))?;
                    *guard = Some(SignerBackend::Remote(remote));
                }
                self.set_active_owner(&owner, true, at_ms)?;
                Ok(json!({
                    "status": "connected",
                    "pubkey": info.pubkey,
                    "npub": info.npub,
                    "session": session,
                }))
            }
            None => {
                let mut guard = self
                    .pending_nip46
                    .write()
                    .map_err(|_| ContractError::Internal("pending NIP-46 write lock".into()))?;
                *guard = Some((pending_id, pending));
                Ok(json!({ "status": "pending" }))
            }
        }
    }

    pub fn cancel_nostr_connect(&self, id: &str) -> Result<(), ContractError> {
        let mut guard = self
            .pending_nip46
            .write()
            .map_err(|_| ContractError::Internal("pending NIP-46 write lock".into()))?;
        if guard.as_ref().map(|(stored_id, _)| stored_id == id).unwrap_or(false) {
            *guard = None;
        }
        Ok(())
    }

    pub fn logout(&self, at_ms: i64) -> Result<(), ContractError> {
        {
            let mut guard = self
                .signer
                .write()
                .map_err(|_| ContractError::Internal("signer write lock".into()))?;
            *guard = None;
        }
        if let Ok(mut pending) = self.pending_nip46.write() {
            *pending = None;
        }
        self.set_active_owner(GUEST_OWNER, false, at_ms)?;
        Ok(())
    }

    /// Permanently erase every local record, queued mutation, metadata key,
    /// cached quote, relay override, and the in-memory signer. The process is
    /// left in a fresh guest workspace, as if the database had just been created.
    /// Native apps must also wipe their platform secret vault after this call.
    pub fn erase_all_data(&self, at_ms: i64) -> Result<(), ContractError> {
        self.store.clear_all()?;

        {
            let mut guard = self
                .signer
                .write()
                .map_err(|_| ContractError::Internal("signer write lock".into()))?;
            *guard = None;
        }
        if let Ok(mut pending) = self.pending_nip46.write() {
            *pending = None;
        }
        self.set_active_owner(GUEST_OWNER, false, at_ms)?;

        {
            let mut guard = self
                .relays
                .write()
                .map_err(|_| ContractError::Internal("relays write lock".into()))?;
            *guard = DEFAULT_RELAYS
                .iter()
                .map(|relay| (*relay).to_string())
                .collect();
        }
        {
            let mut guard = self
                .rates
                .write()
                .map_err(|_| ContractError::Internal("rates write lock".into()))?;
            guard.clear();
        }
        {
            let mut guard = self
                .last_synced_at
                .write()
                .map_err(|_| ContractError::Internal("last synced write lock".into()))?;
            *guard = 0;
        }
        Ok(())
    }

    pub fn is_authenticated(&self) -> Result<bool, ContractError> {
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        Ok(guard.is_some())
    }

    pub fn account_info(&self) -> Result<Value, ContractError> {
        let owner = self.active_owner()?;
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        match guard.as_ref() {
            Some(signer) => Ok(json!({
                "owner": owner,
                "authenticated": true,
                "pubkey": signer.public_key_hex(),
                "npub": signer.npub(),
            })),
            None => Ok(json!({
                "owner": owner,
                "authenticated": false,
            })),
        }
    }

    /// Fetch the current account's latest kind 0 metadata from relays.
    /// Returns an empty profile when no metadata is found.
    pub fn fetch_profile(&self) -> Result<ProfileMetadata, ContractError> {
        let pubkey = {
            let guard = self
                .signer
                .read()
                .map_err(|_| ContractError::Internal("signer read lock".into()))?;
            let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;
            signer.public_key_hex()
        };
        let relays = self.relays()?;
        let pool = RelayPool::with_timeout(relays, std::time::Duration::from_secs(6));
        let filter = json!({
            "kinds": [0],
            "authors": [pubkey],
            "limit": 1,
        });
        let events = pool.fetch_events(&filter);
        let Some(event) = events
            .into_iter()
            .max_by_key(|e| e.get("created_at").and_then(Value::as_i64).unwrap_or(0))
        else {
            return Ok(ProfileMetadata::default());
        };
        let content = event
            .get("content")
            .and_then(Value::as_str)
            .unwrap_or("{}");
        let value: Value = serde_json::from_str(content).unwrap_or_else(|_| json!({}));
        let name = profile_string(&value, "name");
        let display_name = profile_string(&value, "display_name");
        Ok(ProfileMetadata {
            name: name.clone(),
            display_name: if display_name.is_empty() {
                name
            } else {
                display_name
            },
            about: profile_string(&value, "about"),
            picture: profile_string(&value, "picture"),
            nip05: profile_string(&value, "nip05"),
            lud16: profile_string(&value, "lud16"),
            lud06: profile_string(&value, "lud06"),
            updated_at: event
                .get("created_at")
                .and_then(Value::as_i64)
                .unwrap_or(0),
        })
    }

    /// Sign and publish kind 0 metadata to the configured relays.
    pub fn publish_profile(
        &self,
        profile: &ProfileMetadata,
    ) -> Result<ProfilePublishResult, ContractError> {
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;

        let mut content = json!({});
        let object = content
            .as_object_mut()
            .ok_or_else(|| ContractError::Internal("profile content".into()))?;
        for (key, value) in [
            ("name", &profile.name),
            ("display_name", &profile.display_name),
            ("about", &profile.about),
            ("picture", &profile.picture),
            ("nip05", &profile.nip05),
            ("lud16", &profile.lud16),
            ("lud06", &profile.lud06),
        ] {
            if !value.trim().is_empty() {
                object.insert(key.into(), Value::String(value.trim().into()));
            }
        }
        let content_json = serde_json::to_string(&content)?;
        let template = json!({
            "kind": 0,
            "created_at": now_secs(),
            "tags": [],
            "content": content_json,
        });
        let signed_json = signer.sign_event_json(&template)?;
        let signed: Value = serde_json::from_str(&signed_json)?;
        let relays = self.relays()?;
        let pool = RelayPool::with_timeout(relays, std::time::Duration::from_secs(8));
        let results = pool.publish_event(&signed);
        let published = results.iter().filter(|result| result.ok).count();
        Ok(ProfilePublishResult {
            published,
            total: results.len(),
            relays: results,
        })
    }

    pub fn sign_event(&self, template: &Value) -> Result<Value, ContractError> {
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;
        let signed = signer.sign_event_json(template)?;
        Ok(serde_json::from_str(&signed)?)
    }

    pub fn encrypt(
        &self,
        recipient_hex: &str,
        plaintext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, ContractError> {
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;
        Ok(signer.encrypt(recipient_hex, plaintext, scheme)?)
    }

    pub fn decrypt(
        &self,
        sender_hex: &str,
        ciphertext: &str,
        scheme: EncryptionScheme,
    ) -> Result<String, ContractError> {
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;
        Ok(signer.decrypt(sender_hex, ciphertext, scheme)?)
    }

    // ---- Accounts & Assets -------------------------------------------------

    pub fn upsert_account(
        &self,
        mut account: LedgerAccount,
        at_ms: i64,
    ) -> Result<LedgerAccount, ContractError> {
        account.owner = self.owner_or_active(&account.owner)?;
        if account.created_at == 0 {
            account.created_at = at_ms;
        }
        account.updated_at = account.updated_at.max(at_ms).max(account.created_at);
        account.validate()?;
        if self.list_accounts()?.is_empty() {
            account.is_default = true;
        }
        self.save_and_queue(
            SyncEntity::Account,
            &account.id,
            &account.owner,
            account.updated_at,
            &account,
            at_ms,
        )?;
        Ok(account)
    }

    pub fn list_accounts(&self) -> Result<Vec<LedgerAccount>, ContractError> {
        self.list_typed(SyncEntity::Account)
    }

    /// Current balance for every account, including opening balances and all
    /// assigned transactions. Unassigned transactions belong to the primary
    /// account so the per-account rows add up to the dashboard cash balance.
    pub fn account_balances(&self) -> Result<Vec<AccountBalance>, ContractError> {
        let txs = self.list_transactions()?;
        let accounts = self.list_accounts()?;
        let primary_id = accounts
            .iter()
            .find(|a| a.is_default)
            .or_else(|| accounts.first())
            .map(|a| a.id.as_str());
        Ok(accounts
            .iter()
            .map(|account| AccountBalance {
                account_id: account.id.clone(),
                balance: account_balance(
                    &txs,
                    account,
                    primary_id == Some(account.id.as_str()),
                ),
            })
            .collect())
    }

    /// Make one account the exclusive default. Existing unassigned
    /// transactions and new entries use this account.
    pub fn set_default_account(&self, id: &str, at_ms: i64) -> Result<Vec<LedgerAccount>, ContractError> {
        let accounts = self.list_accounts()?;
        if !accounts.iter().any(|a| a.id == id) {
            return Err(DomainError::NotFound(format!("account:{id}")).into());
        }
        for mut account in accounts {
            let should_default = account.id == id;
            if account.is_default != should_default {
                account.is_default = should_default;
                account.updated_at = at_ms.max(account.created_at);
                self.save_and_queue(
                    SyncEntity::Account,
                    &account.id,
                    &account.owner,
                    account.updated_at,
                    &account,
                    at_ms,
                )?;
            }
        }
        self.list_accounts()
    }

    pub fn delete_account(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        let removed = self
            .list_accounts()?
            .into_iter()
            .find(|a| a.id == id)
            .ok_or_else(|| DomainError::NotFound(format!("account:{id}")))?;
        self.delete_and_queue(SyncEntity::Account, id, at_ms)?;
        if removed.is_default {
            if let Some(mut next) = self.list_accounts()?.into_iter().next() {
                if !next.is_default {
                    next.is_default = true;
                    next.updated_at = at_ms;
                    self.upsert_account(next, at_ms)?;
                }
            }
        }
        Ok(())
    }

    pub fn upsert_asset(
        &self,
        mut asset: InvestmentAsset,
        at_ms: i64,
    ) -> Result<InvestmentAsset, ContractError> {
        asset.owner = self.owner_or_active(&asset.owner)?;
        if asset.created_at == 0 {
            asset.created_at = at_ms;
        }
        asset.updated_at = asset.updated_at.max(at_ms).max(asset.created_at);
        asset.validate()?;
        self.save_and_queue(
            SyncEntity::Asset,
            &asset.id,
            &asset.owner,
            asset.updated_at,
            &asset,
            at_ms,
        )?;
        Ok(asset)
    }

    pub fn list_assets(&self) -> Result<Vec<InvestmentAsset>, ContractError> {
        self.list_typed(SyncEntity::Asset)
    }

    /// Current quantity and cost basis for every asset.
    pub fn list_asset_positions(&self) -> Result<Vec<AssetPosition>, ContractError> {
        Ok(asset_positions(&self.list_transactions()?).into_values().collect())
    }

    pub fn delete_asset(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        self.ensure_exists(SyncEntity::Asset, id)?;
        self.delete_and_queue(SyncEntity::Asset, id, at_ms)
    }

    // ---- Transactions ------------------------------------------------------

    pub fn upsert_transaction(
        &self,
        mut tx: Transaction,
        at_ms: i64,
    ) -> Result<Transaction, ContractError> {
        tx.owner = self.owner_or_active(&tx.owner)?;
        if tx.created_at == 0 {
            tx.created_at = at_ms;
        }
        if tx.updated_at == 0 {
            tx.updated_at = at_ms;
        }
        tx.updated_at = tx.updated_at.max(at_ms);
        let accounts = self.list_accounts()?;
        tx.validate(&accounts)?;
        self.validate_transaction_rules(&tx, &accounts)?;
        self.save_and_queue(
            SyncEntity::Transaction,
            &tx.id,
            &tx.owner,
            tx.updated_at,
            &tx,
            at_ms,
        )?;
        Ok(tx)
    }

    pub fn delete_transaction(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        self.ensure_exists(SyncEntity::Transaction, id)?;
        self.delete_and_queue(SyncEntity::Transaction, id, at_ms)
    }

    pub fn list_transactions(&self) -> Result<Vec<Transaction>, ContractError> {
        let mut txs = self.list_typed::<Transaction>(SyncEntity::Transaction)?;
        txs.sort_by_key(|t| std::cmp::Reverse(t.created_at));
        Ok(txs)
    }

    pub fn filter_transactions(
        &self,
        filter: &TransactionFilter,
    ) -> Result<Vec<Transaction>, ContractError> {
        let mut txs = self.list_transactions()?;
        if let Some(tx_type) = filter.tx_type.as_deref().filter(|s| !s.is_empty()) {
            txs.retain(|t| tx_type_name(t.tx_type) == tx_type);
        }
        if let Some(category) = filter.category.as_deref().filter(|s| !s.is_empty()) {
            txs.retain(|t| t.category.as_deref() == Some(category));
        }
        if let Some(account_id) = filter.account_id.as_deref().filter(|s| !s.is_empty()) {
            txs.retain(|t| {
                t.account_id.as_deref() == Some(account_id)
                    || t.from_account_id.as_deref() == Some(account_id)
                    || t.to_account_id.as_deref() == Some(account_id)
            });
        }
        if let Some(unit) = filter.unit.as_deref().filter(|s| !s.is_empty()) {
            let expected = CurrencyCode::parse(unit);
            txs.retain(|t| t.unit == expected);
        }
        if let Some(search) = filter.search.as_deref().filter(|s| !s.trim().is_empty()) {
            let needle = search.trim().to_lowercase();
            txs.retain(|t| {
                t.description
                    .as_deref()
                    .is_some_and(|d| d.to_lowercase().contains(&needle))
                    || t.sender
                        .as_deref()
                        .is_some_and(|s| s.to_lowercase().contains(&needle))
                    || t.category
                        .as_deref()
                        .is_some_and(|c| c.to_lowercase().contains(&needle))
                    || t.tags.iter().any(|tag| tag.to_lowercase().contains(&needle))
            });
        }
        if let Some(start) = filter.start_date {
            txs.retain(|t| t.created_at >= start);
        }
        if let Some(end) = filter.end_date {
            txs.retain(|t| t.created_at <= end);
        }
        if let Some(limit) = filter.limit {
            txs.truncate(limit);
        }
        Ok(txs)
    }

    /// Export all owned transactions as an RFC-4180 CSV string for spreadsheets/accounting.
    pub fn export_transactions_csv(&self) -> Result<String, ContractError> {
        let txs = self.list_transactions()?;
        let mut out = String::from(
            "id,dateMs,type,amount,unit,fiatAmount,fiatCurrency,satsAmount,category,accountId,fromAccountId,toAccountId,targetAmount,description,tags\n",
        );
        for tx in txs {
            let row = [
                csv_escape(&tx.id),
                pocketzap_domain::to_ms(tx.created_at).to_string(),
                tx_type_name(tx.tx_type).to_string(),
                tx.amount.to_string(),
                csv_escape(tx.unit.code()),
                tx.fiat_amount.map(|v| v.to_string()).unwrap_or_default(),
                tx.fiat_currency
                    .as_ref()
                    .map(|c| csv_escape(c.code()))
                    .unwrap_or_default(),
                tx.sats_amount.map(|v| v.to_string()).unwrap_or_default(),
                csv_escape(tx.category.as_deref().unwrap_or("")),
                csv_escape(tx.account_id.as_deref().unwrap_or("")),
                csv_escape(tx.from_account_id.as_deref().unwrap_or("")),
                csv_escape(tx.to_account_id.as_deref().unwrap_or("")),
                tx.target_amount.map(|v| v.to_string()).unwrap_or_default(),
                csv_escape(tx.description.as_deref().unwrap_or("")),
                csv_escape(&tx.tags.join("|")),
            ];
            out.push_str(&row.join(","));
            out.push('\n');
        }
        Ok(out)
    }

    pub fn transaction_stats(&self, at_ms: i64) -> Result<TransactionStats, ContractError> {
        let txs = self.list_transactions()?;
        let accounts = self.list_accounts()?;
        let (start, end) = month_range_ms(at_ms);
        let totals = period_totals_in_range(&txs, start, end);
        let total_income: f64 = txs
            .iter()
            .filter(|t| t.tx_type == TxType::Income)
            .map(|t| t.amount)
            .sum();
        let total_expenses: f64 = txs
            .iter()
            .filter(|t| t.tx_type == TxType::Expense)
            .map(|t| t.amount)
            .sum();
        Ok(TransactionStats {
            total_income,
            total_expenses,
            balance: cash_balance(&txs, &accounts),
            invested: totals.invested,
            returned: totals.returned,
            net_cash_flow: totals.net_cash_flow,
            transaction_count: txs.len(),
            income_count: txs.iter().filter(|t| t.tx_type == TxType::Income).count(),
            expense_count: txs.iter().filter(|t| t.tx_type == TxType::Expense).count(),
        })
    }

    pub fn spending_by_category(
        &self,
        days: u32,
        at_ms: i64,
    ) -> Result<Vec<CategorySpending>, ContractError> {
        let start = at_ms - i64::from(days) * 86_400_000;
        let txs = self.list_transactions()?;
        let mut totals: BTreeMap<String, (f64, usize)> = BTreeMap::new();
        for tx in txs
            .iter()
            .filter(|t| t.tx_type == TxType::Expense && t.created_at >= start)
        {
            let key = tx
                .category
                .as_deref()
                .filter(|s| !s.trim().is_empty())
                .unwrap_or("uncategorized")
                .to_string();
            let entry = totals.entry(key).or_insert((0.0, 0));
            entry.0 += tx.amount;
            entry.1 += 1;
        }
        let categories = self.list_categories()?;
        let grand: f64 = totals.values().map(|(amount, _)| *amount).sum();
        let mut out: Vec<CategorySpending> = totals
            .into_iter()
            .map(|(id, (amount, count))| {
                let category = categories.iter().find(|c| c.id == id);
                CategorySpending {
                    category_id: id.clone(),
                    name: category
                        .map(|c| c.name.clone())
                        .unwrap_or_else(|| "Uncategorized".into()),
                    icon: category
                        .map(|c| c.icon.clone())
                        .unwrap_or_else(|| "📌".into()),
                    color: category
                        .map(|c| c.color.clone())
                        .unwrap_or_else(|| "#8C8C8C".into()),
                    amount,
                    count,
                    percentage: if grand > 0.0 {
                        amount / grand * 100.0
                    } else {
                        0.0
                    },
                }
            })
            .collect();
        out.sort_by(|a, b| {
            b.amount
                .partial_cmp(&a.amount)
                .unwrap_or(std::cmp::Ordering::Equal)
        });
        Ok(out)
    }

    pub fn category_trends(
        &self,
        category_id: &str,
        days: u32,
        at_ms: i64,
    ) -> Result<CategoryTrend, ContractError> {
        let start = at_ms - i64::from(days.max(1)) * 86_400_000;
        let txs: Vec<Transaction> = self.filter_transactions(&TransactionFilter {
            tx_type: Some("expense".into()),
            category: if category_id.is_empty() {
                None
            } else {
                Some(category_id.to_string())
            },
            account_id: None,
            unit: None,
            search: None,
            start_date: Some(start),
            end_date: None,
            limit: None,
        })?;
        let total: f64 = txs.iter().map(|t| t.amount).sum();
        let mut daily: BTreeMap<String, f64> = BTreeMap::new();
        for tx in &txs {
            let bucket = tx.created_at.div_euclid(86_400_000).to_string();
            *daily.entry(bucket).or_insert(0.0) += tx.amount;
        }
        let values: Vec<f64> = daily.values().copied().collect();
        Ok(CategoryTrend {
            category_id: category_id.to_string(),
            total,
            average: if txs.is_empty() {
                0.0
            } else {
                total / txs.len() as f64
            },
            transaction_count: txs.len(),
            daily_average: total / f64::from(days.max(1)),
            trend: calculate_trend(&values),
            daily_spending: daily,
        })
    }

    /// Daily expense trend across every category (empty category = all).
    pub fn spending_trend(
        &self,
        days: u32,
        at_ms: i64,
    ) -> Result<CategoryTrend, ContractError> {
        self.category_trends("", days, at_ms)
    }

    // ---- Journal -----------------------------------------------------------

    pub fn upsert_journal(
        &self,
        mut entry: JournalEntry,
        at_ms: i64,
    ) -> Result<JournalEntry, ContractError> {
        entry.owner = self.owner_or_active(&entry.owner)?;
        if entry.created_at == 0 {
            entry.created_at = at_ms / 1000;
        }
        if entry.updated_at == 0 {
            entry.updated_at = at_ms;
        }
        entry.updated_at = entry.updated_at.max(at_ms);
        entry.validate()?;
        self.save_and_queue(
            SyncEntity::Journal,
            &entry.id,
            &entry.owner,
            entry.updated_at,
            &entry,
            at_ms,
        )?;
        Ok(entry)
    }

    pub fn delete_journal(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        self.ensure_exists(SyncEntity::Journal, id)?;
        self.delete_and_queue(SyncEntity::Journal, id, at_ms)
    }

    pub fn list_journal(&self) -> Result<Vec<JournalEntry>, ContractError> {
        let mut entries = self.list_typed::<JournalEntry>(SyncEntity::Journal)?;
        entries.sort_by_key(|e| std::cmp::Reverse(e.created_at));
        Ok(entries)
    }

    pub fn filter_journal(
        &self,
        filter: &JournalFilter,
    ) -> Result<Vec<JournalEntry>, ContractError> {
        let mut entries = self.list_journal()?;
        if let Some(tag) = filter.tag.as_deref().filter(|s| !s.is_empty()) {
            entries.retain(|e| e.tags.iter().any(|t| t == tag) || e.tag == tag);
        }
        if let Some(search) = filter.search.as_deref().filter(|s| !s.is_empty()) {
            let needle = search.to_lowercase();
            entries.retain(|e| {
                e.title.to_lowercase().contains(&needle) || e.text.to_lowercase().contains(&needle)
            });
        }
        // `JournalEntry.created_at` is Unix seconds, but all filter bounds in
        // the native contract are Unix milliseconds. Normalize before comparing.
        if let Some(start) = filter.start_date {
            entries.retain(|e| e.created_at.saturating_mul(1000) >= start);
        }
        if let Some(end) = filter.end_date {
            entries.retain(|e| e.created_at.saturating_mul(1000) <= end);
        }
        if let Some(limit) = filter.limit {
            entries.truncate(limit);
        }
        Ok(entries)
    }

    pub fn journal_tags(&self) -> Result<BTreeMap<String, usize>, ContractError> {
        let mut counts: BTreeMap<String, usize> = BTreeMap::new();
        for entry in self.list_journal()? {
            let tags = if entry.tags.is_empty() {
                vec![entry.tag.clone()]
            } else {
                entry.tags.clone()
            };
            for tag in tags.into_iter().filter(|t| !t.is_empty()) {
                *counts.entry(tag).or_insert(0) += 1;
            }
        }
        Ok(counts)
    }

    // ---- Categories --------------------------------------------------------

    pub fn list_categories(&self) -> Result<Vec<Category>, ContractError> {
        let mut merged: BTreeMap<String, Category> = default_categories()
            .into_iter()
            .map(|c| (c.id.clone(), c))
            .collect();
        for custom in self.list_typed::<Category>(SyncEntity::Category)? {
            merged.insert(custom.id.clone(), custom);
        }
        Ok(merged.into_values().collect())
    }

    pub fn upsert_category(
        &self,
        mut category: Category,
        at_ms: i64,
    ) -> Result<Category, ContractError> {
        category.owner = self.owner_or_active(&category.owner)?;
        if category.created_at == 0 {
            category.created_at = at_ms;
        }
        category.updated_at = category.updated_at.max(at_ms).max(category.created_at);
        category.validate()?;
        self.save_and_queue(
            SyncEntity::Category,
            &category.id,
            &category.owner,
            category.updated_at,
            &category,
            at_ms,
        )?;
        Ok(category)
    }

    pub fn delete_category(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        self.ensure_exists(SyncEntity::Category, id)?;
        self.delete_and_queue(SyncEntity::Category, id, at_ms)
    }

    // ---- Budgets -----------------------------------------------------------

    pub fn upsert_budget(&self, mut budget: Budget, at_ms: i64) -> Result<Budget, ContractError> {
        budget.owner = self.owner_or_active(&budget.owner)?;
        if budget.created_at == 0 {
            budget.created_at = at_ms;
        }
        if budget.start_date == 0 {
            budget.start_date = at_ms;
        }
        budget.updated_at = budget.updated_at.max(at_ms).max(budget.created_at);
        budget.validate()?;
        self.save_and_queue(
            SyncEntity::Budget,
            &budget.id,
            &budget.owner,
            budget.updated_at,
            &budget,
            at_ms,
        )?;
        Ok(budget)
    }

    pub fn list_budgets(&self) -> Result<Vec<Budget>, ContractError> {
        self.list_typed(SyncEntity::Budget)
    }

    pub fn delete_budget(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        self.ensure_exists(SyncEntity::Budget, id)?;
        self.delete_and_queue(SyncEntity::Budget, id, at_ms)
    }

    pub fn budget_progress(&self, id: &str, at_ms: i64) -> Result<BudgetProgress, ContractError> {
        let budget = self
            .list_budgets()?
            .into_iter()
            .find(|b| b.id == id)
            .ok_or_else(|| DomainError::NotFound(format!("budget:{id}")))?;
        let txs = self.list_transactions()?;
        Ok(budget_progress_at(&budget, &txs, at_ms))
    }

    pub fn all_budget_progress(&self, at_ms: i64) -> Result<Vec<BudgetProgress>, ContractError> {
        let txs = self.list_transactions()?;
        let mut out = Vec::new();
        for budget in self.list_budgets()? {
            let active = budget.is_active && budget.end_date.is_none_or(|end| end >= at_ms);
            if active {
                out.push(budget_progress_at(&budget, &txs, at_ms));
            }
        }
        Ok(out)
    }

    pub fn budget_alerts(&self, at_ms: i64) -> Result<Vec<BudgetProgress>, ContractError> {
        let mut alerts: Vec<BudgetProgress> = self
            .all_budget_progress(at_ms)?
            .into_iter()
            .filter(|p| {
                matches!(
                    p.health,
                    BudgetHealth::Warning | BudgetHealth::Danger | BudgetHealth::OverBudget
                )
            })
            .collect();
        alerts.sort_by(|a, b| {
            b.percentage
                .partial_cmp(&a.percentage)
                .unwrap_or(std::cmp::Ordering::Equal)
        });
        Ok(alerts)
    }

    pub fn evaluate_budget(
        &self,
        budget_id: &str,
        spent: f64,
    ) -> Result<BudgetProgress, ContractError> {
        let budget = self
            .list_budgets()?
            .into_iter()
            .find(|b| b.id == budget_id)
            .ok_or_else(|| DomainError::NotFound(format!("budget:{budget_id}")))?;
        Ok(evaluate_budget_progress(&budget, spent))
    }

    // ---- Savings Goals -----------------------------------------------------

    pub fn upsert_goal(
        &self,
        mut goal: SavingsGoal,
        at_ms: i64,
    ) -> Result<SavingsGoal, ContractError> {
        goal.owner = self.owner_or_active(&goal.owner)?;
        if goal.created_at == 0 {
            goal.created_at = at_ms;
        }
        goal.updated_at = goal.updated_at.max(at_ms).max(goal.created_at);
        if goal.target_amount > 0.0 && goal.current_amount >= goal.target_amount {
            goal.is_completed = true;
        }
        goal.validate()?;
        self.save_and_queue(
            SyncEntity::Goal,
            &goal.id,
            &goal.owner,
            goal.updated_at,
            &goal,
            at_ms,
        )?;
        Ok(goal)
    }

    pub fn list_goals(&self) -> Result<Vec<SavingsGoal>, ContractError> {
        let mut goals = self.list_typed::<SavingsGoal>(SyncEntity::Goal)?;
        goals.sort_by_key(|g| std::cmp::Reverse(g.updated_at));
        Ok(goals)
    }

    pub fn delete_goal(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        self.ensure_exists(SyncEntity::Goal, id)?;
        self.delete_and_queue(SyncEntity::Goal, id, at_ms)
    }

    pub fn all_goal_progress(&self) -> Result<Vec<GoalProgress>, ContractError> {
        Ok(self
            .list_goals()?
            .iter()
            .map(evaluate_goal_progress)
            .collect())
    }

    // ---- Recurring ---------------------------------------------------------

    pub fn upsert_recurring(
        &self,
        mut rule: RecurringRule,
        at_ms: i64,
    ) -> Result<RecurringRule, ContractError> {
        rule.owner = self.owner_or_active(&rule.owner)?;
        if rule.created_at == 0 {
            rule.created_at = at_ms;
        }
        if rule.start_date == 0 {
            rule.start_date = at_ms;
        }
        if rule.next_due == 0 {
            rule.next_due = rule.start_date;
        }
        rule.updated_at = rule.updated_at.max(at_ms).max(rule.created_at);
        rule.validate()?;
        self.save_and_queue(
            SyncEntity::Recurring,
            &rule.id,
            &rule.owner,
            rule.updated_at,
            &rule,
            at_ms,
        )?;
        Ok(rule)
    }

    pub fn list_recurring(&self) -> Result<Vec<RecurringRule>, ContractError> {
        self.list_typed(SyncEntity::Recurring)
    }

    pub fn delete_recurring(&self, id: &str, at_ms: i64) -> Result<(), ContractError> {
        self.ensure_exists(SyncEntity::Recurring, id)?;
        self.delete_and_queue(SyncEntity::Recurring, id, at_ms)
    }

    pub fn get_preferences(&self) -> Result<SyncedPreferences, ContractError> {
        let mut prefs = self.list_typed::<SyncedPreferences>(SyncEntity::Preferences)?;
        prefs.sort_by_key(|a| std::cmp::Reverse(a.updated_at));
        Ok(prefs.into_iter().next().unwrap_or_else(|| SyncedPreferences {
            id: "preferences_default".to_string(),
            owner: self.active_owner().unwrap_or_else(|_| GUEST_OWNER.to_string()),
            ..Default::default()
        }))
    }

    pub fn save_preferences(
        &self,
        app_lang: Option<String>,
        hide_balances: Option<bool>,
        at_ms: i64,
    ) -> Result<SyncedPreferences, ContractError> {
        self.save_preferences_patch(
            PreferencesPatch {
                app_lang,
                hide_balances,
                ..Default::default()
            },
            at_ms,
        )
    }

    pub fn save_preferences_patch(
        &self,
        patch: PreferencesPatch,
        at_ms: i64,
    ) -> Result<SyncedPreferences, ContractError> {
        let existing = self.get_preferences()?;
        let owner = self.active_owner()?;
        let normalized_lang = patch
            .app_lang
            .map(|v| v.trim().to_ascii_lowercase())
            .filter(|v| matches!(v.as_str(), "lo" | "th" | "en"))
            .or(existing.app_lang);
        let normalized_currency = patch
            .price_currency
            .map(|v| v.trim().to_ascii_uppercase())
            .filter(|v| !v.is_empty())
            .or(existing.price_currency);
        let normalized_unit = patch
            .default_unit
            .map(|v| v.trim().to_ascii_uppercase())
            .filter(|v| !v.is_empty())
            .or(existing.default_unit);
        let normalized_theme = patch
            .theme
            .map(|v| v.trim().to_ascii_lowercase())
            .filter(|v| matches!(v.as_str(), "system" | "light" | "dark"))
            .or(existing.theme);
        let prefs = SyncedPreferences {
            id: "preferences_default".to_string(),
            owner: owner.clone(),
            app_lang: normalized_lang,
            hide_balances: patch.hide_balances.or(existing.hide_balances),
            price_currency: normalized_currency,
            show_fiat: patch.show_fiat.or(existing.show_fiat),
            default_unit: normalized_unit,
            theme: normalized_theme,
            auto_lock_seconds: patch.auto_lock_seconds.or(existing.auto_lock_seconds),
            updated_at: at_ms.max(existing.updated_at + 1),
        };
        self.save_and_queue(
            SyncEntity::Preferences,
            &prefs.id,
            &owner,
            prefs.updated_at,
            &prefs,
            at_ms,
        )?;
        Ok(prefs)
    }

    /// Generate every transaction that has become due, matching
    /// `recurring-service.js::_generatePendingTransactions`.
    pub fn generate_due_recurring(&self, at_ms: i64) -> Result<usize, ContractError> {
        let rules = self.list_recurring()?;
        let mut generated = 0usize;
        for original in rules {
            if !original.is_active {
                continue;
            }
            let previous_generated_count = original.generated_count;
            let mut rule = original;
            let mut guard = 0u32;
            while rule.next_due <= at_ms
                && rule.end_date.is_none_or(|end| rule.next_due <= end)
                && rule.count.is_none_or(|c| rule.generated_count < c)
            {
                guard += 1;
                if guard > 10_000 {
                    break;
                }
                let tx = Transaction {
                    id: format!("{}_{}", rule.id, rule.next_due),
                    owner: rule.owner.clone(),
                    tx_type: rule.tx_type,
                    amount: rule.amount,
                    unit: rule.unit.clone(),
                    fiat_amount: None,
                    fiat_currency: None,
                    sats_amount: None,
                    description: Some(rule.name.clone()),
                    category: rule.category_id.clone(),
                    direction: None,
                    account_id: rule.account_id.clone(),
                    from_account_id: None,
                    to_account_id: None,
                    target_amount: None,
                    asset_id: None,
                    asset_quantity: None,
                    tags: Vec::new(),
                    attachment_url: None,
                    sender: None,
                    sender_pubkey: None,
                    recipient: None,
                    bolt11: None,
                    preimage: None,
                    event_id: None,
                    relay: None,
                    is_manual: true,
                    created_at: rule.next_due,
                    updated_at: at_ms,
                };
                self.save_and_queue(
                    SyncEntity::Transaction,
                    &tx.id,
                    &tx.owner,
                    tx.updated_at,
                    &tx,
                    at_ms,
                )?;
                rule.last_generated = Some(rule.next_due);
                rule.generated_count += 1;
                rule.next_due = rule.advance_due_ms(rule.next_due);
                generated += 1;
            }
            if rule.generated_count != previous_generated_count {
                rule.updated_at = at_ms;
                self.save_and_queue(
                    SyncEntity::Recurring,
                    &rule.id,
                    &rule.owner,
                    rule.updated_at,
                    &rule,
                    at_ms,
                )?;
            }
        }
        Ok(generated)
    }

    pub fn upcoming_recurring(
        &self,
        days: u32,
        at_ms: i64,
    ) -> Result<Vec<RecurringRule>, ContractError> {
        let horizon = at_ms + i64::from(days) * 86_400_000;
        let mut out: Vec<RecurringRule> = self
            .list_recurring()?
            .into_iter()
            .filter(|r| {
                r.is_active
                    && r.next_due >= at_ms
                    && r.next_due <= horizon
                    && r.end_date.is_none_or(|end| r.next_due <= end)
                    && r.count.is_none_or(|c| r.generated_count < c)
            })
            .collect();
        out.sort_by_key(|r| r.next_due);
        Ok(out)
    }

    pub fn recurring_stats(&self, at_ms: i64) -> Result<RecurringStats, ContractError> {
        let rules = self.list_recurring()?;
        let active: Vec<&RecurringRule> = rules.iter().filter(|r| r.is_active).collect();
        let upcoming = self.upcoming_recurring(30, at_ms)?.len();
        Ok(RecurringStats {
            total: rules.len(),
            active: active.len(),
            inactive: rules.len() - active.len(),
            upcoming30_days: upcoming,
            total_generated: rules.iter().map(|r| r.generated_count).sum(),
            monthly_total: active
                .iter()
                .filter(|r| r.frequency == pocketzap_domain::RecurringFrequency::Monthly)
                .map(|r| r.amount)
                .sum(),
            yearly_total: active
                .iter()
                .filter(|r| r.frequency == pocketzap_domain::RecurringFrequency::Yearly)
                .map(|r| r.amount)
                .sum(),
        })
    }

    // ---- Dashboard & Sync --------------------------------------------------

    pub fn dashboard_snapshot(
        &self,
        period_start_ms: i64,
        period_end_ms: i64,
    ) -> Result<DashboardSnapshot, ContractError> {
        let owner = self.active_owner()?;
        let txs = self.list_transactions()?;
        let accounts = self.list_accounts()?;
        let pending = self.pending_count()?;
        let (failed, last_error) = self.failed_outbox_summary()?;
        let authenticated = self.is_authenticated()?;

        Ok(DashboardSnapshot {
            owner: owner.clone(),
            primary_cash_balance: cash_balance(&txs, &accounts),
            balances_by_currency: balances_by_currency(&txs, &accounts),
            period_totals: period_totals_in_range(&txs, period_start_ms, period_end_ms),
            asset_positions: asset_positions(&txs),
            sync: SyncStatusSnapshot {
                online: authenticated,
                status: if failed > 0 { "error" } else { "idle" }.into(),
                pending,
                failed,
                last_synced_at: self.last_synced(),
                error: last_error,
            },
        })
    }

    /// Aggregate cash accounts and investment asset cost basis into a net worth snapshot
    /// denominated in `target_currency` (using cached BTC/FX rates when available).
    pub fn net_worth_snapshot(
        &self,
        target_currency: &str,
    ) -> Result<NetWorthSnapshot, ContractError> {
        let target = CurrencyCode::parse(target_currency);
        let target_code = target.code().to_string();
        let txs = self.list_transactions()?;
        let accounts = self.list_accounts()?;
        let cash_by_currency = balances_by_currency(&txs, &accounts);
        let positions = asset_positions(&txs);
        let rates = self
            .rates
            .read()
            .map_err(|_| ContractError::Internal("rates read lock".into()))?
            .clone();

        let convert = |amount: f64, from_code: &str| -> f64 {
            if from_code.eq_ignore_ascii_case(&target_code) {
                return amount;
            }
            let btc_amount = if from_code.eq_ignore_ascii_case("SATS") {
                Some(amount / pocketzap_domain::SATS_PER_BTC as f64)
            } else if from_code.eq_ignore_ascii_case("BTC") {
                Some(amount)
            } else {
                rates
                    .get(&from_code.to_uppercase())
                    .filter(|q| q.btc_rate > 0.0)
                    .map(|q| amount / q.btc_rate)
            };
            let Some(btc) = btc_amount else { return 0.0 };
            if target_code == "SATS" {
                btc * pocketzap_domain::SATS_PER_BTC as f64
            } else if target_code == "BTC" {
                btc
            } else {
                rates
                    .get(&target_code)
                    .filter(|q| q.btc_rate > 0.0)
                    .map(|q| btc * q.btc_rate)
                    .unwrap_or(0.0)
            }
        };

        let total_cash: f64 = cash_by_currency
            .iter()
            .map(|(code, &val)| convert(val, code))
            .sum();

        let mut total_investments = 0.0;
        for pos in positions.values() {
            if pos.cost_basis > 0.0 {
                // Cost basis is tracked in the primary transaction currency; convert if possible.
                let primary_code = accounts
                    .iter()
                    .find(|a| a.is_default)
                    .or_else(|| accounts.first())
                    .map(|a| a.currency.code())
                    .unwrap_or("SATS");
                total_investments += convert(pos.cost_basis, primary_code);
            }
        }

        Ok(NetWorthSnapshot {
            currency: target_code,
            total_cash,
            total_investments,
            total_net_worth: total_cash + total_investments,
            cash_by_currency,
            asset_positions: positions,
        })
    }

    pub fn sync_status(&self) -> Result<SyncStatus, ContractError> {
        let authenticated = self.is_authenticated()?;
        let (failed, last_error) = self.failed_outbox_summary()?;
        Ok(SyncStatus {
            online: authenticated,
            authenticated,
            status: if failed > 0 { "error" } else { "idle" }.into(),
            pending: self.pending_count()?,
            failed,
            last_synced_at: self.last_synced(),
            error: last_error,
        })
    }

    fn failed_outbox_summary(&self) -> Result<(usize, String), ContractError> {
        let owner = self.active_owner()?;
        let entries = self.store.list_outbox()?;
        let mut count = 0usize;
        let mut last_error = String::new();
        for e in entries {
            if e.owner == owner && e.state == pocketzap_domain::OutboxState::Failed {
                count += 1;
                if let Some(err) = e.last_error {
                    last_error = err;
                }
            }
        }
        Ok((count, last_error))
    }

    pub fn pending_count(&self) -> Result<usize, ContractError> {
        let owner = self.active_owner()?;
        let entries = self.store.list_outbox()?;
        Ok(entries
            .into_iter()
            .filter(|e| e.owner == owner && e.state == pocketzap_domain::OutboxState::Pending)
            .count())
    }

    fn last_synced(&self) -> i64 {
        self.last_synced_at.read().map(|v| *v).unwrap_or(0)
    }

    /// Publish every due outbox entry as an encrypted, signed NIP-78 event.
    pub fn sync_flush(&self, at_ms: i64) -> Result<FlushReport, ContractError> {
        let _flush_guard = self
            .flush_lock
            .lock()
            .map_err(|_| ContractError::Internal("sync flush lock".into()))?;
        let owner = self.active_owner()?;
        if owner == GUEST_OWNER {
            return Ok(FlushReport {
                pending: self.pending_count()?,
                ..Default::default()
            });
        }

        let due = self.sync.due_pending(&owner, at_ms)?;
        if due.is_empty() {
            return Ok(FlushReport {
                pending: self.pending_count()?,
                last_synced_at: self.last_synced(),
                ..Default::default()
            });
        }

        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;

        let pool = RelayPool::new(self.relays()?);
        let mut report = FlushReport::default();

        for entry in due {
            let event_json = build_signed_sync_event(&entry, signer, now_secs())?;
            let event: Value = serde_json::from_str(&event_json)?;
            let results = pool.publish_event(&event);
            if results.iter().any(|r| r.ok) {
                let event_id = event
                    .get("id")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                self.sync.mark_published(entry, event_id)?;
                report.published += 1;
            } else {
                let message = results
                    .first()
                    .map(|r| r.message.clone())
                    .unwrap_or_else(|| "no relay accepted the event".into());
                self.sync.mark_failed(entry, message.clone(), at_ms)?;
                report.failed += 1;
                report.error = message;
            }
        }

        if report.published > 0 && report.failed == 0 {
            self.set_last_synced(at_ms)?;
        }
        report.pending = self.pending_count()?;
        report.last_synced_at = self.last_synced();
        Ok(report)
    }

    /// Pull remote NIP-78 records and legacy kind 4/5 journal events and merge them last-write-wins.
    pub fn sync_pull(&self, at_ms: i64) -> Result<PullReport, ContractError> {
        self.sync_pull_with_options(at_ms, false)
    }

    /// Pull remote records with an optional `full` flag that ignores the incremental
    /// cursor so all historical events on configured relays are re-fetched.
    pub fn sync_pull_with_options(
        &self,
        at_ms: i64,
        full: bool,
    ) -> Result<PullReport, ContractError> {
        let owner = self.active_owner()?;
        if owner == GUEST_OWNER {
            return Ok(PullReport::default());
        }
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;

        let cursor_key = format!("sync_cursor_{owner}");
        let since = if full {
            0
        } else {
            self.store
                .get_meta(&cursor_key)?
                .and_then(|raw| raw.parse::<i64>().ok())
                .unwrap_or(0)
        };
        // Overlap incremental pulls by 60 seconds to absorb relay clock skew.
        let query_since = if since > 60 { since - 60 } else { 0 };

        let mut app_data_filter = json!({
            "kinds": [30078],
            "authors": [owner],
            "limit": 500
        });
        if query_since > 0 {
            app_data_filter["since"] = json!(query_since);
        }

        let mut legacy_journal_filter = json!({
            "kinds": [4, 5],
            "authors": [owner],
            "limit": 200
        });
        if query_since > 0 {
            legacy_journal_filter["since"] = json!(query_since);
        }

        let pool = RelayPool::new(self.relays()?);
        let events = pool.fetch_events_paginated(&app_data_filter, 500, 10);
        let legacy_events = pool.fetch_events_paginated(&legacy_journal_filter, 200, 5);
        let total_fetched = events.len() + legacy_events.len();

        let mut report = PullReport {
            fetched: total_fetched,
            ..Default::default()
        };

        for event in events {
            let d_tag = event
                .get("tags")
                .and_then(Value::as_array)
                .and_then(|tags| {
                    tags.iter().find_map(|tag| {
                        let row = tag.as_array()?;
                        if row.first().and_then(Value::as_str) == Some("d") {
                            row.get(1).and_then(Value::as_str).map(str::to_string)
                        } else {
                            None
                        }
                    })
                });
            let Some(d_tag) = d_tag else { continue };
            let Ok((d_entity, d_id)) = parse_d_tag(&d_tag) else {
                continue;
            };
            let content = event
                .get("content")
                .and_then(Value::as_str)
                .unwrap_or_default();
            let event_created_at = event.get("created_at").and_then(Value::as_i64).unwrap_or(0);
            let event_id = event.get("id").and_then(Value::as_str);
            let envelope = decrypt_sync_envelope_for_event(
                signer,
                content,
                d_entity,
                &d_id,
                event_created_at,
                event_id,
            );
            match envelope {
                Ok(envelope) => {
                    let outcome = self.sync.merge_remote_envelope(&owner, envelope)?;
                    if outcome != MergeOutcome::IgnoredStale {
                        report.merged += 1;
                    }
                }
                Err(_) => continue,
            }
        }

        // Legacy kind 4 encrypted-DM journal entries + kind 5 deletes from older web versions.
        let deleted_ids = extract_deleted_event_ids(&legacy_events);
        if !deleted_ids.is_empty() {
            let existing_journal = self.store.list_records(SyncEntity::Journal, &owner)?;
            for row in existing_journal {
                let row_event_id = row
                    .payload
                    .get("eventId")
                    .or_else(|| row.payload.get("event_id"))
                    .and_then(Value::as_str);
                if deleted_ids.contains(&row.id)
                    || row_event_id.is_some_and(|ev| deleted_ids.contains(ev))
                {
                    self.store.delete_record(SyncEntity::Journal, &row.id)?;
                    report.merged += 1;
                }
            }
        }
        for event in &legacy_events {
            let ev_id = event
                .get("id")
                .and_then(Value::as_str)
                .unwrap_or_default();
            if deleted_ids.contains(ev_id) {
                continue;
            }
            if let Some(envelope) = parse_legacy_journal_dm(signer, event) {
                let outcome = self.sync.merge_remote_envelope(&owner, envelope)?;
                if outcome != MergeOutcome::IgnoredStale {
                    report.merged += 1;
                }
            }
        }

        // Only advance the cursor when relays actually returned events so an offline
        // or timed-out initial pull never permanently skips older relay history.
        if total_fetched > 0 {
            self.store
                .put_meta(&cursor_key, &(at_ms / 1000).to_string())?;
        }
        Ok(report)
    }

    /// Pull inbound kind 9735 zap receipts that mention the active account.
    pub fn sync_pull_zaps(&self, at_ms: i64) -> Result<PullReport, ContractError> {
        let owner = self.active_owner()?;
        if owner == GUEST_OWNER {
            return Ok(PullReport::default());
        }
        let filter = json!({
            "kinds": [9735],
            "#p": [owner],
            "limit": 500
        });
        let pool = RelayPool::new(self.relays()?);
        let events = pool.fetch_events_paginated(&filter, 500, 10);
        let existing: std::collections::HashSet<String> = self
            .list_transactions()?
            .into_iter()
            .map(|t| t.id)
            .collect();

        let mut report = PullReport {
            fetched: events.len(),
            ..Default::default()
        };
        for event in events {
            let event_id = event
                .get("id")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            if event_id.is_empty() || existing.contains(&event_id) {
                continue;
            }
            let created_at = event.get("created_at").and_then(Value::as_i64).unwrap_or(0);
            let tags: Vec<Vec<String>> = event
                .get("tags")
                .and_then(Value::as_array)
                .map(|rows| {
                    rows.iter()
                        .filter_map(|row| row.as_array())
                        .map(|row| {
                            row.iter()
                                .filter_map(|v| v.as_str().map(str::to_string))
                                .collect::<Vec<String>>()
                        })
                        .collect()
                })
                .unwrap_or_default();
            if let Some(mut tx) = parse_zap_receipt(&event_id, created_at, &tags, &owner) {
                tx.owner = owner.clone();
                self.save_local(
                    SyncEntity::Transaction,
                    &tx.id,
                    &tx.owner,
                    tx.updated_at,
                    &tx,
                )?;
                report.merged += 1;
            }
        }
        let _ = at_ms;
        Ok(report)
    }

    /// Reset backoff on pending entries and revive failed ones, then flush.
    pub fn sync_retry_now(&self, at_ms: i64) -> Result<FlushReport, ContractError> {
        let owner = self.active_owner()?;
        let mut entries = self.store.list_outbox()?;
        for entry in entries.iter_mut() {
            if entry.owner != owner {
                continue;
            }
            if entry.state == pocketzap_domain::OutboxState::Failed {
                entry.state = pocketzap_domain::OutboxState::Pending;
                entry.attempts = 0;
                entry.next_attempt_at = Some(0);
            } else if entry.state == pocketzap_domain::OutboxState::Pending {
                entry.next_attempt_at = Some(0);
            }
            self.store.put_outbox(entry.clone())?;
        }
        self.sync_flush(at_ms)
    }

    // ---- Encrypted backup --------------------------------------------------

    /// Export every entity owned by the active account as a NIP-04
    /// self-encrypted JSON document (the same trust model as the web journal
    /// export, extended to the whole ledger).
    pub fn export_backup(&self, at_ms: i64) -> Result<BackupExport, ContractError> {
        let owner = self.active_owner()?;
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;

        let accounts = self.list_accounts()?;
        let assets = self.list_assets()?;
        // Only stored categories (custom entries and overrides) need exporting;
        // the built-in defaults are always regenerated by `list_categories`.
        let categories = self.list_typed::<Category>(SyncEntity::Category)?;
        let budgets = self.list_budgets()?;
        let recurring = self.list_recurring()?;
        let transactions = self.list_transactions()?;
        let journal = self.list_journal()?;
        let goals = self.list_goals()?;

        let mut counts = BTreeMap::new();
        counts.insert("transactions".to_string(), transactions.len());
        counts.insert("journal".to_string(), journal.len());
        counts.insert("accounts".to_string(), accounts.len());
        counts.insert("assets".to_string(), assets.len());
        counts.insert("categories".to_string(), categories.len());
        counts.insert("budgets".to_string(), budgets.len());
        counts.insert("recurring".to_string(), recurring.len());
        counts.insert("goals".to_string(), goals.len());

        let document = json!({
            "version": 1,
            "exportedAt": at_ms,
            "owner": owner,
            "accounts": accounts,
            "assets": assets,
            "categories": categories,
            "budgets": budgets,
            "recurring": recurring,
            "transactions": transactions,
            "journal": journal,
            "goals": goals,
        });
        let plaintext = serde_json::to_string(&document)?;
        let ciphertext = signer.encrypt_to_self(&plaintext, EncryptionScheme::Nip04)?;

        Ok(BackupExport {
            ciphertext,
            exported_at: at_ms,
            counts,
        })
    }

    /// Decrypt and restore an exported backup for the active account. Records
    /// are re-owned to the active account and queued for sync like normal edits.
    pub fn import_backup(
        &self,
        ciphertext: &str,
        at_ms: i64,
    ) -> Result<BackupImport, ContractError> {
        let owner = self.active_owner()?;
        let guard = self
            .signer
            .read()
            .map_err(|_| ContractError::Internal("signer read lock".into()))?;
        let signer = guard.as_ref().ok_or(ContractError::NoSigner)?;
        let plaintext = signer
            .decrypt_from_self(ciphertext.trim(), EncryptionScheme::Nip04)
            .or_else(|_| signer.decrypt_from_self(ciphertext.trim(), EncryptionScheme::Nip44))?;
        let document: Value = serde_json::from_str(&plaintext)?;

        let mut report = BackupImport::default();

        // Reference data first so transactions can validate their links.
        if let Some(rows) = document.get("accounts").and_then(Value::as_array) {
            for row in rows {
                let mut account: LedgerAccount = serde_json::from_value(row.clone())?;
                account.owner = owner.clone();
                account.updated_at = at_ms;
                self.upsert_account(account, at_ms)?;
                bump_import(&mut report, "accounts");
            }
        }
        if let Some(rows) = document.get("assets").and_then(Value::as_array) {
            for row in rows {
                let mut asset: InvestmentAsset = serde_json::from_value(row.clone())?;
                asset.owner = owner.clone();
                asset.updated_at = at_ms;
                self.upsert_asset(asset, at_ms)?;
                bump_import(&mut report, "assets");
            }
        }
        if let Some(rows) = document.get("categories").and_then(Value::as_array) {
            for row in rows {
                let mut category: Category = serde_json::from_value(row.clone())?;
                category.owner = owner.clone();
                category.updated_at = at_ms;
                self.upsert_category(category, at_ms)?;
                bump_import(&mut report, "categories");
            }
        }
        if let Some(rows) = document.get("budgets").and_then(Value::as_array) {
            for row in rows {
                let mut budget: Budget = serde_json::from_value(row.clone())?;
                budget.owner = owner.clone();
                budget.updated_at = at_ms;
                self.upsert_budget(budget, at_ms)?;
                bump_import(&mut report, "budgets");
            }
        }
        if let Some(rows) = document.get("recurring").and_then(Value::as_array) {
            for row in rows {
                let mut rule: RecurringRule = serde_json::from_value(row.clone())?;
                rule.owner = owner.clone();
                rule.updated_at = at_ms;
                self.upsert_recurring(rule, at_ms)?;
                bump_import(&mut report, "recurring");
            }
        }
        if let Some(rows) = document.get("journal").and_then(Value::as_array) {
            for row in rows {
                let mut entry: JournalEntry = serde_json::from_value(row.clone())?;
                entry.owner = owner.clone();
                entry.updated_at = at_ms;
                self.upsert_journal(entry, at_ms)?;
                bump_import(&mut report, "journal");
            }
        }
        if let Some(rows) = document.get("goals").and_then(Value::as_array) {
            for row in rows {
                let mut goal: SavingsGoal = serde_json::from_value(row.clone())?;
                goal.owner = owner.clone();
                goal.updated_at = at_ms;
                self.upsert_goal(goal, at_ms)?;
                bump_import(&mut report, "goals");
            }
        }
        if let Some(rows) = document.get("transactions").and_then(Value::as_array) {
            // Investments before returns, so quantity validation sees holdings.
            let mut parsed: Vec<Transaction> = Vec::with_capacity(rows.len());
            for row in rows {
                parsed.push(serde_json::from_value(row.clone())?);
            }
            parsed.sort_by_key(|tx| tx.tx_type == TxType::InvestmentReturn);
            for mut tx in parsed {
                tx.owner = owner.clone();
                tx.updated_at = at_ms;
                self.upsert_transaction(tx, at_ms)?;
                bump_import(&mut report, "transactions");
            }
        }

        Ok(report)
    }

    // ---- NIP-47 Nostr Wallet Connect (NWC) ---------------------------------

    /// Validate a `nostr+walletconnect://` URI and return non-secret metadata.
    pub fn nwc_info(&self, uri: &str) -> Result<NwcInfo, ContractError> {
        let conn = NwcConnection::parse(uri)?;
        Ok(conn.info())
    }

    /// Query the connected NWC wallet's balance in satoshis.
    pub fn nwc_balance_sats(&self, uri: &str) -> Result<i64, ContractError> {
        let conn = NwcConnection::parse(uri)?;
        Ok(conn.get_balance_sats()?)
    }

    /// Fetch settled Lightning payments from an NWC wallet, deduplicate against
    /// existing ledger entries (by `id` and `preimage`), and save new records.
    pub fn nwc_sync_transactions(
        &self,
        uri: &str,
        account_id: Option<&str>,
        limit: u32,
        at_ms: i64,
    ) -> Result<PullReport, ContractError> {
        let owner = self.active_owner()?;
        let conn = NwcConnection::parse(uri)?;
        let nwc_txs = conn.list_transactions(limit, None)?;
        let existing = self.list_transactions()?;
        let existing_ids: std::collections::HashSet<String> =
            existing.iter().map(|t| t.id.clone()).collect();
        let existing_preimages: std::collections::HashSet<String> = existing
            .iter()
            .filter_map(|t| t.preimage.clone())
            .filter(|p| !p.is_empty())
            .collect();

        let mut report = PullReport {
            fetched: nwc_txs.len(),
            ..Default::default()
        };
        for item in &nwc_txs {
            let Some(tx) = nwc_tx_to_transaction(item, &owner, account_id) else {
                continue;
            };
            if existing_ids.contains(&tx.id) {
                continue;
            }
            if tx
                .preimage
                .as_deref()
                .is_some_and(|p| existing_preimages.contains(p))
            {
                continue;
            }
            self.save_and_queue(
                SyncEntity::Transaction,
                &tx.id,
                &tx.owner,
                tx.updated_at.max(at_ms),
                &tx,
                at_ms,
            )?;
            report.merged += 1;
        }
        Ok(report)
    }

    // ---- Price -------------------------------------------------------------

    pub fn refresh_price(&self, currency: &str) -> Result<PriceQuote, ContractError> {
        let quote = fetch_btc_rate(currency)?;
        {
            let mut guard = self
                .rates
                .write()
                .map_err(|_| ContractError::Internal("rates write lock".into()))?;
            guard.insert(quote.currency.clone(), quote.clone());
            self.store
                .put_meta("btc_rates", &serde_json::to_string(&*guard)?)?;
        }
        Ok(quote)
    }

    pub fn cached_rates(&self) -> Result<Vec<PriceQuote>, ContractError> {
        let guard = self
            .rates
            .read()
            .map_err(|_| ContractError::Internal("rates read lock".into()))?;
        Ok(guard.values().cloned().collect())
    }

    pub fn convert_sats_to_fiat(sats: i64, btc_rate: f64) -> Result<f64, ContractError> {
        sats_to_fiat(sats, btc_rate)
            .ok_or_else(|| DomainError::Validation("invalid BTC rate".into()).into())
    }

    pub fn convert_fiat_to_sats(fiat: f64, btc_rate: f64) -> Result<i64, ContractError> {
        fiat_to_sats(fiat, btc_rate)
            .ok_or_else(|| DomainError::Validation("invalid BTC rate".into()).into())
    }

    // ---- JSON dispatcher ---------------------------------------------------

    /// Stable JSON entry point used by the C ABI and all native bridges.
    /// Request: `{ "method": "transactions.upsert", "params": { ... } }`.
    pub fn invoke_json(&self, request: &str) -> String {
        match self.invoke_value(request) {
            Ok(data) => json!({ "ok": true, "data": data }).to_string(),
            Err(err) => json!({ "ok": false, "error": err.to_string() }).to_string(),
        }
    }

    fn invoke_value(&self, request: &str) -> Result<Value, ContractError> {
        let request: Value = serde_json::from_str(request)?;
        let method = request
            .get("method")
            .and_then(Value::as_str)
            .unwrap_or_default();
        let params = request.get("params").cloned().unwrap_or(Value::Null);
        let at_ms = params
            .get("nowMs")
            .and_then(Value::as_i64)
            .unwrap_or_else(now_ms);

        let data = match method {
            "core.status" => json!({
                "owner": self.active_owner()?,
                "authenticated": self.is_authenticated()?,
                "relays": self.relays()?,
                "pending": self.pending_count()?,
            }),
            "auth.info" => self.account_info()?,
            "auth.generate" => serde_json::to_value(self.generate_account(at_ms)?)?,
            "auth.import" => {
                let secret = require_str(&params, "secret")?;
                let claim = params
                    .get("claimGuest")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                serde_json::to_value(self.import_account(secret, claim, at_ms)?)?
            }
            "auth.nip46.connect" => {
                let input = require_str(&params, "input")?;
                let claim = params
                    .get("claimGuest")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                serde_json::to_value(self.connect_remote_signer(input, claim, at_ms)?)?
            }
            "auth.nip46.restore" => {
                let session = require_str(&params, "session")?;
                let claim = params
                    .get("claimGuest")
                    .and_then(Value::as_bool)
                    .unwrap_or(true);
                serde_json::to_value(self.restore_remote_signer(session, claim, at_ms)?)?
            }
            "auth.nip46.start" => self.start_nostr_connect()?,
            "auth.nip46.poll" => {
                let id = require_str(&params, "id")?;
                self.poll_nostr_connect(id, at_ms)?
            }
            "auth.nip46.cancel" => {
                let id = require_str(&params, "id")?;
                self.cancel_nostr_connect(id)?;
                Value::Null
            }
            "auth.logout" => {
                self.logout(at_ms)?;
                Value::Null
            }
            "data.eraseAll" => {
                self.erase_all_data(at_ms)?;
                Value::Null
            }
            "auth.signEvent" => self.sign_event(&params)?,
            "profile.fetch" => serde_json::to_value(self.fetch_profile()?)?,
            "profile.publish" => {
                let profile: ProfileMetadata = serde_json::from_value(params)?;
                serde_json::to_value(self.publish_profile(&profile)?)?
            }
            "auth.encrypt" => {
                let recipient = require_str(&params, "recipient")?;
                let plaintext = require_str(&params, "plaintext")?;
                let scheme = scheme_from(&params);
                Value::String(self.encrypt(recipient, plaintext, scheme)?)
            }
            "auth.decrypt" => {
                let sender = require_str(&params, "sender")?;
                let ciphertext = require_str(&params, "ciphertext")?;
                let scheme = scheme_from(&params);
                Value::String(self.decrypt(sender, ciphertext, scheme)?)
            }
            "relays.list" => serde_json::to_value(self.relays()?)?,
            "relays.add" => {
                let url = require_str(&params, "url")?;
                serde_json::to_value(self.add_relay(url)?)?
            }
            "relays.remove" => {
                let url = require_str(&params, "url")?;
                serde_json::to_value(self.remove_relay(url)?)?
            }
            "relays.probe" => serde_json::to_value(self.probe_relays()?)?,
            "relays.pullNip65" => serde_json::to_value(self.pull_nip65_relays()?)?,
            "relays.publishNip65" => serde_json::to_value(self.publish_nip65_relays()?)?,
            "dashboard.snapshot" => {
                let start = params
                    .get("periodStartMs")
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let end = params
                    .get("periodEndMs")
                    .and_then(Value::as_i64)
                    .unwrap_or(i64::MAX);
                serde_json::to_value(self.dashboard_snapshot(start, end)?)?
            }
            "dashboard.netWorth" => {
                let currency = params
                    .get("currency")
                    .and_then(Value::as_str)
                    .unwrap_or("USD");
                serde_json::to_value(self.net_worth_snapshot(currency)?)?
            }
            "accounts.list" => serde_json::to_value(self.list_accounts()?)?,
            "accounts.balances" => serde_json::to_value(self.account_balances()?)?,
            "accounts.upsert" => {
                let account: LedgerAccount = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_account(account, at_ms)?)?
            }
            "accounts.setDefault" => serde_json::to_value(
                self.set_default_account(require_str(&params, "id")?, at_ms)?,
            )?,
            "accounts.delete" => {
                self.delete_account(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "assets.list" => serde_json::to_value(self.list_assets()?)?,
            "assets.positions" => serde_json::to_value(self.list_asset_positions()?)?,
            "assets.upsert" => {
                let asset: InvestmentAsset = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_asset(asset, at_ms)?)?
            }
            "assets.delete" => {
                self.delete_asset(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "transactions.list" => {
                let filter: TransactionFilter =
                    serde_json::from_value(params.clone()).unwrap_or_default();
                serde_json::to_value(self.filter_transactions(&filter)?)?
            }
            "transactions.upsert" => {
                let tx: Transaction = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_transaction(tx, at_ms)?)?
            }
            "transactions.delete" => {
                self.delete_transaction(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "transactions.stats" => serde_json::to_value(self.transaction_stats(at_ms)?)?,
            "transactions.spendingByCategory" => {
                let days = params.get("days").and_then(Value::as_u64).unwrap_or(30) as u32;
                serde_json::to_value(self.spending_by_category(days, at_ms)?)?
            }
            "transactions.categoryTrends" => {
                let category_id = require_str(&params, "categoryId")?;
                let days = params.get("days").and_then(Value::as_u64).unwrap_or(30) as u32;
                serde_json::to_value(self.category_trends(category_id, days, at_ms)?)?
            }
            "transactions.spendingTrend" => {
                let days = params.get("days").and_then(Value::as_u64).unwrap_or(30) as u32;
                serde_json::to_value(self.spending_trend(days, at_ms)?)?
            }
            "transactions.exportCsv" => Value::String(self.export_transactions_csv()?),
            "journal.list" => {
                let filter: JournalFilter =
                    serde_json::from_value(params.clone()).unwrap_or_default();
                serde_json::to_value(self.filter_journal(&filter)?)?
            }
            "journal.upsert" => {
                let entry: JournalEntry = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_journal(entry, at_ms)?)?
            }
            "journal.delete" => {
                self.delete_journal(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "journal.tags" => serde_json::to_value(self.journal_tags()?)?,
            "categories.list" => serde_json::to_value(self.list_categories()?)?,
            "categories.upsert" => {
                let category: Category = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_category(category, at_ms)?)?
            }
            "categories.delete" => {
                self.delete_category(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "budgets.list" => serde_json::to_value(self.list_budgets()?)?,
            "budgets.upsert" => {
                let budget: Budget = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_budget(budget, at_ms)?)?
            }
            "budgets.delete" => {
                self.delete_budget(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "budgets.progress" => {
                serde_json::to_value(self.budget_progress(require_str(&params, "id")?, at_ms)?)?
            }
            "budgets.allProgress" => serde_json::to_value(self.all_budget_progress(at_ms)?)?,
            "budgets.alerts" => serde_json::to_value(self.budget_alerts(at_ms)?)?,
            "recurring.list" => serde_json::to_value(self.list_recurring()?)?,
            "recurring.upsert" => {
                let rule: RecurringRule = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_recurring(rule, at_ms)?)?
            }
            "recurring.delete" => {
                self.delete_recurring(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "recurring.generateDue" => json!(self.generate_due_recurring(at_ms)?),
            "recurring.upcoming" => {
                let days = params.get("days").and_then(Value::as_u64).unwrap_or(30) as u32;
                serde_json::to_value(self.upcoming_recurring(days, at_ms)?)?
            }
            "recurring.stats" => serde_json::to_value(self.recurring_stats(at_ms)?)?,
            "goals.list" => serde_json::to_value(self.list_goals()?)?,
            "goals.upsert" => {
                let goal: SavingsGoal = serde_json::from_value(params)?;
                serde_json::to_value(self.upsert_goal(goal, at_ms)?)?
            }
            "goals.delete" => {
                self.delete_goal(require_str(&params, "id")?, at_ms)?;
                Value::Null
            }
            "goals.progress" => serde_json::to_value(self.all_goal_progress()?)?,
            "preferences.get" => serde_json::to_value(self.get_preferences()?)?,
            "preferences.save" => {
                let patch: PreferencesPatch =
                    serde_json::from_value(params.clone()).unwrap_or_default();
                serde_json::to_value(self.save_preferences_patch(patch, at_ms)?)?
            }
            "sync.status" => serde_json::to_value(self.sync_status()?)?,
            "sync.flush" => serde_json::to_value(self.sync_flush(at_ms)?)?,
            "sync.pull" => {
                let full = params.get("full").and_then(Value::as_bool).unwrap_or(false);
                serde_json::to_value(self.sync_pull_with_options(at_ms, full)?)?
            }
            "sync.pullZaps" => serde_json::to_value(self.sync_pull_zaps(at_ms)?)?,
            "sync.retryNow" => serde_json::to_value(self.sync_retry_now(at_ms)?)?,
            "backup.export" => serde_json::to_value(self.export_backup(at_ms)?)?,
            "backup.import" => {
                let ciphertext = require_str(&params, "ciphertext")?;
                serde_json::to_value(self.import_backup(ciphertext, at_ms)?)?
            }
            "nwc.info" => {
                let uri = require_str(&params, "uri")?;
                serde_json::to_value(self.nwc_info(uri)?)?
            }
            "nwc.balance" => {
                let uri = require_str(&params, "uri")?;
                json!({ "balanceSats": self.nwc_balance_sats(uri)? })
            }
            "nwc.syncTransactions" => {
                let uri = require_str(&params, "uri")?;
                let account_id = params.get("accountId").and_then(Value::as_str);
                let limit = params.get("limit").and_then(Value::as_u64).unwrap_or(50) as u32;
                serde_json::to_value(self.nwc_sync_transactions(uri, account_id, limit, at_ms)?)?
            }
            "price.refresh" => {
                let currency = require_str(&params, "currency")?;
                serde_json::to_value(self.refresh_price(currency)?)?
            }
            "price.cached" => serde_json::to_value(self.cached_rates()?)?,
            "price.satsToFiat" => {
                let sats = params.get("sats").and_then(Value::as_i64).unwrap_or(0);
                let rate = params.get("rate").and_then(Value::as_f64).unwrap_or(0.0);
                json!(Self::convert_sats_to_fiat(sats, rate)?)
            }
            "price.fiatToSats" => {
                let fiat = params.get("fiat").and_then(Value::as_f64).unwrap_or(0.0);
                let rate = params.get("rate").and_then(Value::as_f64).unwrap_or(0.0);
                json!(Self::convert_fiat_to_sats(fiat, rate)?)
            }
            other => {
                return Err(DomainError::Validation(format!("unknown method: {other}")).into());
            }
        };
        Ok(data)
    }

    // ---- Internal helpers --------------------------------------------------

    fn owner_or_active(&self, owner: &str) -> Result<String, ContractError> {
        let active = self.active_owner()?;
        let trimmed = owner.trim();
        // Native DTOs default `owner` to "guest". Once an account is active that
        // must mean "current account", never "store this in the guest workspace".
        if trimmed.is_empty() || (trimmed == GUEST_OWNER && active != GUEST_OWNER) {
            Ok(active)
        } else {
            Ok(trimmed.to_string())
        }
    }

    fn ensure_exists(&self, entity: SyncEntity, id: &str) -> Result<(), ContractError> {
        if self.store.get_record(entity, id)?.is_none() {
            return Err(DomainError::NotFound(format!("{}:{id}", entity.as_str())).into());
        }
        Ok(())
    }

    fn validate_transaction_rules(
        &self,
        tx: &Transaction,
        accounts: &[LedgerAccount],
    ) -> Result<(), ContractError> {
        if matches!(tx.tx_type, TxType::Income | TxType::Expense) {
            if let Some(category_id) = tx.category.as_deref().filter(|s| !s.trim().is_empty()) {
                let categories = self.list_categories()?;
                let category = categories
                    .iter()
                    .find(|c| c.id == category_id)
                    .ok_or_else(|| DomainError::Validation("invalid category".into()))?;
                let expected = if tx.tx_type == TxType::Income {
                    CategoryType::Income
                } else {
                    CategoryType::Expense
                };
                if category.category_type != expected
                    && category.category_type != CategoryType::Both
                {
                    return Err(DomainError::Validation(format!(
                        "category {} cannot be used for {:?} transactions",
                        category.name, tx.tx_type
                    ))
                    .into());
                }
            }
        }

        match tx.tx_type {
            TxType::Transfer => {}
            TxType::Investment => {
                let account_id = tx.from_account_id.as_deref().ok_or_else(|| {
                    DomainError::Validation("investment needs a cash account".into())
                })?;
                self.assert_account_currency(tx, account_id, accounts)?;
            }
            TxType::InvestmentReturn => {
                let account_id = tx
                    .to_account_id
                    .as_deref()
                    .ok_or_else(|| DomainError::Validation("return needs a cash account".into()))?;
                self.assert_account_currency(tx, account_id, accounts)?;
                if let (Some(asset_id), Some(qty)) = (tx.asset_id.as_deref(), tx.asset_quantity) {
                    if qty > 0.0 {
                        let held = self.available_asset_quantity(asset_id, &tx.id)?;
                        if qty > held + 1e-9 {
                            return Err(DomainError::InsufficientAssetQuantity {
                                requested: qty.to_string(),
                                available: held.to_string(),
                            }
                            .into());
                        }
                    }
                }
            }
            _ => {}
        }
        Ok(())
    }

    fn assert_account_currency(
        &self,
        tx: &Transaction,
        account_id: &str,
        accounts: &[LedgerAccount],
    ) -> Result<(), ContractError> {
        let Some(account) = accounts.iter().find(|a| a.id == account_id) else {
            return Ok(());
        };
        if tx.unit != account.currency {
            return Err(
                DomainError::Validation("amount must be in the account currency".into()).into(),
            );
        }
        Ok(())
    }

    fn available_asset_quantity(
        &self,
        asset_id: &str,
        exclude_id: &str,
    ) -> Result<f64, ContractError> {
        let txs = self.list_transactions()?;
        let mut held = 0.0;
        for tx in txs.iter().filter(|t| t.id != exclude_id) {
            if tx.asset_id.as_deref() != Some(asset_id) {
                continue;
            }
            let qty = tx.asset_quantity.unwrap_or(0.0);
            match tx.tx_type {
                TxType::Investment => held += qty,
                TxType::InvestmentReturn => held -= qty,
                _ => {}
            }
        }
        Ok(held)
    }

    fn save_and_queue<T: Serialize>(
        &self,
        entity: SyncEntity,
        id: &str,
        owner: &str,
        updated_at: i64,
        value: &T,
        at_ms: i64,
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
            now_ms: at_ms,
        })?;
        Ok(())
    }

    fn save_local<T: Serialize>(
        &self,
        entity: SyncEntity,
        id: &str,
        owner: &str,
        updated_at: i64,
        value: &T,
    ) -> Result<(), ContractError> {
        let payload = serde_json::to_value(value)?;
        self.store.put_record(StoredRecord {
            entity,
            id: id.to_string(),
            owner: owner.to_string(),
            updated_at,
            payload,
        })?;
        Ok(())
    }

    fn delete_and_queue(
        &self,
        entity: SyncEntity,
        id: &str,
        at_ms: i64,
    ) -> Result<(), ContractError> {
        let owner = self.active_owner()?;
        self.store.delete_record(entity, id)?;
        self.sync.enqueue(EnqueueMutation {
            entity,
            entity_id: id,
            op: OutboxOp::Delete,
            owner: &owner,
            payload: None,
            updated_at: at_ms,
            now_ms: at_ms,
        })?;
        Ok(())
    }

    fn list_typed<T: DeserializeOwned>(&self, entity: SyncEntity) -> Result<Vec<T>, ContractError> {
        let owner = self.active_owner()?;
        let rows = self.store.list_records(entity, &owner)?;
        let mut out = Vec::with_capacity(rows.len());
        for row in rows {
            let mut payload = match row.payload {
                Value::Object(map) => Value::Object(map),
                _ => Value::Object(serde_json::Map::new()),
            };
            if let Some(obj) = payload.as_object_mut() {
                let needs_id = obj
                    .get("id")
                    .and_then(Value::as_str)
                    .is_none_or(|s| s.trim().is_empty());
                if needs_id {
                    obj.insert("id".into(), Value::String(row.id));
                }
                let needs_owner = obj
                    .get("owner")
                    .and_then(Value::as_str)
                    .is_none_or(|s| s.trim().is_empty());
                if needs_owner {
                    obj.insert("owner".into(), Value::String(row.owner));
                }
                let needs_updated = obj
                    .get("updatedAt")
                    .and_then(Value::as_i64)
                    .is_none_or(|ts| ts == 0);
                if needs_updated && row.updated_at > 0 {
                    obj.insert("updatedAt".into(), Value::Number(row.updated_at.into()));
                }
            }
            out.push(serde_json::from_value(payload)?);
        }
        Ok(out)
    }

    fn set_last_synced(&self, at_ms: i64) -> Result<(), ContractError> {
        {
            let mut guard = self
                .last_synced_at
                .write()
                .map_err(|_| ContractError::Internal("last synced write lock".into()))?;
            *guard = at_ms;
        }
        self.store.put_meta("last_synced_at", &at_ms.to_string())?;
        Ok(())
    }
}

// The core is shared across Swift actors / Kotlin coroutines / desktop threads.
const _: fn() = || {
    fn assert_send_sync<T: Send + Sync>() {}
    assert_send_sync::<PocketZapCore>();
};

fn bump_import(report: &mut BackupImport, entity: &str) {
    *report.entities.entry(entity.to_string()).or_insert(0) += 1;
    report.imported += 1;
}

fn csv_escape(raw: &str) -> String {
    if raw.contains([',', '"', '\n', '\r']) {
        format!("\"{}\"", raw.replace('"', "\"\""))
    } else {
        raw.to_string()
    }
}

fn tx_type_name(tx_type: TxType) -> &'static str {
    match tx_type {
        TxType::Income => "income",
        TxType::Expense => "expense",
        TxType::Transfer => "transfer",
        TxType::Investment => "investment",
        TxType::InvestmentReturn => "investment_return",
        TxType::Adjustment => "adjustment",
    }
}

fn scheme_from(params: &Value) -> EncryptionScheme {
    match params.get("scheme").and_then(Value::as_str) {
        Some("nip44") => EncryptionScheme::Nip44,
        _ => EncryptionScheme::Nip04,
    }
}

fn require_str<'a>(params: &'a Value, key: &str) -> Result<&'a str, ContractError> {
    params
        .get(key)
        .and_then(Value::as_str)
        .ok_or_else(|| DomainError::Validation(format!("missing `{key}`")).into())
}

fn calculate_trend(values: &[f64]) -> String {
    if values.len() < 2 {
        return "stable".into();
    }
    let mid = values.len() / 2;
    let first: f64 = values[..mid].iter().sum::<f64>() / mid as f64;
    let second_len = values.len() - mid;
    let second: f64 = values[mid..].iter().sum::<f64>() / second_len as f64;
    if first <= f64::EPSILON {
        return "stable".into();
    }
    let change = (second - first) / first * 100.0;
    if change > 10.0 {
        "increasing".into()
    } else if change < -10.0 {
        "decreasing".into()
    } else {
        "stable".into()
    }
}

/// UTC month window containing `at_ms`, expressed as `[start, end)`.
fn month_range_ms(at_ms: i64) -> (i64, i64) {
    pocketzap_domain::period_range_ms(BudgetPeriod::Monthly, 0, None, at_ms)
}

#[cfg(test)]
mod tests {
    use super::*;
    use pocketzap_domain::{JournalEntry, JournalMood};

    fn account() -> LedgerAccount {
        LedgerAccount {
            id: "acc_1".into(),
            owner: GUEST_OWNER.into(),
            name: "Lightning".into(),
            currency: CurrencyCode::Sats,
            opening_balance: 1_000.0,
            is_default: true,
            created_at: 10,
            updated_at: 10,
        }
    }

    fn transaction(id: &str, tx_type: TxType, amount: f64) -> Transaction {
        Transaction {
            id: id.into(),
            owner: GUEST_OWNER.into(),
            tx_type,
            amount,
            unit: CurrencyCode::Sats,
            fiat_amount: None,
            fiat_currency: None,
            sats_amount: Some(amount as i64),
            description: Some("test".into()),
            category: None,
            direction: None,
            account_id: Some("acc_1".into()),
            from_account_id: None,
            to_account_id: None,
            target_amount: None,
            asset_id: None,
            asset_quantity: None,
            tags: Vec::new(),
            attachment_url: None,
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
        }
    }

    #[test]
    fn end_to_end_guest_to_account_claim_and_dashboard() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        assert_eq!(core.active_owner().unwrap(), GUEST_OWNER);
        core.upsert_account(account(), 10).unwrap();
        core.upsert_transaction(
            transaction("tx_1", TxType::Income, 210.0),
            1_700_000_000_000,
        )
        .unwrap();

        let claimed = core
            .set_active_owner("npub_alice", true, 1_700_000_005_000)
            .unwrap();
        assert_eq!(claimed, 2);

        let snap = core
            .dashboard_snapshot(1_699_000_000_000, 1_701_000_000_000)
            .unwrap();
        assert_eq!(snap.owner, "npub_alice");
        assert_eq!(snap.primary_cash_balance, 1_210.0);
        assert_eq!(snap.period_totals.income, 210.0);
        assert_eq!(snap.sync.pending, 2);
    }

    #[test]
    fn set_default_account_is_exclusive() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        for id in ["a1", "a2"] {
            let response = core.invoke_json(&format!(
                r#"{{"method":"accounts.upsert","params":{{"id":"{id}","owner":"guest","name":"{id}","currency":"SATS","openingBalance":0,"isDefault":false,"createdAt":1,"updatedAt":1}}}}"#
            ));
            assert_eq!(serde_json::from_str::<Value>(&response).unwrap()["ok"], true);
        }
        let response = core.invoke_json(r#"{"method":"accounts.setDefault","params":{"id":"a2"}}"#);
        let parsed: Value = serde_json::from_str(&response).unwrap();
        assert_eq!(parsed["ok"], true);
        let defaults: Vec<&Value> = parsed["data"]
            .as_array()
            .unwrap()
            .iter()
            .filter(|account| account["isDefault"] == true)
            .collect();
        assert_eq!(defaults.len(), 1);
        assert_eq!(defaults[0]["id"], "a2");
    }

    #[test]
    fn invoke_json_dispatches_crud() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        let created = core.invoke_json(
            r#"{"method":"accounts.upsert","params":{"id":"a1","owner":"guest","name":"Cash","currency":"SATS","openingBalance":500,"isDefault":true,"createdAt":1,"updatedAt":1}}"#,
        );
        let parsed: Value = serde_json::from_str(&created).unwrap();
        assert_eq!(parsed["ok"], Value::Bool(true));

        let listed = core.invoke_json(r#"{"method":"accounts.list"}"#);
        let parsed: Value = serde_json::from_str(&listed).unwrap();
        assert_eq!(parsed["data"].as_array().unwrap().len(), 1);

        let balances = core.invoke_json(r#"{"method":"accounts.balances"}"#);
        let parsed: Value = serde_json::from_str(&balances).unwrap();
        assert_eq!(parsed["data"][0]["accountId"], "a1");
        assert_eq!(parsed["data"][0]["balance"], 500.0);

        let positions = core.invoke_json(r#"{"method":"assets.positions"}"#);
        let parsed: Value = serde_json::from_str(&positions).unwrap();
        assert!(parsed["data"].as_array().unwrap().is_empty());

        let bad = core.invoke_json(r#"{"method":"nope"}"#);
        let parsed: Value = serde_json::from_str(&bad).unwrap();
        assert_eq!(parsed["ok"], Value::Bool(false));
    }

    #[test]
    fn erase_all_data_returns_to_fresh_guest_workspace() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        core.generate_account(20).unwrap();
        core.upsert_account(account(), 10).unwrap();
        assert!(core.is_authenticated().unwrap());
        assert!(!core.list_accounts().unwrap().is_empty());

        core.erase_all_data(30).unwrap();

        assert!(!core.is_authenticated().unwrap());
        assert_eq!(core.active_owner().unwrap(), GUEST_OWNER);
        assert!(core.list_accounts().unwrap().is_empty());
        assert!(core.cached_rates().unwrap().is_empty());
        assert_eq!(core.last_synced(), 0);
    }

    #[test]
    fn rejects_cross_currency_transfer() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        core.upsert_account(account(), 10).unwrap();
        core.upsert_account(
            LedgerAccount {
                id: "acc_thb".into(),
                owner: GUEST_OWNER.into(),
                name: "THB".into(),
                currency: CurrencyCode::Thb,
                opening_balance: 0.0,
                is_default: false,
                created_at: 10,
                updated_at: 10,
            },
            10,
        )
        .unwrap();
        let mut tx = transaction("tx_transfer", TxType::Transfer, 100.0);
        tx.account_id = None;
        tx.from_account_id = Some("acc_1".into());
        tx.to_account_id = Some("acc_thb".into());
        assert!(core.upsert_transaction(tx, 20).is_err());
    }

    #[test]
    fn budget_progress_uses_category_and_period() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        core.upsert_account(account(), 10).unwrap();
        core.upsert_budget(
            Budget {
                id: "b1".into(),
                owner: GUEST_OWNER.into(),
                name: "Food".into(),
                category_id: "food".into(),
                amount: 1000.0,
                currency: None,
                period: BudgetPeriod::Monthly,
                start_date: 0,
                end_date: None,
                alert_threshold: 0.7,
                rollover: false,
                is_active: true,
                created_at: 1,
                updated_at: 1,
            },
            1_700_000_000_000,
        )
        .unwrap();
        let mut spend = transaction("tx_spend", TxType::Expense, 800.0);
        spend.category = Some("food".into());
        spend.created_at = 1_700_000_000_000;
        core.upsert_transaction(spend, 1_700_000_000_000).unwrap();
        let progress = core.budget_progress("b1", 1_700_000_000_000).unwrap();
        assert_eq!(progress.spent, 800.0);
        assert_eq!(progress.health, BudgetHealth::Warning);
    }

    #[test]
    fn journal_roundtrip_and_tags() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        core.upsert_journal(
            JournalEntry {
                id: "j1".into(),
                owner: GUEST_OWNER.into(),
                title: "Morning".into(),
                text: "Felt good".into(),
                tag: "personal".into(),
                tags: vec!["personal".into(), "gratitude".into()],
                mood: Some(JournalMood::Good),
                linked_transaction: None,
                event_id: None,
                created_at: 1_700_000_000,
                updated_at: 1_700_000_000_000,
            },
            1_700_000_000_000,
        )
        .unwrap();
        assert_eq!(core.list_journal().unwrap().len(), 1);
        let tags = core.journal_tags().unwrap();
        assert_eq!(tags.get("gratitude"), Some(&1));
    }

    #[test]
    fn guest_owner_default_is_reassigned_to_active_account() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        let info = core.generate_account(1).unwrap();
        let mut tx = transaction("tx_guest_default", TxType::Income, 10.0);
        tx.owner = GUEST_OWNER.into();
        let saved = core.upsert_transaction(tx, 100).unwrap();
        assert_eq!(saved.owner, info.pubkey);
        assert_eq!(core.list_transactions().unwrap().len(), 1);
    }

    #[test]
    fn encrypted_backup_roundtrip_restores_all_entities() {
        let core_a = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        let info = core_a.generate_account(1).unwrap();
        let nsec = info.nsec.clone().unwrap();

        let mut acc = account();
        acc.owner = String::new();
        core_a.upsert_account(acc, 10).unwrap();
        let mut tx = transaction("tx_backup", TxType::Expense, 42.0);
        tx.owner = String::new();
        tx.category = Some("food".into());
        core_a.upsert_transaction(tx, 1_700_000_000_000).unwrap();
        core_a
            .upsert_journal(
                JournalEntry {
                    id: "j_backup".into(),
                    owner: String::new(),
                    title: "Backed up".into(),
                    text: "hello".into(),
                    tag: "personal".into(),
                    tags: vec!["personal".into()],
                    mood: None,
                    linked_transaction: None,
                    event_id: None,
                    created_at: 1_700_000_000,
                    updated_at: 1_700_000_000_000,
                },
                1_700_000_000_000,
            )
            .unwrap();
        core_a
            .upsert_budget(
                Budget {
                    id: "b_backup".into(),
                    owner: String::new(),
                    name: "Food".into(),
                    category_id: "food".into(),
                    amount: 1000.0,
                    currency: None,
                    period: BudgetPeriod::Monthly,
                    start_date: 0,
                    end_date: None,
                    alert_threshold: 0.7,
                    rollover: false,
                    is_active: true,
                    created_at: 1,
                    updated_at: 1,
                },
                1_700_000_000_000,
            )
            .unwrap();

        let export = core_a.export_backup(1_700_000_100_000).unwrap();
        assert!(export.ciphertext.starts_with("?iv=") || export.ciphertext.contains("?iv="));
        assert_eq!(export.counts.get("transactions"), Some(&1));

        let core_b = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        core_b
            .import_account(&nsec, false, 1_700_000_200_000)
            .unwrap();
        let report = core_b
            .import_backup(&export.ciphertext, 1_700_000_200_000)
            .unwrap();
        assert!(report.imported >= 4);
        assert_eq!(core_b.list_transactions().unwrap().len(), 1);
        assert_eq!(core_b.list_journal().unwrap().len(), 1);
        assert_eq!(core_b.list_budgets().unwrap().len(), 1);
        assert_eq!(core_b.list_accounts().unwrap().len(), 1);
    }

    #[test]
    fn recurring_generation_creates_due_transactions() {
        use pocketzap_domain::{RecurringFrequency, RecurringRule};

        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        core.upsert_account(account(), 10).unwrap();
        let day = 86_400_000i64;
        core.upsert_recurring(
            RecurringRule {
                id: "r1".into(),
                owner: GUEST_OWNER.into(),
                name: "Rent".into(),
                description: String::new(),
                amount: 500.0,
                unit: CurrencyCode::Sats,
                account_id: None,
                tx_type: TxType::Expense,
                category_id: Some("bills".into()),
                frequency: RecurringFrequency::Daily,
                interval: 1,
                start_date: 1_000,
                end_date: None,
                count: Some(3),
                day_of_week: None,
                day_of_month: None,
                month_of_year: None,
                is_active: true,
                last_generated: None,
                next_due: 1_000,
                generated_count: 0,
                created_at: 10,
                updated_at: 10,
            },
            10,
        )
        .unwrap();

        let generated = core.generate_due_recurring(1_000 + 2 * day + 1).unwrap();
        assert_eq!(generated, 3);
        assert_eq!(core.list_transactions().unwrap().len(), 3);
        let mut rules = core.list_recurring().unwrap();
        let rule = rules.remove(0);
        assert_eq!(rule.generated_count, 3);
    }

    #[test]
    fn generated_account_can_sign_events() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        let info = core.generate_account(1).unwrap();
        assert!(info.nsec.is_some());
        let signed = core
            .sign_event(&json!({
                "kind": 30078,
                "created_at": 1_700_000_000,
                "tags": [["d", "zapjournal:journal:j1"]],
                "content": "encrypted"
            }))
            .unwrap();
        assert!(signed.get("sig").is_some());
        assert_eq!(signed["pubkey"], Value::String(info.pubkey));
    }

    #[test]
    fn preferences_roundtrip_and_partial_merge() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        let initial = core.get_preferences().unwrap();
        assert_eq!(initial.app_lang, None);
        assert_eq!(initial.hide_balances, None);

        let saved_lang = core
            .save_preferences(Some("lo".to_string()), None, 100)
            .unwrap();
        assert_eq!(saved_lang.app_lang.as_deref(), Some("lo"));
        assert_eq!(saved_lang.hide_balances, None);

        let saved_privacy = core.save_preferences(None, Some(true), 200).unwrap();
        assert_eq!(saved_privacy.app_lang.as_deref(), Some("lo"));
        assert_eq!(saved_privacy.hide_balances, Some(true));

        let raw = core.invoke_json(&json!({"method": "preferences.get", "params": {}}).to_string());
        let via_json: Value = serde_json::from_str(&raw).unwrap();
        assert_eq!(via_json["ok"], json!(true));
        assert_eq!(via_json["data"]["appLang"], json!("lo"));
        assert_eq!(via_json["data"]["hideBalances"], json!(true));
    }

    #[test]
    fn list_typed_self_heals_legacy_web_records_missing_id_and_null_fields() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        let owner = core.active_owner().unwrap();

        // Simulate a journal row already stored in SQLite without `id`, `owner`, or `title`.
        core.store
            .put_record(StoredRecord {
                entity: SyncEntity::Journal,
                id: "journal_old_web".into(),
                owner: owner.clone(),
                updated_at: 1_700_000_000_000,
                payload: json!({
                    "title": null,
                    "text": "Hello from old web",
                    "tag": null,
                    "tags": null,
                    "created_at": 1_700_000_000
                }),
            })
            .unwrap();

        // Simulate a web transaction using `currency` instead of `fiatCurrency`, null `unit`, and no `id`.
        core.store
            .put_record(StoredRecord {
                entity: SyncEntity::Transaction,
                id: "manual_old_web".into(),
                owner: owner.clone(),
                updated_at: 1_700_000_001_000,
                payload: json!({
                    "type": "expense",
                    "amount": 500,
                    "unit": null,
                    "fiatAmount": 25000,
                    "currency": "LAK",
                    "isManual": true,
                    "created_at": 1_700_000_001_000_i64
                }),
            })
            .unwrap();

        // Simulate a web budget with null `categoryId` and missing `id`.
        core.store
            .put_record(StoredRecord {
                entity: SyncEntity::Budget,
                id: "budget_old_web".into(),
                owner: owner.clone(),
                updated_at: 1_700_000_002_000,
                payload: json!({
                    "name": "Monthly Overall",
                    "categoryId": null,
                    "amount": 100000,
                    "period": null,
                    "isActive": null
                }),
            })
            .unwrap();

        let journals = core.list_journal().unwrap();
        assert_eq!(journals.len(), 1);
        assert_eq!(journals[0].id, "journal_old_web");
        assert_eq!(journals[0].tag, "personal");

        let txs = core.list_transactions().unwrap();
        assert_eq!(txs.len(), 1);
        assert_eq!(txs[0].id, "manual_old_web");
        assert_eq!(txs[0].unit, CurrencyCode::Sats);
        assert_eq!(txs[0].fiat_currency, Some(CurrencyCode::Lak));

        let budgets = core.list_budgets().unwrap();
        assert_eq!(budgets.len(), 1);
        assert_eq!(budgets[0].id, "budget_old_web");
        assert!(budgets[0].is_active);

        let snap = core.dashboard_snapshot(0, i64::MAX).unwrap();
        assert_eq!(snap.primary_cash_balance, -500.0);
    }

    #[test]
    fn cross_currency_transfer_budget_currency_goals_csv_and_prefs() {
        let core = PocketZapCore::try_new(CoreConfig::default()).unwrap();
        // Two accounts in different currencies
        core.upsert_account(account(), 10).unwrap(); // acc_1: SATS, opening 1000
        core.upsert_account(
            LedgerAccount {
                id: "acc_lak".into(),
                owner: GUEST_OWNER.into(),
                name: "BCEL".into(),
                currency: CurrencyCode::Lak,
                opening_balance: 500_000.0,
                is_default: false,
                created_at: 10,
                updated_at: 10,
            },
            10,
        )
        .unwrap();

        // Cross-currency transfer WITH explicit target_amount succeeds
        let mut xfer = transaction("tx_fx", TxType::Transfer, 200_000.0);
        xfer.unit = CurrencyCode::Lak;
        xfer.from_account_id = Some("acc_lak".into());
        xfer.to_account_id = Some("acc_1".into());
        xfer.target_amount = Some(40_000.0);
        xfer.tags = vec!["btc-dca".into()];
        core.upsert_transaction(xfer, 1_700_000_000_000).unwrap();

        let balances = core.account_balances().unwrap();
        let lak = balances.iter().find(|b| b.account_id == "acc_lak").unwrap();
        let sats = balances.iter().find(|b| b.account_id == "acc_1").unwrap();
        assert_eq!(lak.balance, 300_000.0);
        assert_eq!(sats.balance, 41_000.0);

        // Currency-scoped budget ignores other currencies
        core.upsert_budget(
            Budget {
                id: "b_lak".into(),
                owner: GUEST_OWNER.into(),
                name: "Food LAK".into(),
                category_id: "food".into(),
                amount: 100_000.0,
                currency: Some(CurrencyCode::Lak),
                period: BudgetPeriod::Monthly,
                start_date: 0,
                end_date: None,
                alert_threshold: 0.7,
                rollover: false,
                is_active: true,
                created_at: 10,
                updated_at: 10,
            },
            1_700_000_000_000,
        )
        .unwrap();
        let mut lak_food = transaction("tx_food_lak", TxType::Expense, 50_000.0);
        lak_food.unit = CurrencyCode::Lak;
        lak_food.category = Some("food".into());
        lak_food.description = Some("Noodle soup".into());
        lak_food.created_at = 1_700_000_000_000;
        core.upsert_transaction(lak_food, 1_700_000_000_000).unwrap();

        let mut sats_food = transaction("tx_food_sats", TxType::Expense, 999.0);
        sats_food.unit = CurrencyCode::Sats;
        sats_food.category = Some("food".into());
        sats_food.created_at = 1_700_000_000_000;
        core.upsert_transaction(sats_food, 1_700_000_000_000).unwrap();

        let prog = core.budget_progress("b_lak", 1_700_000_000_000).unwrap();
        assert_eq!(prog.spent, 50_000.0);

        // Search & unit filter + CSV export
        let found = core
            .filter_transactions(&TransactionFilter {
                search: Some("noodle".into()),
                unit: Some("LAK".into()),
                ..Default::default()
            })
            .unwrap();
        assert_eq!(found.len(), 1);
        assert_eq!(found[0].id, "tx_food_lak");

        let csv = core.export_transactions_csv().unwrap();
        assert!(csv.contains("tx_food_lak"));
        assert!(csv.contains("btc-dca"));

        // Savings goal CRUD + progress
        core.upsert_goal(
            SavingsGoal {
                id: "goal_1".into(),
                owner: GUEST_OWNER.into(),
                name: "Stack 1M sats".into(),
                target_amount: 1_000_000.0,
                current_amount: 250_000.0,
                currency: CurrencyCode::Sats,
                deadline: None,
                icon: "⚡".into(),
                color: "#20C4D8".into(),
                is_completed: false,
                created_at: 10,
                updated_at: 10,
            },
            100,
        )
        .unwrap();
        let goal_prog = core.all_goal_progress().unwrap();
        assert_eq!(goal_prog.len(), 1);
        assert_eq!(goal_prog[0].percentage, 25.0);

        // Expanded preferences patch
        let prefs = core
            .save_preferences_patch(
                PreferencesPatch {
                    price_currency: Some("LAK".into()),
                    show_fiat: Some(true),
                    theme: Some("dark".into()),
                    auto_lock_seconds: Some(300),
                    ..Default::default()
                },
                200,
            )
            .unwrap();
        assert_eq!(prefs.price_currency.as_deref(), Some("LAK"));
        assert_eq!(prefs.show_fiat, Some(true));
        assert_eq!(prefs.theme.as_deref(), Some("dark"));
        assert_eq!(prefs.auto_lock_seconds, Some(300));
    }
}
