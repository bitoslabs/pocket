# Bitdigo Platform AI Integration (`api.bitdigo.com`)

> **Status**: Implementation guide
> **Service**: Bitdigo Platform gateway (`https://api.bitdigo.com`)
> **App ID**: `pocketzap`

PocketZap is local-first: transactions, budgets, zaps, and decrypted journal
entries live on-device (IndexedDB on web, SQLite in Rust). The AI gateway only
orchestrates; PocketZap executes tools locally and sends aggregates.

PocketZap previously targeted the legacy `bdgo-ai-service` at
`ai.bitdigo.com`. All clients now use the Bitdigo commercial gateway at
`api.bitdigo.com` and normalize its `{ status, data }` envelopes and response
shapes to the flat models consumed by the UI.

## 0. Config

`apps/web/js/config.js` contains:

```js
ai: {
    baseUrl: 'https://api.bitdigo.com',
    appId: 'pocketzap',
    appKey: '',
    tokenRefreshSkewMs: 30000,
    requestTimeoutMs: 60000
},
```

Native clients keep the same values in `AIConfig` (iOS/macOS),
`AiServiceConfig` (Android), and `BASE_URL` (desktop `ai.rs`).

Storage keys on web:

```js
AI_ACCESS_TOKEN: 'ai_access_token',
AI_REFRESH_TOKEN: 'ai_refresh_token',
AI_TOKEN_EXPIRY: 'ai_token_expiry',
AI_WORKSPACE_ID: 'ai_workspace_id',
```

`AI_WORKSPACE_ID` is resolved and persisted when API keys are managed (see
§4). Native clients persist the same workspace id alongside the refresh token
(iOS `UserDefaults` key `pocketzap.aiWorkspaceId`, Android session JSON,
desktop `ai_session.json`).

For local-network testing, point `baseUrl` at the gateway LAN URL (default
gateway port `4100`, e.g. `http://192.168.x.x:4100`), and set
`NOSTR_AUTH_DOMAIN` / `GATEWAY_PUBLIC_BASE_URL` on the gateway to match. Do not
commit a LAN IP.

## 1. Gateway endpoints used by PocketZap

| Concern | Gateway endpoint | Response shape (inside `data`) |
| :--- | :--- | :--- |
| Challenge | `POST /v1/auth/challenge` `{ appId }` | `{ challenge, expiresAt }` |
| Verify | `POST /v1/auth/verify` `{ event, appId?, workspaceId? }` | `{ tokens, auth }` |
| Refresh | `POST /v1/auth/refresh` `{ refreshToken }` | `{ accessToken, refreshToken, accessExpiresIn, refreshExpiresIn }` |
| Logout | `POST /v1/auth/logout` `{ refreshToken }` | `{ loggedOut: true }` |
| Chat SSE | `POST /v1/ai/chat` | SSE events `delta`, `tool_call`, `usage`, `session`, `error` |
| Models | `GET /v1/models` | OpenAI-style list |
| Balance | `GET /v1/credits/balance` | `{ available, reserved }` |
| Packs | `GET /v1/billing/packs` | `[{ id, label, credits, prices: { SAT: n, … } }]` |
| Gifts | `GET /v1/billing/gifts` | `{ gifts: [...], claimed: [{ claim, gift }] }` |
| Claim gift | `POST /v1/billing/gifts/:giftId/claim` | `{ gift, claim, applied, scope }` |
| Checkout | `POST /v1/billing/checkout` `{ rail: "bitos_pay", currency: "SAT", packId, idempotencyKey }` | `{ invoice, session }` |
| Invoice status | `GET /v1/billing/invoices/:invoiceId` | `{ id, status, creditsToGrant, … }` |
| Workspaces | `GET/POST /v1/workspaces` | workspace list / created workspace |
| API keys | `GET/POST /v1/keys`, `DELETE /v1/keys/:keyId` | key records (`X-Workspace-Id` required) |

All successful responses use the platform envelope:

```json
{ "status": "success", "data": { ... } }
```

Errors use `{ "status": "error", "error": { "code": "...", "message": "..." } }`.
Clients unwrap `data` and normalize numeric/string fields; they do not expose
the envelope to UI code.

All authenticated requests send `Authorization: Bearer <accessToken>` and
`X-App-Id: pocketzap`; requests scoped to a workspace also send
`X-Workspace-Id: <uuid>`. `X-App-Key` is included when `appKey` is configured
(required by the gateway when `REQUIRE_APP_KEYS=true`).

## 2. Auth

Use `authService.signEvent(event)` for all three signer modes (and the Rust
signer on native).

### Challenge + JWT

1. `POST /v1/auth/challenge` with `{ "appId": "pocketzap" }`.
   Read `data.challenge`.
2. Sign a `kind: 22242` event with tags:
   - `["challenge", challenge]`
   - `["domain", "api.bitdigo.com"]` (the gateway validates its configured
     auth domain; use the gateway host for local testing)
   - content `"Sign in to Bitdigo AI"`
3. `POST /v1/auth/verify` with `{ "event": signedEvent, "appId": "pocketzap" }`.
   The gateway reads the challenge/domain from the event tags. The response
   envelope contains `{ tokens, auth }`. Optionally pass `workspaceId` in the
   verify body to bind the session to a workspace.
