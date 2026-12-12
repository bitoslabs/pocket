# bdgo-ai-service Integration

> **Status**: Implementation guide
> **Service**: `bdgo-ai-service` (`https://ai.bitdigo.com`)
> **App ID**: `pocketzap`
> **Repository**: `~/Desktop/workspace/bitos/bitos-pocketzap`

PocketZap is local-first: transactions, budgets, zaps, and decrypted journal
entries live on-device (IndexedDB on web, SQLite in Rust). The AI service only
orchestrates; PocketZap executes tools locally and sends aggregates.

## 0. Config already added

`apps/web/js/config.js` now contains:

```js
ai: {
    baseUrl: 'https://ai.bitdigo.com',
    appId: 'pocketzap',
    tokenRefreshSkewMs: 30000,
    requestTimeoutMs: 60000
},
```

and storage keys:

```js
AI_ACCESS_TOKEN: 'ai_access_token',
AI_REFRESH_TOKEN: 'ai_refresh_token',
AI_TOKEN_EXPIRY: 'ai_token_expiry',
AI_WORKSPACE_ID: 'ai_workspace_id',
```

For local-network testing, temporarily set `config.ai.baseUrl` to the AI
service LAN URL, e.g. `http://192.168.x.x:8787`, and run the AI service with
`pnpm dev:lan`. Do not commit a LAN IP.

## 1. Where things live

| Concern | Current location |
| :--- | :--- |
| Web boot + service wiring | `apps/web/js/app.js` |
| Central config + storage keys | `apps/web/js/config.js` |
| Unified signer (NIP-07 / NIP-46 / local nsec) | `apps/web/js/services/auth-service.js` |
| NIP-46 client | `apps/web/js/services/nip46-service.js` |
| Local persistence | `apps/web/js/services/storage-service.js` |
| Transactions / zaps | `apps/web/js/services/zap-service.js`, `apps/web/js/utils/ledger.js` |
| Budgets | `apps/web/js/services/budget-service.js` |
| Journal | `apps/web/js/services/journal-service.js` |
| Settings UI | `apps/web/js/pages/settings.js` |
| Native Rust FFI | `rust-core/crates/pocketzap-ffi/src/lib.rs` |

There is **no existing NIP-98, JWT, HTTP auth, AI client, chat UI, or top-up
code**. All of it is new.

## 2. Auth

Use `authService.signEvent(event)` for all three signer modes.

### Challenge + JWT (recommended for chat/SSE)

New file: `apps/web/js/services/ai-auth-service.js`

```js
const challengeRes = await fetchJson(`${config.ai.baseUrl}/v1/auth/challenge`, {
  method: "POST",
});
const { challenge } = challengeRes;

const event = await authService.signEvent({
  kind: 22242,
  created_at: Math.floor(Date.now() / 1000),
  tags: [
    ["challenge", challenge],
    ["domain", new URL(config.ai.baseUrl).host],
  ],
  content: "Sign in to bdgo-ai-service",
});

const verifyRes = await fetchJson(`${config.ai.baseUrl}/v1/auth/verify`, {
  method: "POST",
  headers: config.ai.appKey ? { "X-App-Key": config.ai.appKey } : {},
  body: JSON.stringify({ event, challenge, appId: "pocketzap" }),
});
// verifyRes.tokens.accessToken / refreshToken
// verifyRes.user.freeTier = { limit, used, remaining, resetsAt }
// verifyRes.user.balanceUnits = "0"
```

Show the free-credit card immediately from `verifyRes.user.freeTier`; refresh it
from `GET /v1/auth/me` or `/v1/billing/balance` after each AI response.

Token lifecycle:
- Keep the access token in memory; persist the refresh token with
  `storageService.setLocal(config.storage.keys.AI_REFRESH_TOKEN, token)`.
- Refresh ~30s before `accessExpiresIn` using `POST /v1/auth/refresh`. Tokens
  are **single-use**: always persist the returned `refreshToken`; a 401 means
  sign in again.
- `config.ai.appKey` is optional and sent as `X-App-Key`; set it when the
  service enables `REQUIRE_APP_KEYS`.
- On `Events.AUTH_LOGOUT` in `apps/web/js/app.js`, call
  `aiAuthService.logout()` to revoke the session server-side before clearing.
- Do not persist the access token in a long-lived localStorage slot if
  `sessionStorage` is acceptable.

### NIP-98

Build the exact body string, hash it, sign, and send that exact string:

```js
const body = JSON.stringify(payload);
const hash = await sha256Hex(body); // crypto.subtle.digest("SHA-256", ...)
const event = await authService.signEvent({
  kind: 27235,
  created_at: Math.floor(Date.now() / 1000),
  tags: [
    ["u", `${config.ai.baseUrl}/v1/ai/extract`],
    ["method", "POST"],
    ["payload", hash],
  ],
  content: "",
});
headers.Authorization = `Nostr ${btoa(JSON.stringify(event))}`;
```

## 3. HTTP + SSE client

New file: `apps/web/js/services/ai-service.js` (singleton, like other services).

```js
async chat({ messages, lang, toolNames, zeroRetention = true, onDelta, onToolCall, signal }) {
  const response = await fetch(`${config.ai.baseUrl}/v1/ai/chat`, {
    method: "POST",
    headers: {
      ...(await this.authHeaders()),
      "Content-Type": "application/json",
      "X-App-Id": "pocketzap",
    },
    body: JSON.stringify({ messages, lang, toolNames, zeroRetention, saveSession: false }),
    signal,
  });
  if (!response.ok) throw await toAiError(response);
  // Read response.body.getReader(), decode, split on "\n\n", parse `data:` lines.
}
```

