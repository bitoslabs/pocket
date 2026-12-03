# PocketZap — Native Design System Guide (iOS & Android)

This guide defines the canonical UX/UI rules for PocketZap's native apps (`apps/ios`, `apps/macos`, `apps/android`) so every screen feels cohesive, calm, and consistent across platforms.

---

## 1. Navigation & Information Architecture

### Bottom Navigation Bar (5 Symmetric Slots)
| Slot | Label | Route / Tab | Purpose |
| --- | --- | --- | --- |
| 1 | **Home** | `dashboard` | Balance hero, quick actions, alerts & financial overview |
| 2 | **Ledger** | `ledger` | Monthly cashflow, transaction history & filters |
| 3 | **+ Add** | Context-aware | Creates **Journal entry** on Journal, **Budget/Rule** on Goals, **Quick-Add Transaction** elsewhere |
| 4 | **Goals** | `budgets` | Category spending limits & recurring rules |
| 5 | **Journal** | `journal` | Private encrypted timeline, stories & calendar heatmap |

**Rules:**
- **Single Primary Create Action:** Do **not** add floating action buttons (FABs) or duplicate `+` / `"New …"` buttons in page headers when the bottom bar's center `+ Add` already creates items for that tab.
- **Tab ↔ Title Parity:** The page header title must match the bottom tab label (`Home` greeting, `Ledger`, `Goals`, `Journal`).

### Top-Right Profile & Settings
- **Icon:** Circular profile avatar showing the user's photo when set, or a clean person icon (`person.fill` on iOS / `Icons.Filled.Person` on Android) — never a raw `'G'`/`'P'` letter fallback.
- **Status Dot:** Bottom-right status indicator (`income` green when authenticated, `accent` when local/guest).
- **1-Tap Navigation (No Dropdown):** Tapping the profile icon opens **Profile & Settings** directly.
  - **Android:** Pushed screen with a top-left Back arrow and hidden bottom bar.
  - **iOS:** Modal `.sheet` with a top-right **Done** button (macOS retains its tab in `TabView`).

---

## 2. Unified Page Header (`PzPageHeader` / `PocketZapPageHeader`)

Every top-level tab uses the same elevated pill header pattern:
- **Container:** `20dp` / `20pt` corner radius, `surface` background, `1dp` `borderSoft` stroke.
- **Leading:** `36dp` (Android) / `34pt` (iOS) rounded icon tile (`11dp` / `10pt` radius) with `accent @ 14%` fill (or `accentGradient` on Home).
- **Center:** Bold `titleMedium` / `.headline` title + single-line non-wrapping subtitle (`maxLines = 1, softWrap = false`, truncated with ellipsis — never allow status badges to wrap onto two lines).
- **Trailing Actions:** Uniform `36dp` / `34pt` circular buttons (`6dp` gap) with **AI Assistant** and **Profile** anchored in the same trailing positions on every screen.
- **Collapsible Search:** Keep search fields hidden behind a circular search toggle in the header pill until tapped (used on Ledger and Journal).

---

## 3. Token & Radius Scale

| Element | Radius | Surface / Accent Rule |
| --- | --- | --- |
| Top Pill Header | `20dp` / `20pt` | `surface` + `1dp` `borderSoft` |
| Content / Timeline Cards | `18dp` / `18pt` | `surface` + `1dp` `borderSoft` |
| Story Cards / Mood Tiles | `14dp`–`18dp` | `surface2` or soft `accent` gradient |
| Header Icon Tile | `11dp` / `10pt` | `accent @ 14%` (or `accentGradient` on Home) |
| Pills, Chips, Action Buttons | `Capsule` / `Circle` | `surface2` default; `accent` fill + white text when active |

**Brand Color Discipline:**
- Never let default Material 3 purple leak onto Android chips or controls. Always use **`PzFilterChip`** (`PzColors.accent`) instead of raw `FilterChip`.

---

## 4. Journal & Distraction-Free Editor Standards

- **Feed Layout:** Pill Header (Calendar toggle + Search toggle + AI + Profile) → `STORIES` horizontal row (`Today`, `Throwback`, `Streak`) → Date-grouped `ENTRIES` timeline (`d MMMM yyyy · EEE`).
- **Calendar Mode:** Toggling the header Calendar icon replaces `STORIES` with a monthly heatmap grid (accent dots on days with entries, tap to filter or `"Write for day"`).
- **Full-Screen Editor:**
  - **Android:** Must render **in-window** (hiding the main bottom bar via `onEditorOpenChanged` + `BackHandler`), **never** inside a Compose `Dialog`, so `MainActivity`'s `windowSoftInputMode="adjustResize"` and `.imePadding()` keep the top bar pinned below the status bar and the bottom accessory toolbar always visible above the keyboard.
  - **iOS:** Presented via `.fullScreenCover` on iOS (`.sheet` on macOS) with `.safeAreaInset(edge: .bottom)` for the keyboard accessory bar.
  - **Structure:** Top bar (`✓` Save | Centered uppercase Date Picker pill | `✕` Close) → Metadata pills (Mood, `⚡` Linked Transaction, `#tags`) → Editorial `Title` + scrollable body canvas (`26sp` line height / `.lineSpacing(6)`) with inline `Start writing or choose a [Template]` → Keyboard accessory toolbar (`Templates · Mood · Tags · ⚡ Link Tx · Bullet · Timestamp · Word Count`).
  - **Custom Tag Input:** Compact `44dp` pill container with `#` accent prefix, `ImeAction.Done` / `.onSubmit`, and embedded `Add` pill button.

---

## 5. Cross-Platform Component Mapping

| Concept | Android (`apps/android/core/ui`) | iOS / macOS (`PocketZapKit/Sources/CoreUI`) |
| --- | --- | --- |
| Unified Pill Header | `PzPageHeader` | `PocketZapPageHeader` |
| Header Circle Action | `PzHeaderIconButton` | `PocketZapHeaderIconButton` |
| Profile Avatar | `PzProfileAvatar`, `PzProfileHeaderButton` | `PocketZapProfileAvatar` |
| Brand Filter Chip | `PzFilterChip` | Styled `Capsule` button with `PocketZapColors.accent` |
| Confirmation Dialog | `PzConfirmDialog` (`22dp`, `surface`) | Native `.confirmationDialog` |
| Cross-Tab Intents | `PocketZapRoot` state flags | `PocketZapIntent` (`.quickAdd`, `.newExpense`, `.newIncome`, `.newJournal`, `.newBudget`) |
