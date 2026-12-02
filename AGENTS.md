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
- `docs/` — Architecture, Rust contract (`docs/rust-contract.md`), Clean Code (`docs/clean-code.md`)

## Verification Commands
```sh
make test-all       # Web tests + deploy check + Rust tests + Rust clippy + i18n check
make check-macos    # Verify macOS SwiftUI package compiles
make check-desktop  # Verify Windows & Linux desktop shells compile
```

Desktop voice uses bundled whisper.cpp: install `cmake` before building. Linux
builds also need ALSA development headers (`libasound2-dev`).
