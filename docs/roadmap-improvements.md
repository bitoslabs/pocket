# PocketZap Platform Improvements & Feature Roadmap

This document tracks the cross-platform data model, relay sync, and product roadmap across `rust-core/`, Web, iOS/macOS, Android, and Desktop shells.

---

## Phase 1 — Core Data, Sync & Compatibility (Implemented in `rust-core`)

### Legacy Web Sync & Self-Healing
- **Hydrated NIP-78 merge & read**: `SyncEngine::merge_remote_envelope` stamps `id`, `owner`, `updatedAt`, and `eventId` into stored payloads (matching `apps/web/js/services/sync-service.js`), and `PocketZapCore::list_typed` self-heals any previously synced rows missing those keys.
- **Null-safe & alias-aware serde**: All domain structs (`Transaction`, `JournalEntry`, `Budget`, `Category`, `LedgerAccount`, `InvestmentAsset`, `RecurringRule`, `SyncedPreferences`, `SyncEnvelope`) accept legacy web aliases (`currency` → `fiatCurrency`, `event_id` → `eventId`, `created_at`/`updated_at`) and `null`/omitted fields safely.
- **Legacy `kind 4` / `kind 5` journal recovery**: `sync_pull` fetches pre-NIP-78 encrypted self-DM journal entries (`["app", "nostr-zap-journal"]`) and applies `kind 5` deletes.
- **Pagination & cursor safety**: `RelayPool::fetch_events_paginated` paginates backward with `until` (up to 5,000 events) so large accounts are never truncated. Incremental pulls overlap by 60s, never advance the cursor on 0-event offline pulls, reset on relay changes, and support `full: true` for manual pulls.
- **Automatic login & foreground sync**: Login sync pulls both NIP-78/legacy journal data and `kind 9735` zap receipts; iOS/macOS (`scenePhase`) and Android (`MainActivity.onResume`) run throttled foreground resume sync every 2 minutes.

### Expanded Core Models & FFI Contract
- **Currency-scoped budgets**: `Budget.currency` filters `budget_progress_at` so multi-currency expenses are never summed together.
- **Multi-currency recurring rules**: `RecurringRule.unit` and `RecurringRule.account_id` are applied when `generate_due_recurring` creates transactions.
- **Cross-currency transfers, tags & attachments**: `Transaction.target_amount` unlocks fiat ⇄ BTC/sats transfers between accounts of different currencies; `tags` and `attachment_url` support tagging and receipt links.
- **Transaction search & CSV export**: `transactions.list` supports `search`, `accountId`, and `unit` filters; `transactions.exportCsv` exports RFC-4180 CSV.
- **Savings Goals (`SyncEntity::Goal`)**: Full CRUD (`goals.list`, `goals.upsert`, `goals.delete`, `goals.progress`) plus guest-claim and encrypted backup support.
- **Net Worth Snapshot**: `dashboard.netWorth` aggregates multi-currency cash accounts and investment cost basis into a target currency using cached BTC/FX rates.
- **NIP-65 (`kind 10002`) Relay List Sync**: `relays.pullNip65` and `relays.publishNip65`.
- **Expanded `SyncedPreferences`**: Syncs `appLang`, `hideBalances`, `priceCurrency`, `showFiat`, `defaultUnit`, `theme`, and `autoLockSeconds`.
- **Failed Outbox Visibility**: `SyncStatus` and `SyncStatusSnapshot` expose `failed` count and last outbox error.
- **Require Unlock Default**: Defaulted to `false` (off) across Web, iOS/macOS, and Android.

---

## Phase 2 — Native & Web UI Wiring (Mostly Implemented)

Wired into iOS/macOS (`PocketZapKit`) and Android (`feature/*`):

1. **Goals & Net Worth UI** — ✅ Implemented
   - Added **Savings** segment (`Budgets | Savings | Recurring`) in the Goals tab (`SavingsGoalsSection.swift` & `SavingsGoalsSection.kt`).
   - Added **Net Worth** summary card on Dashboard (`DashboardView.swift` & `DashboardScreen.kt`).
2. **Transaction Search & CSV Export** — ✅ Implemented
   - Ledger search bars active on both iOS and Android.
   - **Export CSV** action wired in Settings (`transactions.exportCsv`).
3. **Cross-Currency Transfer UI** — ✅ Implemented
   - Transfer editor on iOS & Android allows cross-currency accounts and shows **Amount received (`<currency>`)** (`targetAmount`).
4. **NIP-65 Relays & Outbox Failure Visibility** — ✅ Implemented
   - **Sync NIP-65 relays** button wired in Settings → Sync on iOS & Android; failed outbox count surfaced in Sync status.
5. **Currency Pickers & Auto-Lock Timeout** — ✅ Implemented
   - Currency/account pickers wired into Budget & Recurring editors on iOS/macOS and Android.
   - Auto-lock timeout selector (`Immediately` / `1m` / `5m` / `15m`) wired in Settings and enforced on background → foreground transition.

---

## Phase 3 — Platform-Specific Subsystems

### 1. Nostr Wallet Connect (NIP-47 / NWC) Auto-Logging — ✅ Implemented
- **Core Client (`rust-core`)**: `pocketzap-nostr::nwc` + `nwc.info`, `nwc.balance`, `nwc.syncTransactions` FFI methods (deduplicated by `payment_hash` and `preimage`).
- **Native Vault & UI**: NWC URI stored encrypted in iOS/macOS Keychain (`SecretKeyVault`) and Android Keystore (`SecretVault`), with Connect / Balance / Sync / Disconnect UI in Settings (`SettingsNwcCard.swift` & `SettingsNwcCard.kt`).

### 2. Local Scheduled Notifications (iOS `UNUserNotificationCenter` & Android `NotificationManagerCompat`) — ✅ Implemented
- **Budget Alerts**: Triggers deduplicated local notifications when an expense pushes a budget into `Warning`, `Danger`, or `OverBudget` (`LocalNotificationScheduler.swift` & `LocalNotificationScheduler.kt`).
- **Recurring Reminders**: Schedules reminders for upcoming `RecurringRule` due dates.
- **Privacy**: Notification bodies automatically omit exact amounts when `hideBalances` is enabled.
