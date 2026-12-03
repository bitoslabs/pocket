# PocketZap Native FFI Contract (ABI v2)

All native apps (`ios`, `macos`, `android`, `windows`, `linux`) call the same
Rust core through one stable C entry point:

```c
PocketZapCore* pocketzap_core_new(const char* config_json);
uint32_t       pocketzap_abi_version(void);          // == 2
char*          pocketzap_invoke(const PocketZapCore*, const char* request_json);
void           pocketzap_string_free(char* ptr);
void           pocketzap_core_free(PocketZapCore*);
```

```jsonc
// request
{ "method": "transactions.upsert", "params": { /* ... */ } }
// response
{ "ok": true,  "data": { /* ... */ } }
{ "ok": false, "error": "validation failed: ..." }
```

Every `params` object may include `"nowMs": <unix millis>`; otherwise the core
uses the current time. All timestamps in records are Unix milliseconds except
`JournalEntry.created_at` (Unix seconds, matching Nostr `created_at`).

## Methods

| Method | Params | Returns |
| :--- | :--- | :--- |
| `core.status` | — | `{owner, authenticated, relays[], pending}` |
| `auth.info` | — | `{owner, authenticated, pubkey?, npub?}` |
| `auth.generate` | — | `{pubkey, npub, nsec}` (show `nsec` once, store in Keychain/Keystore) |
| `auth.import` | `{secret, claimGuest?}` | `{pubkey, npub}` |
| `auth.nip46.connect` | `{input, claimGuest?}` | `{pubkey, npub, session}` (store `session` in Keychain/Keystore) |
| `auth.nip46.restore` | `{session, claimGuest?}` | `{owner, authenticated, pubkey, npub}` |
| `auth.nip46.start` | — | `{id, uri}` (`nostrconnect://` QR payload) |
| `auth.nip46.poll` | `{id}` | `{status:"pending"\|"connected"\|"expired"\|"missing", pubkey?, npub?, session?}` |
| `auth.nip46.cancel` | `{id}` | `null` |
| `auth.logout` | — | `null` |
| `auth.signEvent` | `{kind, createdAt, tags, content}` | signed Nostr event |
| `auth.encrypt` / `auth.decrypt` | `{recipient, plaintext, scheme:"nip04"\|"nip44"}` / `{sender, ciphertext, scheme}` | ciphertext / plaintext |
| `relays.list` | — | `[url]` |
| `relays.add` / `relays.remove` | `{url}` | `[url]` |
| `relays.probe` | — | `[{url, connected, error}]` |
| `dashboard.snapshot` | `{periodStartMs, periodEndMs}` | `{owner, primaryCashBalance, balancesByCurrency, periodTotals, assetPositions, sync}` |
| `accounts.list` | — | `LedgerAccount[]` |
| `accounts.balances` | — | `[{accountId, balance}]` |
| `accounts.setDefault` | `{id}` | `LedgerAccount[]` with exactly one default |
| `accounts.upsert` / `accounts.delete` | `LedgerAccount` / `{id}` | record / `null` |
| `assets.list` | — | `InvestmentAsset[]` |
| `assets.positions` | — | `[{assetId, quantity, costBasis, invested, returned, investedCost, returnedCost}]` |
| `assets.upsert` / `assets.delete` | `InvestmentAsset` / `{id}` | record / `null` |
| `transactions.list` | `{type?, category?, startDate?, endDate?, limit?}` | `Transaction[]` |
| `transactions.upsert` / `transactions.delete` | `Transaction` / `{id}` | record / `null` |
| `transactions.stats` | — | `TransactionStats` |
| `transactions.spendingByCategory` | `{days?}` | `CategorySpending[]` |
| `transactions.categoryTrends` | `{categoryId, days?}` | `CategoryTrend` |
| `journal.list` | `{tag?, search?, startDate?, endDate?, limit?}` | `JournalEntry[]` |
| `journal.upsert` / `journal.delete` | `JournalEntry` / `{id}` | record / `null` |
| `journal.tags` | — | `{tag: count}` |
| `categories.list` | — | `Category[]` (defaults + customs) |
| `categories.upsert` / `categories.delete` | `Category` / `{id}` | record / `null` |
| `budgets.list` | — | `Budget[]` |
| `budgets.upsert` / `budgets.delete` | `Budget` / `{id}` | record / `null` |
| `budgets.progress` | `{id}` | `BudgetProgress` |
| `budgets.allProgress` | — | `BudgetProgress[]` |
| `budgets.alerts` | — | over/warning `BudgetProgress[]` |
| `recurring.list` | — | `RecurringRule[]` |
| `recurring.upsert` / `recurring.delete` | `RecurringRule` / `{id}` | record / `null` |
| `recurring.generateDue` | — | `number generated` |
| `recurring.upcoming` | `{days?}` | `RecurringRule[]` |
| `recurring.stats` | — | `RecurringStats` |
| `sync.status` | — | `SyncStatus` |
| `sync.flush` | — | `{published, failed, pending, lastSyncedAt, error}` |
| `sync.pull` | — | `{fetched, merged, error}` |
| `sync.pullZaps` | — | `{fetched, merged, error}` (kind 9735 receipts) |
| `sync.retryNow` | — | `FlushReport` |
| `backup.export` | — | `{ciphertext, exportedAt, counts}` (NIP-04 self-encrypted) |
| `backup.import` | `{ciphertext}` | `{imported, entities}` |
| `price.refresh` | `{currency}` | `{currency, btcRate, btcUsd, updatedAtMs}` |
| `price.cached` | — | `PriceQuote[]` |
| `price.satsToFiat` | `{sats, rate}` | `number` |
| `price.fiatToSats` | `{fiat, rate}` | `number` |

