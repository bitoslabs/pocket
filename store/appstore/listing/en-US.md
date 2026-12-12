# App Store listing — English (en-US)

Paste these values into App Store Connect → My Apps → PocketZap → App Information
and the version's **App Store** tab.

| Field | Limit | Value |
| :--- | :--- | :--- |
| Name | 30 | PocketZap: Sats Ledger |
| Subtitle | 30 | Private sats ledger & journal |
| Primary category | — | Finance |
| Secondary category | — | Productivity |
| Age rating | — | 13+ recommended (declare the optional AI assistant in the questionnaire) |
| Support URL | — | https://pocket.bitos.space |
| Marketing URL | — | https://pocket.bitos.space |
| Privacy policy URL | — | https://pocket.bitos.space/privacy.html |
| Copyright | — | 2026 BitOS Labs |

## Promotional text (max 170 characters)

```
Your sats, budgets, and private journal stay on your device. Sync encrypted notes through Nostr when you choose. No ads, no tracking, no account required.
```

## Keywords (max 100 characters, comma-separated)

```
bitcoin,sats,lightning,ledger,budget,journal,nostr,expense,finance,offline,private
```

## Description (max 4,000 characters)

PocketZap is a private, offline-first ledger for Bitcoin sats and everyday money, with an encrypted journal built on Nostr.

No account. No ads. No tracking. Your transactions, budgets, goals, and notes are stored on your device first. Connect a Nostr key only when you want encrypted backup and sync across devices.

TRACK YOUR SATS
• Record zaps, Lightning payments, income, and expenses in sats or fiat
• Multi-currency accounts, transfers, and BTC/fiat conversion
• Budgets, savings goals, recurring entries, and CSV/JSON export

PRIVATE JOURNAL
• Encrypted notes (NIP-44 / NIP-04) that only you can read
• Tags, search, and links between entries and transactions
• Sync through the Nostr relays you choose

BUILT FOR OFFLINE USE
• Instant local SQLite storage; the core app works without a connection
• Optional relay sync with conflict-safe merging
• Face ID / biometric lock and encrypted key storage

OPTIONAL AI ASSISTANT
• Ask questions about your spending, budgets, and goals
• Add transactions from a sentence, a receipt photo, or voice
• Zero-retention by default: only the minimum aggregates leave your device

OPEN AND VERIFIABLE
• Open source under the MIT license
• Deterministic Rust core shared by iOS, macOS, Android, Windows, and Linux
• GitHub releases are built in public CI with published SHA-256 checksums

PocketZap is for people who want to own their money data. Your keys, your notes, your ledger.

## What's New (per version)

```
• Faster local ledger and journal loading
• Budget, goal, and recurring-entry fixes
• Improved Nostr relay sync reliability
• Accessibility and translation updates
```

## Screenshots

See `store/play/graphics/README.md` for the required sizes. Apple requires the
6.9-inch iPhone and 13-inch iPad sets while iPad remains supported.

## Build and upload

```sh
IOS_TEAM_ID=ABCDE12345 make package-ios          # archive + export IPA
IOS_TEAM_ID=ABCDE12345 make package-ios-upload   # archive, export, validate, upload
```

Then TestFlight → internal testing → App Store submission. See
`docs/store-release.md`.