4. Store `data.tokens`: keep `accessToken` in memory and persist
   `refreshToken` + expiry. Tokens are single-use rotating; refresh ~30s before
   `accessExpiresIn` via `POST /v1/auth/refresh` (`data` is the token pair) and
   always persist the returned `refreshToken`.
5. On sign-out call `POST /v1/auth/logout` with the refresh token, then clear
   the session (and workspace id) locally.

### NIP-98

For stateless calls, build the exact body string, hash it with SHA-256, sign a
`kind: 27235` event with `u`, `method`, and `payload` tags (the `u` URL must
match the gateway request URL), then send
`Authorization: Nostr <base64(JSON event)>`.

## 3. Billing, gifts, and top-ups

- **Balance**: `GET /v1/credits/balance` returns `{ available, reserved }`.
  Clients expose `balanceUnits` (string of `available`) plus `available` /
  `reserved` where the UI expects flat fields.
- **Packs**: `GET /v1/billing/packs` returns numeric `credits` and `prices`.
  Clients convert them to strings; SAT prices are shown as sats.
- **Gifts**: gift campaigns use `{ id, title, description, credits, targetType,
  targetAppId, claimsCount, maxClaims, … }`. Clients map them to
  `{ amountUnits, message, audience, claimedCount, remainingClaims,
  claimable, … }`. Claims require `X-Workspace-Id` when a workspace is active;
  personal sessions auto-resolve a personal workspace server-side. `claim`
  returns `{ gift, claim, applied, scope }`; clients refresh the balance after
  claiming.
- **Top-up**: `POST /v1/billing/checkout` with
  `{ rail: "bitos_pay", currency: "SAT", packId, idempotencyKey }` returns
  `{ invoice, session }`. Use `session.qrString` (BOLT11) or `paymentUrl` for
  the QR/wallet link. Poll `GET /v1/billing/invoices/:invoiceId` (3s interval)
  until `status` is `paid`, `expired`, or `failed` (`manual_review` is treated
  as pending). Top-up metadata comes from `invoice.creditsToGrant`.
- **Store builds** (`STORE_BUILD` / `PZ_STORE_BUILD`) still hide the Lightning
  top-up card; Play Billing / StoreKit are required for in-app digital goods.

## 4. API keys (workspace-scoped)

The gateway manages keys at `/v1/keys` (not `/v1/api-keys`) and requires a
workspace-scoped session (owner role to create/revoke, owner/manager to list).

1. Resolve a workspace: `GET /v1/workspaces` and pick an owned workspace
   (prefer the `personal-*` slug), or `POST /v1/workspaces` with
   `{ "name": "Personal" }`.
2. Persist the workspace id and send `X-Workspace-Id` on `/v1/keys` requests.
   The gateway re-resolves the session role for the header.
3. Create with `POST /v1/keys`:
   `{ "name": "...", "scopes": ["ai:read", "ai:agents"], "env": "live",
   "expiresAt": "<ISO-8601>" }` (omit `expiresAt` for no expiry). The response
   `data` is the key record plus raw `key` (`bdg_live_…`), shown once.
4. List `GET /v1/keys` (`data` is an array of records) and revoke
   `DELETE /v1/keys/:keyId`.

Clients normalize records to PocketZap's API key view (`appName`, `id`,
`name`, `prefix`, `createdAt`, `lastUsedAt`, `expiresAt`) and use
`apiKeyBaseUrl()` = `https://api.bitdigo.com/v1` for CLI setup instructions.

## 5. Where things live

| Concern | Location |
| :--- | :--- |
| Web config + storage keys | `apps/web/js/config.js` |
| Web auth (envelope unwrap, JWT/NIP-98) | `apps/web/js/services/ai-auth-service.js` |
| Web transport + normalizers | `apps/web/js/services/ai-service.js` |
| Web assistant / top-up UI | `apps/web/js/pages/assistant.js`, `apps/web/js/components/topup-modal.js` |
| Web settings (balance, API keys) | `apps/web/js/pages/settings.js` |
| iOS/macOS client | `apps/ios/Packages/PocketZapKit/Sources/AICore/AIClient.swift`, `AITypes.swift` |
| Android client | `apps/android/core/ai/.../AiClient.kt`, `AiModels.kt`, `AiServiceConfig.kt` |
| Desktop client | `apps/desktop-ui/src/ai.rs` |
| Local tools (web) | `apps/web/js/services/ai-tools.js` |

## 6. Tool executor

Send only `toolNames`; the gateway/core attaches canonical schemas.

| Tool | Implementation |
| :--- | :--- |
| `get_monthly_budget_status({month})` | `budgetService.getAllBudgetProgress()` + category names; return budget/spent/remaining/percentage. |
| `get_spending_by_category({from,to})` | `zapService.getTransactions({startDate,endDate})` + `utils/ledger.js` `spentByCategory`/`periodTotals`. |
| `get_zap_summary({from,to})` | Filter `transactions` where `raw?.kind === 9735` or `bolt11` exists; sum income vs expense sats. |
| `search_journal_notes({query,limit})` | `journalService.getEntries({search,limit})`; return IDs, titles, short snippets only. |
| `propose_transaction({...})` | Return a draft; open `components/tx-modal.js` or `quick-add.js` prefilled. Persist only after user confirmation. |