## Record shapes (camelCase)

```jsonc
// LedgerAccount
{ "id":"acc_...", "owner":"guest", "name":"Lightning", "currency":"SATS",
  "openingBalance":1000, "isDefault":true, "createdAt":0, "updatedAt":0 }

// InvestmentAsset
{ "id":"ast_...", "owner":"guest", "name":"BTC", "subtype":"bitcoin",
  "symbol":"BTC", "createdAt":0, "updatedAt":0 }

// Transaction (types: income|expense|transfer|investment|investment_return|adjustment)
{ "id":"tx_...", "owner":"guest", "type":"expense", "amount":150000,
  "unit":"LAK", "accountId":"acc_lak", "category":"food",
  "description":"Lunch", "createdAt":1700000000000, "updatedAt":1700000000000 }

// JournalEntry (created_at is seconds)
{ "id":"journal_...", "owner":"guest", "title":"Morning", "text":"...",
  "tag":"personal", "tags":["personal"], "mood":"good",
  "created_at":1700000000, "updatedAt":1700000000000 }

// Category (type: income|expense|both)
{ "id":"custom_1", "owner":"guest", "name":"Coffee", "icon":"☕",
  "color":"#FF6B6B", "type":"expense", "isCustom":true,
  "createdAt":0, "updatedAt":0 }

// Budget (period: daily|weekly|monthly|yearly)
{ "id":"budget_...", "owner":"guest", "name":"Food", "categoryId":"food",
  "amount":1000, "period":"monthly", "startDate":0, "endDate":null,
  "alertThreshold":0.7, "rollover":false, "isActive":true,
  "createdAt":0, "updatedAt":0 }

// RecurringRule (frequency: daily|weekly|monthly|yearly)
{ "id":"recurring_...", "owner":"guest", "name":"Rent", "description":"",
  "amount":5000, "type":"expense", "categoryId":"bills", "frequency":"monthly",
  "interval":1, "startDate":0, "endDate":null, "count":null,
  "isActive":true, "lastGenerated":null, "nextDue":0, "generatedCount":0,
  "createdAt":0, "updatedAt":0 }
```

## NIP-46 remote signer

`auth.nip46.connect` accepts a `bunker://` URL or a NIP-05 address
(`name@domain`). It connects an ephemeral client key to the signer and returns a
`session` JSON document. The session contains the disposable client key, signer
pubkey, relays, and the user's public key — **never the user's nsec**. Persist
that document in the platform secure vault and call `auth.nip46.restore` on
launch. Signing and NIP-04/NIP-44 encryption are delegated to the remote signer
through kind `24133` events.

## Security boundary

The `nsec` returned by `auth.generate` and accepted by `auth.import` is **never**
written to SQLite. Native apps must persist it in the platform secure vault
(Apple Keychain, Android Keystore, Windows Credential Manager/DPAPI,
Freedesktop Secret Service) and call `auth.import` on launch. The signer lives
in process memory only. NIP-46 client sessions are likewise stored in the
secure vault and never in SQLite.

## Localization boundary

The FFI layer is **locale-agnostic** and returns canonical identifiers (e.g.,
default category IDs, enum values, and error codes). Client apps translate
user-facing strings for **Lao (`lo`)**, **Thai (`th`)**, and **English (`en`)**
from `shared-resources/i18n/{en,th,lo}.json` as specified in
`docs/i18n-contract.md`.
