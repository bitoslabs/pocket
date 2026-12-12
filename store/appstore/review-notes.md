# App Review notes

Paste this into App Store Connect → App Review Information → Notes.

```
PocketZap is a local-first sats ledger and private journal. No account or login
is required for the core app.

Review steps:
1. Launch the app and choose guest/offline mode if prompted.
2. Tap "+ Add" and save a transaction.
3. Open Ledger, Goals, and Journal to see the local features.
4. Settings includes CSV/JSON export, biometric lock, and data deletion.

Optional AI assistant:
- It requires a locally generated Nostr key and network access.
- Requests are authenticated with the npub; no email/password account exists.
- Credit top-ups are disabled in this build. There are no in-app purchases.
- Prompts and attachments use zero retention and are not stored.

Nostr sync:
- The user chooses relays. Journal events are encrypted on-device before
  publishing; the app never sends private keys anywhere.

Permissions:
- Camera: receipt capture in the optional AI assistant.
- Microphone / Speech Recognition: optional voice dictation; audio is
  transcribed on-device.
- Face ID: unlock the locally stored Nostr signing key.

No ads, analytics, tracking, or third-party SDKs are included.
Support: https://pocket.bitos.space
```

## Build information for reviewers

| Item | Value |
| :--- | :--- |
| Bundle ID | `com.bitdigo.pocketzap` |
| Demo account | Not required |
| In-app purchases | None |
| Ads | None |
| Sign in with Apple | Not used |
| External purchase links | None in store builds |
| Age rating | 13+ recommended while the AI assistant is enabled |

## Age rating notes

The core app is a finance tracker with no objectionable content. The optional AI
assistant accepts free-form text and images, so answer the App Store Connect
questionnaire for user-generated/AI content. Review the assistant's output
filtering before selecting a lower rating.
