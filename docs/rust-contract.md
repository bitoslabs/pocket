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
    ├── pocketzap-nostr/        # NIP-78 codec, kind 9735/BOLT11 parser, BIP-340 signing,
    │                           #   NIP-04/NIP-44 crypto, live WebSocket relay pool, BTC price service
    ├── pocketzap-sync/         # Outbox coalescing, exponential backoff (5s..5m, max 8), LWW merge + guest claim
    ├── pocketzap-ffi/          # PocketZapCore facade + `invoke` JSON dispatcher + thin C-ABI
    ├── pocketzap-cli/          # Agent-native CLI + MCP stdio server (every FFI method as a tool)
    └── xtask/                  # Layer-boundary checker (`make check-layers`)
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

## 4. Runtime (implemented in `pocketzap-nostr`)

| Capability | API |
| :--- | :--- |
| Key generation / import (hex or `nsec`) | `NostrSigner::generate`, `NostrSigner::from_secret` |
| NIP-19 encodings | `NostrSigner::npub`, `NostrSigner::nsec` |
| BIP-340 Schnorr event signing | `NostrSigner::sign_event`, `sign_event_json` |
| NIP-04 / NIP-44 v2 encrypt & decrypt | `NostrSigner::encrypt`, `decrypt`, `encrypt_to_self` |
| Encrypted NIP-78 event from Outbox | `build_signed_sync_event` |
| Decrypt remote NIP-78 envelope | `decrypt_sync_envelope` |
| Live relay publish with `OK` acks | `RelayPool::publish_event` |
| Relay `REQ`/`EOSE` fetch + dedupe | `RelayPool::fetch_events` |
| Relay health probe | `RelayPool::probe` |
| BTC/USD × FX price | `fetch_btc_rate`, `fetch_usd_fx`, `fetch_btc_usd` |

`pocketzap-ffi::PocketZapCore::sync_flush` publishes every due outbox entry as a
signed, self-encrypted `kind 30078` event and only marks it done when at least
one relay returns `OK=true`. `sync_pull` fetches `authors=[owner]` since the
stored cursor, decrypts, and LWW-merges. `sync_pull_zaps` imports inbound
`kind 9735` receipts. See `docs/native-ffi-contract.md` for the full JSON API.

---

## 5. Security Boundary

Private keys (`nsec`) **never** live in plaintext SQLite rows:
- **iOS / macOS:** Apple Keychain (`ThisDeviceOnly`) + Face ID / Touch ID (`AppSecurity`)
- **Android:** Android Keystore + `BiometricPrompt` (`:core:security`)
- **Windows:** Windows Credential Manager / DPAPI
- **Linux:** Freedesktop Secret Service (`libsecret`)
- **Web:** NIP-07 extension or NIP-46 remote signer

---

## 6. Localization Boundary

`rust-core/` is **locale-agnostic**: domain structs, default categories, and errors return canonical IDs and machine-readable codes rather than translated UI strings. All **Lao (`lo`)**, **Thai (`th`)**, and **English (`en`)** copy lives in `shared-resources/i18n/{en,th,lo}.json` and is resolved by each client UI per `docs/i18n-contract.md`.
