# PocketZap

> Private journal and Lightning-sats tracker on Nostr. Local-first, offline-capable, and available as a zero-build PWA plus native apps that share one Rust core.

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Web: PWA](https://img.shields.io/badge/web-PWA-orange.svg)](apps/web/)
[![Core: Rust](https://img.shields.io/badge/core-Rust-dea584.svg)](rust-core/)
[![Platforms](https://img.shields.io/badge/platforms-iOS%20%7C%20macOS%20%7C%20Android%20%7C%20Windows%20%7C%20Linux-lightgrey.svg)](#platforms)

**Live:** <https://pocket.bitos.space>

## Overview

PocketZap records zaps (Lightning payments) and private journal entries. Every action hits a local database first and renders immediately; Nostr is a sync and backup target, not a requirement. The same ledger rules, storage, crypto, sync, and Nostr wire formats are implemented once in `rust-core/` and reused by every native app through a single C ABI (`pocketzap_invoke`).

- **Local-first:** IndexedDB on web, SQLite (WAL) on native. Works offline and without login.
- **Encrypted journal:** NIP-04/NIP-44 encrypted notes, self-DM and replaceable-record patterns.
- **Nostr sync:** Relay pool, outbox coalescing, last-write-wins merge with tombstones.
- **Multi-platform:** One engine behind SwiftUI (iOS/macOS), Jetpack Compose (Android), and egui (Windows/Linux).

## Features

### Money

- CRUD transactions with categories, budgets, and recurring entries
- Track zap receipts (kind `9735`) and payments; parse amounts from Lightning invoices
- Family/group money management and inventory income/expense tracking
- Dashboards and reports with charts; sats to fiat conversion

### Private journal

- Encrypted entries (NIP-04/NIP-44) stored as self-DMs or replaceable records
- Tags, full-text search over decrypted notes, entry-to-transaction links
- Encrypted backup export

### Nostr

- NIP-07 browser-extension login (Alby, nos2x), nsec import, NIP-46, or a generated account
- Relay connections with offline outbox and LWW sync
- Sender/recipient `npub` display and profile lookup

### Experience

- Dark/light themes with Bitcoin-orange accents, glassmorphism cards, responsive mobile-first layout
- Internationalization: English, Thai, and Lao

## Architecture

```mermaid
flowchart TB
  subgraph Clients
    W[Web PWA<br/>HTML / CSS / ES modules]
    S[SwiftUI<br/>iOS + macOS]
    A[Jetpack Compose<br/>Android]
    D[egui<br/>Windows + Linux]
  end

  C[pocketzap_invoke<br/>C ABI v2, JSON contract]

  subgraph Core[Rust core]
    FFI[pocketzap-ffi]
    SYNC[pocketzap-sync]
    NOSTR[pocketzap-nostr]
    STORE[pocketzap-storage]
    DOM[pocketzap-domain]
  end

  R[(Nostr relays)]

  W --> R
  S --> C
  A --> C
  D --> C
  C --> FFI --> SYNC --> NOSTR --> R
  SYNC --> STORE --> DOM
```

The web app is a standalone reference implementation. Native apps are thin presentation layers: no native app reimplements ledger math, validation, owner scoping, outbox coalescing, LWW merge, or Nostr wire formats.

See [`docs/architecture.md`](docs/architecture.md) for the full design.

## Repository layout

| Path | Description |
| :--- | :--- |
| `apps/web/` | Production zero-build PWA; reference implementation with full feature coverage |
| `apps/ios/` + `apps/macos/` | Swift 6 / SwiftUI apps sharing `PocketZapKit` over the Rust core |
| `apps/android/` | Kotlin + Jetpack Compose multi-module app over the Rust core (JNA) |
| `apps/windows/` + `apps/linux/` | Thin Rust desktop shells |
| `apps/desktop-ui/` | Shared egui/eframe desktop UI used by the Windows and Linux shells |
| `rust-core/` | Rust workspace: domain/ledger, SQLite storage, Nostr, sync, FFI, CLI |
| `shared-resources/` | Canonical icons, fonts, design tokens, and `i18n/{en,th,lo}.json` |
| `scripts/` | Build, cross-compile, token/i18n sync, and integrity checks |
| `deploy/` | Static-site packaging, nginx config, and deploy checks |
| `docs/` | Architecture, Rust contract, native FFI contract, clean-code, and integration guides |

## Tech stack

| Area | Stack |
| :--- | :--- |
| Web | HTML5, CSS3, modern ES modules, VanJS (vendored), Web Crypto, IndexedDB, Service Worker |
| Rust core | Rust 2021, `rusqlite` (SQLite WAL), `nostr`, `tungstenite` + `rustls`, `serde` |
| iOS / macOS | Swift 6, SwiftUI, SwiftPM, XcodeGen |
| Android | Kotlin, Jetpack Compose, Gradle multi-module, JNA |
| Desktop | Rust, `eframe`/egui |
| Shared | `en` / `th` / `lo` i18n, CSS design tokens, generated PWA icons |

The web app has **no build step** and no runtime dependency except VanJS, which is vendored in `apps/web/js/vendor/`.

## Prerequisites

| Target | Requirements |
| :--- | :--- |
| Web | Node.js 20+ (`npm test` uses the built-in test runner); a modern browser |
| Rust core | Rust stable with Cargo |
| iOS / macOS | Xcode 16+, Swift 6, `xcodegen`, Apple Rust targets (see below) |
| Android | Android SDK, JDK 21, `cargo-ndk` |
| Windows / Linux | Rust stable + host graphics stack for egui |

## Getting started

### Web (PWA)

```sh
npm run dev:web        # serves apps/web via npx serve
# open http://localhost:3000
```

Run the web checks:

```sh
npm run check          # precache + import integrity
npm test               # check, then node --test apps/web/tests
npm run build:check    # build integrity
npm run deploy:check   # deploy package check
```

### Rust core

```sh
make check-rust        # cargo check --workspace
make test-rust         # cargo test --workspace
make clippy-rust       # clippy --all-targets -- -D warnings
make check-layers      # crate/layer boundary rules
```

### iOS and macOS

```sh
rustup target add aarch64-apple-darwin aarch64-apple-ios aarch64-apple-ios-sim x86_64-apple-ios
make build-apple       # builds apps/ios/Artifacts/PocketZapCoreFFI.xcframework
make check-macos       # swift build for the macOS package

brew install xcodegen
cd apps/ios && xcodegen generate   # generates PocketZapApp.xcodeproj
```

The iOS app links a static core slice; the Swift bridge resolves the ABI via `dlsym(RTLD_DEFAULT)` (symbols kept with `-u` + `-export_dynamic`). The macOS app auto-loads the development dylib from `rust-core/target/release/`.

### Android

```sh
cargo install cargo-ndk
make build-android       # cross-compiles libpocketzap_ffi.so per ABI
make devices             # list connected devices
make install-android     # build, install, and launch the debug app
```

### Windows and Linux

```sh
make check-desktop                                 # cargo check both shells
cargo run --manifest-path apps/windows/Cargo.toml
cargo run --manifest-path apps/linux/Cargo.toml
```

## Common commands

| Command | What it does |
| :--- | :--- |
| `make test-all` | Web tests, build/deploy checks, Rust tests, clippy, layer/i18n/version checks, store preflight |
| `make test-web` | Precache check + Node test suite |
| `make check-web` | Web build and deploy integrity checks |
| `make test-rust` / `make clippy-rust` | Rust tests / strict lints |
| `make check-ios` | Compile the iOS app for the simulator |
| `make check-macos` | Compile the macOS SwiftUI package |
| `make check-desktop` | Compile-check Windows and Linux shells |
| `make sync-i18n` | Validate `en`/`th`/`lo` key parity |
| `make sync-tokens` | Regenerate shared design tokens |
| `make build-apple` | Build the Apple `xcframework` |
| `make build-android` | Cross-compile the Android native core |
| `make build-desktop` | Build the host desktop native library |
| `make store-check` | Validate store metadata, permissions, icons, and versioning |
| `make package-android` | Build the signed Play AAB + APK into `dist/android/` |
| `make package-ios` | Archive + export the App Store IPA into `dist/ios/` |

Run `make help` for the full list.

## Store releases

- **Google Play:** `make package-android` → upload the AAB from `dist/android/`.
- **Apple App Store:** `IOS_TEAM_ID=… make package-ios` → upload the IPA from
  `dist/ios/` with Transporter, or run `make package-ios-upload`.
- **Full runbook:** [`docs/store-release.md`](docs/store-release.md) covers
  one-time store setup, signing, versioning, Data safety / App Privacy answers,
  and troubleshooting.
- Store builds hide the Lightning AI-credit top-up and Donate tip card; Play
  Billing and StoreKit are required before selling credits inside the mobile
  apps.

## Data and privacy

- Data is local-first: IndexedDB on web, SQLite on native. Nostr relays are only a sync/backup target.
- Signing and encryption use a locally stored key, or the NIP-07 extension on web.
- Journal entries are encrypted before they leave the device.
- Guest-mode data is stored unencrypted until an account is connected; the app surfaces this with a dismissible notice.
- The optional AI assistant sends only the minimum tool aggregates and attachments to `api.bitdigo.com`, with zero retention by default. See the [privacy policy](https://pocket.bitos.space/privacy.html).
- Sync merge is last-write-wins; see [known limitations](docs/architecture.md#known-limitations).

## Documentation

All docs are indexed in [`docs/README.md`](docs/README.md).

| Document | Contents |
| :--- | :--- |
| [`docs/architecture.md`](docs/architecture.md) | Web/native architecture, local-first data model, sync, testing |
| [`docs/rust-contract.md`](docs/rust-contract.md) | Rust workspace crate graph and engine internals |
| [`docs/native-ffi-contract.md`](docs/native-ffi-contract.md) | Every C ABI method and record shape (ABI v2) |
| [`docs/clean-code.md`](docs/clean-code.md) | Code quality conventions for the monorepo |
| [`docs/ops-release.md`](docs/ops-release.md) | CI, GitHub releases, and desktop packaging |
| [`docs/store-release.md`](docs/store-release.md) | Play Store and App Store submission runbook |
| [`docs/integrations/bdgo-ai-service.md`](docs/integrations/bdgo-ai-service.md) | AI assistant implementation guide: Bitdigo Platform gateway at `api.bitdigo.com`, NIP-98/JWT auth, SSE chat, local tools, top-ups |
| [`store/README.md`](store/README.md) | Store listing copy, data safety, and graphics checklist |
| [`deploy/site.md`](deploy/site.md) | Production deployment and caching notes |

## License

Released under the [MIT License](LICENSE).
