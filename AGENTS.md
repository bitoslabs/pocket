# PocketZap Monorepo — Agent & Contributor Guide

## Layout
- `apps/web/` — Production zero-build PWA (HTML/CSS/ES modules + VanJS)
- `apps/ios/` — Native iOS app (Swift 6 + SwiftUI + `PocketZapKit` SwiftPM)
- `apps/macos/` — Native macOS desktop app (Swift 6 + SwiftUI sharing `PocketZapKit`)
- `apps/android/` — Native Android app (Kotlin + Jetpack Compose multi-module Gradle)
- `apps/windows/` — Native Windows desktop shell linked to `pocketzap-ffi`
- `apps/linux/` — Native Linux desktop shell linked to `pocketzap-ffi`
- `rust-core/` — Shared Rust workspace (`pocketzap-domain`, `pocketzap-storage`, `pocketzap-nostr`, `pocketzap-sync`, `pocketzap-ffi`)
- `shared-resources/` — Canonical brand icons, fonts, and `i18n/{en,th,lo}.json`
- `docs/` — Architecture (`docs/architecture.md`), Design System (`docs/design-system.md`), Clean Code & SRP (`docs/clean-code.md`), Rust contract (`docs/rust-contract.md`), i18n contract (`docs/i18n-contract.md`)

## Design System & Clean Code Rules (Summary)
Follow `docs/design-system.md`, `docs/clean-code.md`, and `docs/i18n-contract.md` for all UI and code changes:
- **SRP & Modularity:** Keep each file, View/Composable, ViewModel, and helper focused on one responsibility; split large screens into sibling files (`*Header`, `*Card`, `*Editor`, `*Helpers`) rather than growing monoliths.
- **Shared CoreUI First:** Always use shared primitives (`PzPageHeader`, `PzHeaderIconButton`, `PzProfileHeaderButton`, `PzFilterChip` on Android; `PocketZapPageHeader`, `PocketZapHeaderIconButton`, `PocketZapProfileAvatar` on iOS). Never leak default Material 3 purple chips on Android.
- **Navigation & Header Parity:** Bottom bar is `Home | Ledger | + Add | Goals | Journal` with context-aware `+ Add` (no duplicate FABs or header `+` buttons). Top-right Profile icon uses a clean person icon (no `'G'`/`'P'` letter fallback) and opens Profile & Settings in 1 tap (no dropdown).
- **Platform Safety:** Keep `PocketZapKit` macOS-compatible (`#if os(iOS)` for iOS-only modifiers). Render Android full-screen editors in-window (not `Dialog`) with `BackHandler` + `.imePadding()` so `adjustResize` keeps top bars and keyboard toolbars visible.
- **Single Source of Truth:** Never duplicate ledger math or Nostr formatting outside `rust-core/`.
- **i18n & Locale Parity (`lo`, `th`, `en`):** Never hardcode user-facing UI strings; add keys to `shared-resources/i18n/{en,th,lo}.json` with 100% key and `{placeholder}` parity, keep `rust-core/` locale-agnostic (return canonical IDs/codes only), and verify with `make sync-i18n`. See `docs/i18n-contract.md`.

## Verification Commands
```sh
make test-all       # Web tests + deploy check + Rust tests + clippy + i18n/version + store preflight
make sync-version   # Update app versions after editing the root VERSION file
make check-version  # Verify app versions match the root VERSION file
make check-ios      # Compile the iOS app for the simulator (run make build-apple first)
make check-macos    # Verify the macOS SwiftUI package compiles
make check-desktop  # Verify Windows & Linux desktop shells compile
make store-check    # Validate store permissions, privacy manifest, icons, metadata, versioning
cd apps/android && ./gradlew :app:compileDebugKotlin --no-daemon  # Verify Android Kotlin build (JDK 21)
```

## Store Rules
- `VERSION` is the single source of truth and must never decrease. Android
  `versionCode` and iOS `CFBundleVersion` share `100000 + MAJOR*10000 + MINOR*100 + PATCH`.
- Store builds (`make package-android`, `make package-ios`) must hide the
  Lightning AI-credit top-up and the About → Donate tip card: Play Billing and
  StoreKit are required for in-app digital goods and external payment calls to
  action. Keep the `BuildConfig.STORE_BUILD` / `PZ_STORE_BUILD` guards.
- Keep `apps/ios/PocketZapApp/PrivacyInfo.xcprivacy` and the permission strings
  in `apps/ios/project.yml` in sync with any new API usage.
- Update `store/play/data-safety.md` and `store/appstore/app-privacy.md` whenever
  data handling changes, and keep the privacy policy accurate.
- Read `docs/store-release.md` before changing signing, versioning, or store
  configuration.

Desktop voice uses bundled whisper.cpp: install `cmake` before building. Linux
builds also need ALSA development headers (`libasound2-dev`).
