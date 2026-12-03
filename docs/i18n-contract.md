# PocketZap — Internationalization (i18n) Contract & Implementation Plan

> **Goal:** Single Source of Truth for **Lao (`lo`)**, **Thai (`th`)**, and **English (`en`)** localization across **Web PWA, iOS, macOS, Android, Windows, and Linux**, keeping `rust-core/` locale-agnostic and guaranteeing 100% key and placeholder parity.

---

## 1. Supported Locales

| Code | BCP-47 Locale | Native Label | English Name | Priority / Role |
| :--- | :--- | :--- | :--- | :--- |
| `lo` | `lo-LA` | `ລາວ` | Lao | Primary regional locale (display order #1) |
| `th` | `th-TH` | `ไทย` | Thai | Primary regional locale (display order #2) |
| `en` | `en-US` | `English` | English | Canonical base catalog & fallback (#3) |

- **Language Picker Order:** Always display `ລາວ`, `ไทย`, `English` in that order (matching `apps/web/js/core/i18n.js`).
- **Default Language on First Launch:** Match device/browser locale (`lo` → `lo`, `th` → `th`, otherwise `en`) unless the user has explicitly saved a preference.
- **Persistence Key:** Store the active language code (`"lo" | "th" | "en"`) under `app_lang`:
  - **Web:** `localStorage["app_lang"]`
  - **iOS / macOS:** `UserDefaults.standard` (`"app_lang"`)
  - **Android:** `DataStore` / `SharedPreferences` (`"app_lang"`)
  - **Windows / Linux (`desktop-ui`):** Desktop config JSON (`"app_lang"`)

---

## 2. Single Source of Truth & Catalog Schema

- **Canonical Source:** `shared-resources/i18n/{en,th,lo}.json`
- **Edit Rule:** **Only** edit `shared-resources/i18n/{en,th,lo}.json`. Never hand-edit generated platform files.
- **Key Structure:**
  - Nested JSON objects addressed by dot-path keys (e.g., `nav.journal`, `header.pending`, `categories.food`).
  - Use `lowerCamelCase` for both namespace and leaf keys.
  - Leaf values must be non-empty strings (no arrays or nulls).
  - Recommended top-level namespaces:
    `common`, `nav`, `loader`, `header`, `dashboard`, `money` / `ledger`, `budgets`, `recurring`, `journal`, `settings`, `auth`, `sync`, `ai`, `categories`, `errors`.
- **Interpolation Syntax:**
  - Named placeholders use `{token}` syntax (e.g., `"pending": "{n} pending"`, `"greeting": "Hello, {name}"`).
  - Every `{token}` present in `en.json` **must** appear with the exact same name in `th.json` and `lo.json`.
- **Fallback Chain (Mandatory on All Platforms):**
  1. Look up `key` in active locale (`lo`, `th`, or `en`).
  2. If missing, fall back to `en`.
  3. If still missing, return the raw `key` string (never crash or render an empty string).

---

## 3. Architecture & Layer Boundaries

### 3.1 `rust-core/` & FFI Boundary
- `rust-core/` is **strictly locale-agnostic**. Never hardcode or return translated UI prose from Rust domain, storage, sync, or FFI layers.
- Rust returns **canonical IDs and machine-readable codes** (e.g., category IDs like `food`, `transport`, `salary`; enum variants like `income`, `expense`, `monthly`; structured error codes).
- Each client UI resolves display labels via its i18n runtime (e.g., `categories.<id>`, `errors.<code>`), falling back to the record's custom `name` when user-created.

### 3.2 Date, Time & Number Formatting
- Format dates, month names, and weekdays using the active BCP-47 locale (`lo-LA`, `th-TH`, `en-US`).
- **Calendar Standard:** Use the **Gregorian calendar** across all 3 locales so transaction dates and journal timelines stay consistent across platforms (e.g., `th-TH-u-ca-gregory` on platforms where `th-TH` defaults to Buddhist Era, unless a future user setting opts into BE).
- **Currency & Sats:** Numeric grouping follows standard decimal separators; unit symbols (`sats`, `LAK`, `THB`, `USD`, `BTC`) come from currency metadata, not hardcoded English suffixes.

### 3.3 AI Assistant & Voice Dictation Propagation
- Pass the **selected app language** (`lo` | `th` | `en`) — not only OS `Locale.current` — to:
  - AI prompt requests (`lang` field in `AIClient.swift`, `AiClient.kt`, `apps/desktop-ui/src/ai.rs`, `apps/web/js/services/ai-service.js`).
  - Speech recognition / dictation (`lo-LA`, `th-TH`, `en-US` in `SpeechDictation.swift`, Android SpeechRecognizer, and desktop Whisper hints).

---

## 4. Platform Integration Contract

| Platform | Runtime Location | Consumption Mechanism | Reactive Switching |
| :--- | :--- | :--- | :--- |
| **Web PWA** (`apps/web/`) | `js/core/i18n.js` | Generated ES modules `js/locales/{en,th,lo}.js` | Instant via `Events.LANGUAGE_CHANGED` |
| **iOS / macOS** (`PocketZapKit`) | `Sources/DesignSystem/` or `CoreUI/` (`PocketZapLocalization`) | Bundled `en/th/lo.json` resource or generated Swift catalog + `t(_:_:)` | Instant via `@Observable` + SwiftUI `.environment` |
| **Android** (`apps/android/`) | `core/ui` (`PzLocalization` / `LocalPzStrings`) | Generated Kotlin catalog or `res/values{,-th,-lo}/strings.xml` + `pzString(key, ...)` | Instant via `CompositionLocal` state (no Activity restart required) |
| **Windows / Linux** (`apps/desktop-ui/`) | `src/i18n.rs` | `include_str!` / generated Rust lookup from `shared-resources/i18n/{en,th,lo}.json` | Instant on next `egui` frame |

### Lao & Thai Script / Typography Rules
- **Font Support:**
  - **Web:** Uses `chanthavong` / system Thai-Lao font stack.
  - **iOS / macOS / Android:** System fonts include Lao & Thai; verify `chanthavong.ttf` if pixel/custom font mode is active.
  - **Windows / Linux (`egui`):** Must register Lao (`shared-resources/fonts/chanthavong.ttf` or Noto Sans Lao) and Thai font fallbacks at startup so glyphs never render as tofu (`□`).
- **Layout Resilience:**
  - Lao and Thai strings can be 20–40% wider than English and lack spaces between words.
  - Bottom tab labels (`nav.*`) must stay concise (1 short word) so 5 tabs fit cleanly on `360dp` / `375pt` screens without wrapping.
  - Headers, pills, and chips must use `maxLines = 1` + ellipsis or flexible wrapping; never clip Lao/Thai above-line tone marks (`່ ້ ໊ ໋ ັ ິ ີ ຶ ື`).

---

## 5. Strict Verification & Sync Pipeline (`scripts/sync-i18n.mjs`)

`make sync-i18n` (included in `make test-all`) is the CI enforcement gate.

### Required `--check` Validations (must exit non-zero on failure)
1. **Key Parity:** `en.json`, `th.json`, and `lo.json` have the exact same flattened key set (0 missing, 0 extra).
2. **Non-Empty Values:** No leaf value is `""` or whitespace-only.
3. **Placeholder Parity:** Every `{token}` set in `th.json` and `lo.json` matches `en.json` for the same key.
4. **Generated File Sync:** Generated platform files (starting with `apps/web/js/locales/{en,th,lo}.js`, then native targets) match `shared-resources/i18n/*.json` with zero drift.

### Sync Command
```sh
node scripts/sync-i18n.mjs          # Regenerate platform locale files from shared-resources/i18n/*.json
node scripts/sync-i18n.mjs --check  # Strict parity & drift check (exits 1 on any error)
make sync-i18n                      # Alias for --check (runs inside make test-all)
```

---

## 6. Developer Rules (Every PR / UI Change)

1. **No Hardcoded User-Facing Strings:** All new UI text must use a translation key in `shared-resources/i18n/{en,th,lo}.json`.
2. **All 3 Locales Together:** Never add an `en.json` key without its `th.json` and `lo.json` translations in the same change.
3. **Run Sync & Checks:** Run `node scripts/sync-i18n.mjs` after editing JSON catalogs and verify with `make test-all`.
4. **No Duplicate Translations:** Reuse existing `common.*`, `nav.*`, `categories.*` keys before creating new ones.

---

## 7. Phased Implementation Checklist

Use this checklist to track rollout across the monorepo:

### Phase 1 — Docs, Rules & Contracts
- [x] Create `docs/i18n-contract.md` (this file)
- [x] Update `AGENTS.md` with i18n parity rule and doc reference
- [x] Update `docs/clean-code.md` with zero-hardcoded-strings & SRP i18n rules
- [x] Update `docs/design-system.md` with Lao/Thai typography & layout resilience rules
- [x] Update `docs/rust-contract.md` and `docs/native-ffi-contract.md` with locale-agnostic boundary note

### Phase 2 — Generator & Strict CI Gate
- [ ] Upgrade `scripts/sync-i18n.mjs`:
  - [ ] Exit `1` in `--check` mode on missing/extra keys, empty values, or `{token}` placeholder mismatches
  - [ ] Generate `apps/web/js/locales/{en,th,lo}.js` from `shared-resources/i18n/{en,th,lo}.json` (reconcile any existing diff first)
  - [ ] Add `--check` drift verification for generated files
  - [ ] Add codegen/bundle copy targets for iOS/macOS, Android, and Desktop as each runtime lands
- [ ] Add `make sync-i18n-write` (or document `node scripts/sync-i18n.mjs`) in `Makefile`

### Phase 3 — Native i18n Runtimes & Language Pickers
- [ ] **iOS / macOS (`PocketZapKit`):**
  - [ ] Bundle `en.json`, `th.json`, `lo.json` in `Package.swift` resources (or generated Swift catalog)
  - [ ] Add `PocketZapLocalization` (`@Observable`, `AppLanguage`, `t(_:_:)`, `locale`, `UserDefaults["app_lang"]`)
  - [ ] Add Language Picker (`ລາວ / ไทย / English`) in `FeatureSettings`
  - [ ] Wire `AIAssistantModel.swift` and `SpeechDictation.swift` to active `AppLanguage`
- [ ] **Android (`apps/android/`):**
  - [ ] Add `PzLocalization` + `LocalPzStrings` + `pzString(key, ...)` in `:core:ui`
  - [ ] Persist `app_lang` in settings store
  - [ ] Add Language Picker (`ລາວ / ไทย / English`) in `:feature:settings`
  - [ ] Wire `AiClient.kt` and voice input to active `AppLanguage`
- [ ] **Windows / Linux (`apps/desktop-ui/`):**
  - [ ] Add `apps/desktop-ui/src/i18n.rs` loading `shared-resources/i18n/{en,th,lo}.json`
  - [ ] Register Lao (`chanthavong.ttf`) & Thai font fallbacks in `egui`
  - [ ] Persist `app_lang` in desktop config and add Language Picker in Settings
  - [ ] Wire `apps/desktop-ui/src/ai.rs` and `dictation.rs` to active `AppLanguage`

### Phase 4 — Screen-by-Screen String Migration & QA
- [ ] Add any native-only UI keys (bottom tabs `Goals`/`Ledger`, Journal templates, Settings labels) to `shared-resources/i18n/{en,th,lo}.json`
- [ ] Migrate **iOS / macOS** screens: Shell/Nav → Settings → Dashboard → Ledger → Goals → Journal → AI Assistant
- [ ] Migrate **Android** screens: Shell/Nav → Settings → Dashboard → Ledger → Goals → Journal → AI Assistant
- [ ] Migrate **Desktop (`desktop-ui`)** views: Nav → Settings → Dashboard → Ledger → Goals → Journal → AI Assistant
- [ ] Visual QA in **Lao (`lo`)** and **Thai (`th`)** across iOS, macOS, Android, Windows, Linux, and Web (check truncation, pill headers, tone-mark clipping, and Gregorian date formatting)
- [ ] Pass all verification commands: `make test-all`, `make check-macos`, `make check-desktop`, and Android `:app:compileDebugKotlin`
