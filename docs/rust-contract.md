# PocketZap — Rust Core Contract Specification (`rust-core/`)

> **Goal:** Single Source of Truth for PocketZap's domain models, field types, multi-currency ledger rules, SQLite WAL offline storage, Nostr NIP-78/9735 wire protocol, and Outbox sync engine across **iOS, macOS, Android, Windows, and Linux**, while maintaining 100% wire compatibility with the pure PWA in `apps/web/`.

---

## 1. Workspace Crate Graph

```text
rust-core/
├── Cargo.toml                  # Workspace lint: unsafe_code = "forbid"
└── crates/
    ├── pocketzap-domain/       # Pure domain models, exact money, ledger math, validation, Nostr kinds
    ├── pocketzap-storage/      # StoreRepository trait, SQLite WAL + InMemory repositories
    ├── pocketzap-nostr/        # NIP-78 event builder, kind 9735 Zap receipt & BOLT11 sats parser
    ├── pocketzap-sync/         # Outbox coalescing, exponential backoff (5s..5m, max 8), LWW merge + guest claim
    └── pocketzap-ffi/          # PocketZapCore facade + thin C-ABI (include/pocketzap_ffi.h)
```

---

## 2. Canonical Data Models & Field Types (`pocketzap-domain`)

| Entity (`SyncEntity`) | Rust Struct | Key Fields & Types | Nostr `d` Tag (`kind 30078`) |
| :--- | :--- | :--- | :--- |
| `transaction` | `Transaction` | `id: String`, `owner: String`, `tx_type: TxType` (`income`, `expense`, `transfer`, `investment`, `investment_return`, `adjustment`), `amount: f64`, `unit: CurrencyCode`, `fiat_amount: Option<f64>`, `fiat_currency: Option<CurrencyCode>`, `sats_amount: Option<i64>`, `direction: Option<AdjustmentDirection>`, `account_id/from_account_id/to_account_id`, `asset_id`, `asset_quantity`, `bolt11`, `preimage`, `created_at: i64`, `updated_at: i64` | `zapjournal:transaction:<id>` |
| `account` | `LedgerAccount` | `id`, `owner`, `name`, `currency: CurrencyCode`, `opening_balance: f64`, `is_default: bool`, `created_at`, `updated_at` | `zapjournal:account:<id>` |
| `asset` | `InvestmentAsset` | `id`, `owner`, `name`, `subtype: AssetSubtype` (`stock`, `bitcoin`, `crypto`, `fund`, `gold`, `business`, `property`), `symbol`, `created_at`, `updated_at` | `zapjournal:asset:<id>` |
| `journal` | `JournalEntry` | `id`, `owner`, `title`, `text`, `tag`, `tags: Vec<String>`, `mood: Option<JournalMood>`, `linked_transaction: Option<String>`, `event_id: Option<String>`, `created_at`, `updated_at` | `zapjournal:journal:<id>` |
| `category` | `Category` | `id`, `owner`, `name`, `icon`, `color`, `category_type: CategoryType` (`income`, `expense`, `both`), `is_custom: bool`, `created_at`, `updated_at` | `zapjournal:category:<id>` |
| `budget` | `Budget` | `id`, `owner`, `name`, `category_id`, `amount: f64`, `period: BudgetPeriod` (`daily`, `weekly`, `monthly`, `yearly`), `start_date`, `end_date`, `alert_threshold: f64`, `rollover: bool`, `is_active: bool`, `created_at`, `updated_at` | `zapjournal:budget:<id>` |
| `recurring` | `RecurringRule` | `id`, `owner`, `name`, `description`, `amount: f64`, `tx_type: TxType`, `category_id`, `frequency: RecurringFrequency`, `interval: u32`, `start_date`, `end_date`, `count`, `day_of_week`, `day_of_month`, `month_of_year`, `is_active`, `last_generated`, `next_due`, `generated_count`, `created_at`, `updated_at` | `zapjournal:recurring:<id>` |
| `outbox` | `OutboxEntry` | `id`, `entity: SyncEntity`, `entity_id`, `op: OutboxOp` (`upsert`/`delete`), `owner`, `payload: Option<Value>`, `updated_at`, `state: OutboxState` (`pending`/`done`/`failed`), `attempts: u32`, `next_attempt_at`, `last_error`, `event_id`, `created_at` | Local only |

---

## 3. Nostr Wire Compatibility

- **App tag:** `["app", "nostr-zap-journal"]`
- **Replaceable event kind:** `30078` (NIP-78)
- **Envelope schema (`SyncEnvelope` v1):**
  ```json
  {
    "v": 1,
    "entity": "transaction",
    "id": "tx_123",
    "deleted": false,
    "updatedAt": 1700000000000,
    "data": { ... }
  }
  ```
- **Inbound Zap receipts:** `kind 9735`, parsed via `pocketzap_nostr::parse_zap_receipt` & `parse_bolt11_sats`.

---

## 4. Security Boundary

Private keys (`nsec`) **never** live in plaintext SQLite rows:
- **iOS / macOS:** Apple Keychain (`ThisDeviceOnly`) + Face ID / Touch ID (`AppSecurity`)
- **Android:** Android Keystore + `BiometricPrompt` (`:core:security`)
- **Windows:** Windows Credential Manager / DPAPI
- **Linux:** Freedesktop Secret Service (`libsecret`)
- **Web:** NIP-07 extension or NIP-46 remote signer