Do **not** use `EventSource`: it cannot POST or send `Authorization`.

Handle events: `delta`, `tool_call`, `usage`, `done`, `error`.
On `402`, open the top-up modal.

For requests that need a workspace, send `X-Workspace-Id` from
`config.storage.keys.AI_WORKSPACE_ID`; PocketZap normally uses the personal
credit account and can omit it.

## 4. Tool executor

New file: `apps/web/js/services/ai-tools.js`.

Send only `toolNames`; the server attaches the canonical schemas.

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

## 5. UI insertion points

- New page: `apps/web/js/pages/assistant.js`
  - Register in `apps/web/js/app.js` `_setupRouter()`.
  - Add nav entries in `components/sidebar.js` (and `tabbar.js`/`rail.js`).
- New top-up modal: `apps/web/js/components/topup-modal.js`
  - Use existing `components/modal.js`, `components/toast.js`, vendored
    `vendor/qrcode.js`.
  - Flow: packs → topup → show BOLT11 QR → order stream → refresh balance.
- Settings card: `apps/web/js/pages/settings.js` `template()` near `_syncCard`.
  Include balance, top-up, zero-retention note, and assistant link.
- After sign-in, show “Free AI requests today: {remaining}/{limit}” from
  `user.freeTier`; update it from `usage.freeTier` or `/v1/billing/balance`.
- On `402`, open top-up directly from the assistant page.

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

## 6. Privacy

- `zeroRetention: true` by default for Personal data.
- Send only tool aggregates; never raw journal text, full transaction lists,
  contact details, or the `nsec`.
- Journal entries are stored decrypted locally but encrypted on relay publish;
  treat tool results as plaintext and minimize snippets.
- Keep `config.ai.appId` fixed to `pocketzap`; never send an admin token.
- Mobile store builds disable the Lightning top-up (`STORE_BUILD` /
  `PZ_STORE_BUILD`): the App Store and Google Play require their own billing
  for in-app digital goods. Direct and web builds keep the Lightning flow.
  See [`../store-release.md`](../store-release.md).

## 7. Native apps (if implementing beyond web)

| Platform | Auth | Insertion |
| :--- | :--- | :--- |
| iOS/macOS | Rust `auth.signEvent` via `PocketZapCoreClient` | Add a typed signer helper; token storage in `AppSecurity/SecretKeyVault.swift`; UI under `FeatureSettings` / new Assistant feature. |
| Android | `PocketZapRepository.signEvent` (Rust/JNA) | Add `core/ai` transport; token storage in `core/security/SecretVault.kt`; `feature/assistant`. |
| Desktop | `pocketzap-ffi` directly | Add AI module in `apps/desktop-ui/src/lib.rs` using `ureq`; platform secret store for tokens. |

Native local reads already exist via FFI: `transactions.list|stats|spendingByCategory`,
`budgets.progress|allProgress`, `journal.list|tags`, `sync.pullZaps`.

## 8. Conventions

- Zero-build ES modules, `van.tags`, `Component` lifecycle.
- Services are singletons: `export const aiService = new AiService()`.
- i18n: `t("dot.path")`; add keys to `en`, `th`, and `lo` dictionaries.
  Run `make sync-i18n`.
- Errors: throw `Error` with a user-facing message; pages use `toast(...)`.
- Money: keep AI credit strings as strings/`BigInt`; no floating-point credits.

## 9. Checklist

1. Add `config.ai` + token storage keys. (done)
2. Add `ai-auth-service.js` (challenge/JWT + refresh + optional NIP-98). (done)
3. Add `ai-service.js` JSON/SSE transport and error mapping. (done)
4. Add `ai-tools.js` for the five PocketZap tools. (done)
5. Add assistant page, nav entry, and top-up modal. (done)
6. Revoke the session on logout (`aiAuthService.logout()`); persist rotated refresh tokens per pubkey. (done)
7. Add tests for NIP-98 hashing, SSE parsing, and ledger aggregation. (done)
8. Add multimodal composer (image attachment + local voice dictation). (done)

### Native apps (done)

- **iOS/macOS**: `AICore` (challenge/JWT, refresh, SSE, NIP-98, tools) + `FeatureAssistant` screen; Keychain-backed AI session in `SecretKeyVault`; Assistant tab/section and settings card. `AIConfig.appKey` and `AIClient.logout()` cover app-key enforcement and sign-out revocation.
- **Android**: `AiClient` sends `X-App-Key` when configured and revokes via `logout()`.
- **Desktop**: `AiClient` sends `X-App-Key` and revokes off-thread via `logout()`.
- **Android**: `core:ai` (HttpURLConnection JSON/SSE, auth, tools) + `feature:assistant` Compose screen; EncryptedSharedPreferences AI session; Assistant destination and settings card.
- **Windows/Linux desktop**: `apps/desktop-ui/src/ai.rs` (ureq JSON/SSE, auth, tools) + Assistant tab and settings card; refresh token stored with `0600` permissions. Shared desktop UI is used by both shells. `apps/desktop-ui/src/dictation.rs` records with `cpal` and transcribes locally with whisper.cpp; `ggml-tiny.en.bin` (~77 MB) downloads once on first use. Building the desktop UI now requires CMake, and Linux builds need ALSA development headers.
