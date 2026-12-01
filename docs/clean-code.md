# PocketZap — Clean Code & Monorepo Boundaries

## 1. Strict Layering Rules

1. **Single Source of Truth (`rust-core/`):**
   - Business rules, multi-currency ledger math, validation, owner scoping, SQLite WAL persistence, Outbox coalescing, LWW merge, and Nostr wire envelopes live in `rust-core/`.
   - Native UI apps (`apps/ios`, `apps/macos`, `apps/android`, `apps/windows`, `apps/linux`) must **never** duplicate ledger math or Nostr d-tag formatting.
2. **Zero `unsafe` in Domain, Storage, Nostr, and Sync:**
   - Workspace lint enforces `unsafe_code = "forbid"`.
   - Only `rust-core/crates/pocketzap-ffi/src/c_api.rs` permits `unsafe` for the thin C-ABI boundary.
3. **Vertical Feature Isolation:**
   - Mobile/desktop feature modules (`FeatureDashboard`, `FeatureTransactions`, `FeatureJournal`, `FeatureBudgets`, `FeatureSettings` / `:feature:*`) depend only on `core` / `DesignSystem` / `RustBridge` — never on each other's implementation details.
4. **Pure Zero-Build Web (`apps/web/`):**
   - `apps/web/` remains a zero-build offline-first PWA (VanJS vendored, ES modules, service worker precache verified by `npm test`).
5. **Shared Resources (`shared-resources/`):**
   - Brand icons, fonts, and canonical i18n JSON catalogs (`en.json`, `th.json`, `lo.json`) live once in `shared-resources/` and are verified with `make sync-i18n`.