Tool loop:
1. On `tool_call`, execute locally.
2. Append the assistant message with `toolCalls`.
3. Append `{ role: "tool", toolCallId, name, content: JSON.stringify(result) }`.
4. Re-POST the full history and repeat until no tool call.

## 7. UI insertion points

- Assistant page: `apps/web/js/pages/assistant.js` (route registered in
  `apps/web/js/app.js`; nav entries in `components/sidebar.js`, `tabbar.js`,
  `rail.js`).
- Top-up modal: `apps/web/js/components/topup-modal.js` (packs → checkout →
  BOLT11 QR → invoice polling → balance refresh).
- Settings AI card + developer API key card: `apps/web/js/pages/settings.js`.
- `402` responses (`payment_required` / `insufficient_credits`) open the top-up
  modal; store builds show the out-of-credits message instead.

### Composer attachments and voice

The assistant composer mirrors the mobile reference layout: one rounded input
shell with image attach, optional voice dictation, and a circular send action.

- **Images**: clients downscale/compress the selected image and send an
  OpenAI-compatible multimodal user message:
  `content: [{ "type": "text", ... }, { "type": "image_url", "image_url": { "url": "data:image/jpeg;base64,..." } }]`.
  Plain text messages keep `content` as a string for compatibility. If the
  selected model does not support vision, the service returns its normal 4xx
  error and the client shows it in the thread.
- **Voice**: dictation happens locally (Web Speech API, iOS/macOS
  `SFSpeechRecognizer`, Android `RecognizerIntent`, Windows/Linux desktop
  whisper.cpp via `cpal`). Only the resulting transcript is added to the
  message; raw audio is never uploaded to the AI service.
- **Limits**: images are capped at 8 MB before compression, then scaled to a
  maximum side of 1536 px and JPEG quality 0.84.

## 8. Privacy

- `zeroRetention: true` by default for Personal data.
- Send only tool aggregates; never raw journal text, full transaction lists,
  contact details, or the `nsec`.
- Journal entries are stored decrypted locally but encrypted on relay publish;
  treat tool results as plaintext and minimize snippets.
- Keep `config.ai.appId` fixed to `pocketzap`; never send an admin token.
- Store builds disable the Lightning top-up (`STORE_BUILD` /
  `PZ_STORE_BUILD`): the App Store and Google Play require their own billing
  for in-app digital goods. Direct and web builds keep the Lightning flow.
  See [`../store-release.md`](../store-release.md).

## 9. Conventions

- Zero-build ES modules, `van.tags`, `Component` lifecycle.
- Services are singletons: `export const aiService = new AiService()`.
- i18n: `t("dot.path")`; add keys to `en`, `th`, and `lo` dictionaries.
  Run `make sync-i18n`.
- Errors: throw `Error` with a user-facing message; pages use `toast(...)`.
- Money: keep AI credit strings as strings/`BigInt`; no floating-point credits.
- Gateway envelope: always unwrap `data` in the client layer and normalize
  numbers to strings before handing payloads to UI code.

## 10. Checklist

1. Point all clients at `https://api.bitdigo.com`. (done)
2. Unwrap `{ status, data }` auth envelopes; verify body `{ event, appId }`. (done)
3. Chat SSE via `/v1/ai/chat`; models via `/v1/models`. (done)
4. Balance via `/v1/credits/balance`; packs/gifts normalized. (done)
5. Top-ups via `/v1/billing/checkout` + invoice polling. (done)
6. Workspace-scoped API keys via `/v1/keys` with `X-Workspace-Id`. (done)
7. Revoke session on logout and clear workspace id; persist rotated refresh tokens. (done)
8. Tests for NIP-98 hashing, SSE parsing, and gateway normalization. (done)

### Native apps

- **iOS/macOS**: `AICore` (envelope-unwrapping challenge/JWT, refresh, SSE,
  NIP-98, tools, checkout/invoice polling, workspace-scoped keys) +
  `FeatureAssistant` screen; Keychain-backed AI session in `SecretKeyVault`;
  Assistant tab/section and settings card.
- **Android**: `core:ai` (`HttpURLConnection` JSON/SSE, envelope parsing,
  auth, tools, workspace-scoped keys) + `feature:assistant` Compose screen;
  EncryptedSharedPreferences AI session; Assistant destination and settings
  card.
- **Windows/Linux desktop**: `apps/desktop-ui/src/ai.rs` (`ureq` JSON/SSE,
  auth, tools, checkout/invoice polling, workspace-scoped keys) + Assistant
  tab and settings card; refresh token + workspace id stored with `0600`
  permissions. `apps/desktop-ui/src/dictation.rs` records with `cpal` and
  transcribes locally with whisper.cpp; `ggml-tiny.en.bin` (~77 MB) downloads
  once on first use. Building the desktop UI requires CMake, and Linux builds
  need ALSA development headers.
