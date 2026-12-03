# PocketZap — Clean Code, SRP & Monorepo Boundaries

## 1. Strict Layering Rules

1. **Single Source of Truth (`rust-core/`):**
   - Business rules, multi-currency ledger math, validation, owner scoping, SQLite WAL persistence, Outbox coalescing, LWW merge, and Nostr wire envelopes live in `rust-core/`.
   - Native UI apps (`apps/ios`, `apps/macos`, `apps/android`, `apps/windows`, `apps/linux`) must **never** duplicate ledger math or Nostr d-tag formatting.
2. **Zero `unsafe` in Domain, Storage, Nostr, and Sync:**
   - Workspace lint enforces `unsafe_code = "forbid"`.
   - Only `rust-core/crates/pocketzap-ffi/src/c_api.rs` permits `unsafe` for the thin C-ABI boundary.
3. **Vertical Feature Isolation:**
   - Mobile/desktop feature modules (`FeatureDashboard`, `FeatureTransactions`, `FeatureJournal`, `FeatureBudgets`, `FeatureSettings` / `:feature:*`) depend only on `core` / `DesignSystem` / `CoreUI` / `RustBridge` — never on each other's implementation details.
4. **Pure Zero-Build Web (`apps/web/`):**
   - `apps/web/` remains a zero-build offline-first PWA (VanJS vendored, ES modules, service worker precache verified by `npm test`).
5. **Shared Resources (`shared-resources/`):**
   - Brand icons, fonts, and canonical i18n JSON catalogs (`en.json`, `th.json`, `lo.json`) live once in `shared-resources/` and are verified with `make sync-i18n`.
   - Follow `docs/i18n-contract.md`: `rust-core/` must stay locale-agnostic (return canonical IDs/codes only), never hand-edit generated locale files, and ship `en`, `th`, and `lo` keys with identical `{placeholder}` tokens in every UI change.

---

## 2. Single Responsibility Principle (SRP) & UI Clean Code

1. **One Responsibility per File & Component:**
   - Keep each View / Composable, ViewModel, and helper focused on a single job (e.g., header rendering, list card, calendar grid, full-screen editor, or data formatting).
   - When a feature screen grows beyond ~400–500 lines, split it into cohesive sibling files in the same feature module (e.g., `JournalCalendarView`, `JournalEditorView`, `JournalTimelineCard`, `JournalDateHelpers`) instead of growing a single monolithic file.
2. **Reuse Design-System Primitives First (DRY):**
   - Shared UI patterns — headers (`PzPageHeader` / `PocketZapPageHeader`), circular header actions (`PzHeaderIconButton` / `PocketZapHeaderIconButton`), profile avatars (`PzProfileAvatar` / `PocketZapProfileAvatar`), and accent filter chips (`PzFilterChip`) — live once in `core/ui` (Android) and `CoreUI` (iOS).
   - Never copy-paste header rows, avatar rings, or chip styling into feature screens. See `docs/design-system.md`.
3. **State & Side-Effect Separation:**
   - UI views render immutable state and emit user callbacks/intents; `ViewModel`s (Android) and `AppModel` (iOS/macOS) own repository calls, persistence, and error handling.
   - Keep pure calculations (date grouping, streak math, text preview extraction, transaction labels) in small, stateless helper functions with zero UI dependencies so they remain trivially testable.
4. **Explicit Cross-Tab Intents:**
   - Cross-tab actions (such as center `+ Add` or Dashboard shortcuts) communicate through typed intents (`PocketZapIntent` on iOS, root route callbacks on Android) rather than tight coupling between feature modules.
   - Handle `switch` over intents exhaustively and return early on unrelated intents without clearing another tab's pending intent.
5. **Platform-Correct Behavior:**
   - Keep `PocketZapKit` compilable on both iOS and macOS by guarding iOS-only modifiers (`.fullScreenCover`, `.toolbar(.hidden, for: .tabBar)`) with `#if os(iOS)`.
   - On Android, render full-screen text editors **in-window** (not in `Dialog`) with `BackHandler` and `.imePadding()` so `MainActivity`'s `adjustResize` keeps toolbars reliably above the keyboard.
   - Prefer non-deprecated APIs (`HorizontalDivider`, `Icons.AutoMirrored.*`, `PzFilterChip`) in all new and edited code.
6. **Zero Hardcoded User-Facing Strings (i18n):**
   - Feature views must resolve visible text through the platform's centralized i18n helper (`core/i18n` on Web, `PocketZapLocalization` on iOS/macOS, `LocalPzStrings` on Android, `desktop-ui::i18n` on Windows/Linux) rather than embedding English literals.
   - Pass the active app language (`lo` | `th` | `en`)—not only OS `Locale.current`—into date formatters, AI prompts, and speech dictation. See `docs/i18n-contract.md`.
