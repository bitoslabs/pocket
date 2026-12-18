# App Store Connect — App Privacy

Use these answers in App Store Connect → App Privacy. They match
`apps/ios/PocketZapApp/PrivacyInfo.xcprivacy`.

## Tracking

- Does your app use data for tracking? **No**
- Tracking domains: **none**

## Data types

| Data type | Collected | Linked to user | Used for tracking | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| Identifiers → User ID | Yes | Yes | No | App Functionality |
| User Content → Other user content | No | — | — | — |
| Photos or Videos → Photos | No | — | — | — |
| Audio Data → Voice or sound recordings | No | — | — | — |
| Financial Info | No | — | — | — |
| Diagnostics | No | — | — | — |
| Usage Data | No | — | — | — |
| Location, Contacts, Health, Browsing History | No | — | — | — |

### Why only the User ID

- The optional AI assistant authenticates with the user's Nostr public key
  (npub) and stores that key with a prepaid credit balance to meter usage.
- AI prompts, attached receipt images, and tool aggregates are processed with
  `zeroRetention: true` and `saveSession: false`. They are not stored, not used
  for training, and not shared. Apple's definition of "collection" excludes
  data kept only for a real-time request, so these rows are **No**.
- Voice is transcribed on-device; raw audio is never uploaded.
- Ledger and journal data live in local SQLite. Journal sync publishes only
  NIP-44/NIP-04 ciphertext to relays the user chooses.

If request logging, session history, or image storage is ever enabled in the
Bitdigo Platform gateway (`api.bitdigo.com`), change **User Content**,
**Photos**, and possibly **Audio Data** to **Yes → App Functionality** and
update the privacy manifest.

## Data deletion

- Local data: Settings → erase all data, or uninstall the app.
- AI account data (npub, credit balance): request deletion through the contact
  in https://pocket.bitos.space/privacy.html (section 6).
- The app does not create a server-side journal or transaction store, so there
  is no other data to delete.

> **Review risk:** Guideline 5.1.1(v) requires in-app account deletion when an
> app supports account creation. PocketZap has no registration form, but the
> optional AI service keys data by npub. If App Review treats that as an
> account, add a "Delete AI account" action that calls a service endpoint
> before submitting.

## Export compliance

`ITSAppUsesNonExemptEncryption` is set to `false` in `apps/ios/project.yml`.
The app uses HTTPS/TLS (OS-provided), Nostr signatures, and NIP-44 encryption
for user journal content. Before submitting in a new jurisdiction, confirm the
answer with the App Store Connect encryption questionnaire and your counsel;
change the key to `true` if your classification requires it, then upload the
annual self-classification report.
