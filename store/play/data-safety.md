# Google Play Data safety answers

Use this mapping in Play Console → App content → Data safety. It reflects the
current code: local-first storage, user-chosen Nostr relays, and an optional
zero-retention AI assistant.

## Does your app collect or share any of the required user data types?

**Yes — User IDs only.** The optional AI assistant authenticates with the
user's Nostr public key (npub) and stores that key with a prepaid credit
balance to meter usage. Everything else stays on the device or is processed
ephemerally.

| Data type | Collected | Shared | Purpose | Optional | Notes |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Personal info → User IDs | Yes | No | App functionality | Yes (AI assistant) | Nostr public key (npub). Not linked to a real-world identity. |
| Financial info → Other financial info | No | No | — | — | Transactions, budgets, and goals stay in local SQLite. AI requests send only short aggregates, with zero retention. |
| Messages → Other in-app messages | No | No | — | — | AI prompts are processed ephemerally (`zeroRetention: true`, `saveSession: false`); not stored or used for training. |
| Photos and videos → Photos | No | No | — | — | Attached receipt images are processed ephemerally and not stored. |
| Audio → Voice or sound recordings | No | No | — | — | Voice is transcribed on-device; raw audio is never uploaded. |
| Location, contacts, calendar, health, SMS, call logs | No | No | — | — | Not requested. |
| App activity, search history, in-app actions | No | No | — | — | No analytics SDK. |
| Device or other IDs | No | No | — | — | No advertising or device identifiers. |

If the AI service starts retaining prompts, session history, or images, change
the three "No" rows above to **Collected → App functionality** before the next
release.

## Security practices

| Question | Answer |
| :--- | :--- |
| Is all user data encrypted in transit? | Yes. HTTPS/TLS for the AI service; NIP-44/NIP-04 for journal sync. |
| Do you provide a way for users to request data deletion? | Yes. Local data is removed in Settings or by uninstalling. AI account data is deleted on request via the privacy-policy contact. |
| Is data collected from children? | No. The app is rated for general use and does not target children. |
| Do you share data with third parties? | No. Nostr relays are chosen by the user and receive only encrypted events. The AI service is first-party. |
| Is data used for advertising or tracking? | No. There are no ads, tracking SDKs, or cross-app identifiers. |

## Content rating questionnaire

- Category: Finance / Utility
- Violence, sexual content, profanity, gambling, drugs: **No**
- User-generated content shared publicly: **No** (journal is encrypted; relays are user-chosen)
- In-app purchases: **No** (the Lightning credit top-up is hidden in Play builds; implement Play Billing before enabling it)
- Ads: **No**

## App access (review instructions)

The core app needs no account. Reviewers can:

1. Open the app and choose **Continue offline** / guest mode.
2. Add a transaction from the **+ Add** button.
3. Open **Ledger**, **Goals**, and **Journal** to see local features.

The AI assistant requires a locally generated Nostr key and network access; it
is optional for review.
