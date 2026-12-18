/**
 * AI Service — Bitdigo Platform gateway transport (`https://api.bitdigo.com`).
 *
 * JSON requests and the POST/SSE chat stream live here. The browser
 * `EventSource` API cannot send an Authorization header or a POST body, so the
 * stream is read manually from `response.body`. Platform endpoints wrap their
 * payloads in `{ status, data }`; methods normalize them to the flat shapes
 * used by PocketZap UI components.
 *
 * @module services/ai-service
 */

import { config } from '../config.js';
import { store } from '../core/state.js';
import { aiAuthService, unwrapPlatformEnvelope } from './ai-auth-service.js';
import { storageService } from './storage-service.js';

function storageWorkspaceId() {
    return storageService.getLocal(config.storage.keys.AI_WORKSPACE_ID) || null;
}

/** Error raised for a non-2xx AI response. */
export class AiError extends Error {
    constructor(message, { status = 0, code = 'ai_error', details = null, requestId = null } = {}) {
        super(message);
        this.name = 'AiError';
        this.status = status;
        this.code = code;
        this.details = details;
        this.requestId = requestId;
    }

    get isPaymentRequired() {
        const code = String(this.code || '').toLowerCase();
        return this.status === 402 || code === 'payment_required' || code === 'insufficient_credits';
    }
}

/**
 * Convert a failed fetch response into an AiError.
 * @param {Response} response
 * @returns {Promise<AiError>}
 */
export async function toAiError(response) {
    let body = null;
    try {
        body = await response.json();
    } catch {
        body = null;
    }
    const detail = body?.error || {};
    return new AiError(detail.message || `AI request failed (${response.status})`, {
        status: response.status,
        code: detail.code || 'ai_error',
        details: detail.details ?? null,
        requestId: body?.requestId ?? null,
    });
}

/**
 * Parse one SSE block (text between blank lines).
 * @param {string} block
 * @returns {{event: string, data: string}|null}
 */
export function parseSseBlock(block) {
    const lines = String(block).split(/\r?\n/);
    let event = 'message';
    const data = [];
    for (const line of lines) {
        if (!line || line.startsWith(':')) continue;
        const colon = line.indexOf(':');
        const field = colon === -1 ? line : line.slice(0, colon);
        let value = colon === -1 ? '' : line.slice(colon + 1);
        if (value.startsWith(' ')) value = value.slice(1);
        if (field === 'event') event = value;
        else if (field === 'data') data.push(value);
    }
    if (!data.length) return null;
    return { event, data: data.join('\n') };
}

/**
 * Incremental SSE parser. Feed text chunks as they arrive; complete events are
 * returned immediately. `flush()` handles a final block without a trailing
 * blank line.
 */
export function createSseParser() {
    let buffer = '';

    const drain = () => {
        const events = [];
        let match = buffer.match(/\r?\n\r?\n/);
        while (match) {
            const index = match.index;
            const block = buffer.slice(0, index);
            buffer = buffer.slice(index + match[0].length);
            const event = parseSseBlock(block);
            if (event) events.push(event);
            match = buffer.match(/\r?\n\r?\n/);
        }
        return events;
    };

    return {
        feed(chunk) {
            buffer += String(chunk);
            return drain();
        },
        flush() {
            const rest = buffer.trim();
            buffer = '';
            if (!rest) return [];
            const event = parseSseBlock(rest);
            return event ? [event] : [];
        },
    };
}

/**
 * Build an OpenAI-compatible user content payload. Plain text stays a string;
 * an attached image becomes a multimodal content-part array.
 * @param {string} text
 * @param {string|null} imageDataUrl
 * @returns {string|Array<Object>}
 */
export function buildUserContent(text, imageDataUrl) {
    const prompt = String(text || '').trim();
    if (!imageDataUrl) return prompt;
    return [
        ...(prompt ? [{ type: 'text', text: prompt }] : []),
        { type: 'image_url', image_url: { url: imageDataUrl } },
    ];
}

function asText(value, fallback = '') {
    if (value === undefined || value === null) return fallback;
    return String(value);
}

function appDisplayName(appId) {
    const names = { pocketzap: 'PocketZap', cli: 'Bitdigo CLI' };
    return names[appId] || appId || 'Bitdigo';
}

function normalizeInvoiceStatus(status) {
    const value = String(status || 'pending').toLowerCase();
    if (value === 'manual_review') return 'pending';
    return ['pending', 'paid', 'failed', 'expired'].includes(value) ? value : 'pending';
}

/** Normalize `/v1/credits/balance` into the flat `balanceUnits` shape. */
export function normalizeBalance(payload) {
    const data = unwrapPlatformEnvelope(payload) || {};
    const units =
        data.balanceUnits !== undefined
            ? data.balanceUnits
            : data.available !== undefined
            ? data.available
            : data.balance ?? 0;
    return {
        ...data,
        balanceUnits: asText(units, '0'),
        accountId: data.accountId ?? data.walletId ?? null,
        scope: data.scope ?? null,
    };
}

/** Normalize a gateway credit pack (numeric fields) to string amounts. */
export function normalizePack(pack) {
    const prices = {};
    for (const [key, value] of Object.entries(pack?.prices || {})) {
        prices[key] = asText(value, '0');
    }
    return {
        id: asText(pack?.id),
        label: asText(pack?.label),
        credits: asText(pack?.credits, '0'),
        prices,
    };
}

/** Normalize the public `/v1/billing/packs` envelope. */
export function normalizePacks(payload) {
    const data = unwrapPlatformEnvelope(payload);
    const list = Array.isArray(data) ? data : Array.isArray(data?.packs) ? data.packs : [];
    return { packs: list.map(normalizePack) };
}

/** Normalize a Bitdigo gift campaign to PocketZap's gift view. */
export function normalizeGift(raw) {
    const record = raw || {};
    const claimedCount = Number(record.claimedCount ?? record.claimsCount ?? 0) || 0;
    const maxClaims = record.maxClaims ?? null;
    return {
        id: asText(record.id),
        audience: asText(record.audience ?? record.targetType, 'all'),
        appId: record.appId ?? record.targetAppId ?? null,
        title: asText(record.title),
        message: record.message ?? record.description ?? null,
        amountUnits: asText(record.amountUnits ?? record.credits, '0'),
        maxClaims,
        claimedCount,
        remainingClaims:
            record.remainingClaims ??
            (maxClaims != null ? Math.max(0, Number(maxClaims) - claimedCount) : null),
        startsAt: record.startsAt ?? null,
        expiresAt: record.expiresAt ?? null,
        status: asText(record.status ?? (record.revokedAt ? 'revoked' : 'active'), 'active'),
        claimable: record.claimable ?? true,
    };
}

/** Normalize a gateways gift claim record. */
export function normalizeGiftClaim(raw) {
    const record = raw || {};
    return {
        id: asText(record.id),
        giftId: asText(record.giftId),
        amountUnits: asText(record.amountUnits ?? record.credits, '0'),
        ledgerId: record.ledgerId ?? record.creditGrantId ?? null,
        claimedAt: record.claimedAt ?? null,
    };
}

/** Normalize the `/v1/billing/gifts` envelope. */
export function normalizeGifts(payload) {
    const data = unwrapPlatformEnvelope(payload) || {};
    const giftsRaw = Array.isArray(data) ? data : Array.isArray(data.gifts) ? data.gifts : [];
    const claimedRaw = Array.isArray(data.claimed) ? data.claimed : [];
    return {
        gifts: giftsRaw.map(normalizeGift),
        claimed: claimedRaw.map((entry) => normalizeGiftClaim(entry?.claim ?? entry)),
    };
}

/** Normalize a gateway API key record. */
export function normalizeApiKey(raw) {
    const record = raw || {};
    const appId = asText(record.appId, config.ai.appId);
    return {
        id: asText(record.id),
        name: asText(record.name),
        appId,
        appName: asText(record.appName, appDisplayName(appId)),
        prefix: asText(record.prefix),
        createdAt: asText(record.createdAt),
        lastUsedAt: record.lastUsedAt ?? null,
        expiresAt: record.expiresAt ?? null,
    };
}

/** Map a gateway invoice (+ optional checkout session) to the order view. */
export function normalizeOrderFromInvoice(invoice, session = {}) {
    const inv = invoice || {};
    const sess = session || {};
    const paymentText =
        sess.qrString ?? inv.qrString ?? sess.paymentUrl ?? inv.paymentUrl ?? null;
    return {
        id: asText(inv.id),
        rail: asText(inv.paymentRail ?? sess.rail, 'bitos_pay'),
        provider: asText(inv.provider ?? sess.provider),
        currency: asText(inv.currency, 'SAT'),
        amountMinor: asText(inv.amountMinor, '0'),
        creditsToGrant: asText(inv.creditsToGrant, '0'),
        externalRef: asText(inv.externalRef ?? sess.sessionId),
        qrOrInvoice: paymentText,
        status: normalizeInvoiceStatus(inv.status ?? sess.status),
        paidAt: inv.paidAt ?? null,
        expiresAt: asText(inv.expiresAt ?? sess.expiresAt),
        createdAt: asText(inv.createdAt, new Date().toISOString()),
    };
}

/** Normalize the `/v1/billing/checkout` response into legacy topup fields. */
export function normalizeCheckout(payload) {
    const data = unwrapPlatformEnvelope(payload) || {};
    const invoice = data.invoice || {};
    const session = data.session || {};
    const order = normalizeOrderFromInvoice(invoice, session);
    const invoiceText = asText(
        session.qrString ?? invoice.qrString ?? invoice.paymentUrl ?? session.paymentUrl
    );
    return { order, invoice: invoiceText, provider: order.provider };
}

function abortError() {
    try {
        return new DOMException('Aborted', 'AbortError');
    } catch {
        const error = new Error('Aborted');
        error.name = 'AbortError';
        return error;
    }
}

function idempotencyKey() {
    try {
        if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID();
    } catch {
        /* fall through */
    }
    return `pz-${Date.now()}-${Math.random().toString(36).slice(2, 12)}`;
}

/** Small helper that supports AbortSignal.timeout where available. */
function timeoutSignal(ms, outerSignal) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(new Error('AI request timed out')), ms);
    const signals = [controller.signal];
    if (outerSignal) signals.push(outerSignal);

    if (typeof AbortSignal.any === 'function') {
        return {
            signal: AbortSignal.any(signals),
            cleanup: () => clearTimeout(timer),
        };
    }

    const onAbort = () => controller.abort(outerSignal.reason);
    if (outerSignal) {
        if (outerSignal.aborted) onAbort();
        else outerSignal.addEventListener('abort', onAbort, { once: true });
    }
    return {
        signal: controller.signal,
        cleanup: () => {
            clearTimeout(timer);
            outerSignal?.removeEventListener('abort', onAbort);
        },
    };
}

class AiService {
    constructor() {
        this._inFlight = null;
    }

    /** Base URL without a trailing slash. */
    get baseUrl() {
        return String(config.ai.baseUrl || '').replace(/\/+$/, '');
    }

    async _headers(extra = {}, includeWorkspace = true) {
        const authorization = await aiAuthService.authorizationHeader();
        const workspaceId = includeWorkspace ? storageWorkspaceId() : null;
        return {
            Authorization: authorization,
            'X-App-Id': config.ai.appId,
            ...(workspaceId ? { 'X-Workspace-Id': workspaceId } : {}),
            ...extra,
        };
    }

    /**
     * Optional workspace scope. PocketZap normally uses the personal credit
     * account, so this is only sent when an explicit workspace was saved.
     */
    get workspaceId() {
        return storageWorkspaceId();
    }

    /**
     * Authenticated JSON request with one retry after an expired token.
     * @param {string} path
     * @param {Object} [options]
     * @returns {Promise<Object>}
     */
    async request(path, { method = 'GET', body = null, signal = null, timeout = config.ai.requestTimeoutMs, workspace = true } = {}) {
        const run = async (retry) => {
            const { signal: requestSignal, cleanup } = timeoutSignal(timeout, signal);
            try {
                const response = await fetch(`${this.baseUrl}${path}`, {
                    method,
                    headers: await this._headers(body ? { 'Content-Type': 'application/json' } : {}, workspace),
                    body: body ? JSON.stringify(body) : undefined,
                    signal: requestSignal,
                });
                if (response.status === 401 && !retry) {
                    aiAuthService.clearAccessToken();
                    return run(true);
                }
                if (!response.ok) throw await toAiError(response);
                if (response.status === 204) return null;
                return await response.json();
            } finally {
                cleanup();
            }
        };
        return run(false);
    }

    /**
     * Stream one chat completion.
     *
     * @param {Object} options
     * @param {Array} options.messages - Chat history
     * @param {string} [options.lang] - 'lo' | 'th' | 'en'
     * @param {string} [options.model]
     * @param {string} [options.context]
     * @param {string[]} [options.toolNames]
     * @param {boolean} [options.zeroRetention=true]
     * @param {Function} [options.onDelta] - (text)
     * @param {Function} [options.onToolCall] - ({id, name, arguments})
     * @param {Function} [options.onUsage] - (usage)
     * @param {Function} [options.onSession] - (sessionId)
     * @param {AbortSignal} [options.signal]
     * @returns {Promise<{text: string, toolCalls: Array, usage: Object|null, sessionId: string|null}>}
     */
    async chat({
        messages,
        lang = 'en',
        model = null,
        context = null,
        toolNames = null,
        zeroRetention = true,
        saveSession = false,
        title = null,
        sessionId = null,
        onDelta = null,
        onToolCall = null,
        onUsage = null,
        onSession = null,
        signal = null,
        _retry = false,
    } = {}) {
        const payload = {
            messages,
            lang,
            zeroRetention,
            saveSession,
            ...(model ? { model } : {}),
            ...(context ? { context } : {}),
            ...(toolNames?.length ? { toolNames } : {}),
            ...(title ? { title } : {}),
            ...(sessionId ? { sessionId } : {}),
        };

        const response = await fetch(`${this.baseUrl}/v1/ai/chat`, {
            method: 'POST',
            headers: await this._headers({
                'Content-Type': 'application/json',
                Accept: 'text/event-stream',
            }),
            body: JSON.stringify(payload),
            signal,
        });

        if (!response.ok) {
            if (response.status === 401 && !_retry) {
                aiAuthService.clearAccessToken();
                return this.chat({
                    messages,
                    lang,
                    model,
                    context,
                    toolNames,
                    zeroRetention,
                    saveSession,
                    title,
                    sessionId,
                    onDelta,
                    onToolCall,
                    onUsage,
                    onSession,
                    signal,
                    _retry: true,
                });
            }
            throw await toAiError(response);
        }
        if (!response.body) throw new AiError('AI stream unavailable', { status: 502 });

        const parser = createSseParser();
        const result = { text: '', toolCalls: [], usage: null, sessionId: null };
        const reader = response.body.getReader();
        const decoder = new TextDecoder();

        const handle = (event) => {
            let data;
            try {
                data = event.data ? JSON.parse(event.data) : {};
            } catch {
                data = { raw: event.data };
            }

            if (event.event === 'delta') {
                const text = String(data.text ?? '');
                result.text += text;
                onDelta?.(text);
            } else if (event.event === 'tool_call') {
                const call = {
                    id: String(data.id ?? ''),
                    name: String(data.name ?? ''),
                    arguments: String(data.arguments ?? ''),
                };
                result.toolCalls.push(call);
                onToolCall?.(call);
            } else if (event.event === 'usage') {
                result.usage = data;
                onUsage?.(data);
            } else if (event.event === 'session') {
                result.sessionId = data.sessionId || null;
                onSession?.(result.sessionId);
            } else if (event.event === 'error') {
                throw new AiError(data.message || 'AI chat failed', {
                    status: 502,
                    code: data.code || 'provider_error',
                });
            }
        };

        try {
            while (true) {
                const { value, done } = await reader.read();
                if (done) break;
                for (const event of parser.feed(decoder.decode(value, { stream: true }))) handle(event);
            }
            for (const event of parser.flush()) handle(event);
        } finally {
            reader.releaseLock();
        }

        return result;
    }

    /** Current credit balance and recent ledger entries. */
    async getBalance() {
        return normalizeBalance(await this.request('/v1/credits/balance'));
    }

    /** Fetch the balance and publish it to the store for UI subscribers. */
    async refreshBalance() {
        const data = await this.getBalance();
        store.set('ai', { ...data, updatedAt: Date.now() });
        return data;
    }

    /** Credit packs and regional prices. */
    async getPacks() {
        return normalizePacks(await this.request('/v1/billing/packs'));
    }

    /** Claimable gifts for this user/app. */
    async getGifts() {
        return normalizeGifts(await this.request('/v1/billing/gifts'));
    }

    /** Claim a gift; the service credits the personal account exactly once. */
    async claimGift(giftId) {
        const raw = await this.request(`/v1/billing/gifts/${encodeURIComponent(giftId)}/claim`, {
            method: 'POST',
        });
        const data = unwrapPlatformEnvelope(raw) || {};
        const result = {
            gift: normalizeGift(data.gift),
            claim: normalizeGiftClaim(data.claim),
            applied: Boolean(data.applied),
            scope: data.scope ?? null,
            balanceUnits:
                data.balanceUnits !== undefined ? asText(data.balanceUnits, '0') : undefined,
        };
        if (result.balanceUnits === undefined) {
            try {
                result.balanceUnits = (await this.getBalance()).balanceUnits;
            } catch {
                /* balance refresh is best effort */
            }
        }
        return result;
    }

    /** Available models for the authenticated plan. */
    getModels() {
        return this.request('/v1/models');
    }

    /** Create a Lightning top-up checkout and return its invoice details. */
    async createLightningTopup({ packId = null } = {}) {
        const raw = await this.request('/v1/billing/checkout', {
            method: 'POST',
            body: {
                rail: 'bitos_pay',
                currency: 'SAT',
                idempotencyKey: idempotencyKey(),
                ...(packId ? { packId } : {}),
            },
        });
        return normalizeCheckout(raw);
    }

    /** Poll one invoice status. */
    async getOrder(orderId, { signal = null } = {}) {
        const raw = await this.request(`/v1/billing/invoices/${encodeURIComponent(orderId)}`, {
            signal,
        });
        const invoice = unwrapPlatformEnvelope(raw) || {};
        return { order: normalizeOrderFromInvoice(invoice) };
    }

    /**
     * Poll an invoice until it reaches a terminal state. Resolves with the
     * final status. Keeps the historical `streamOrder` contract for callers.
     * @param {string} orderId
     * @param {Object} [options]
     * @param {Function} [options.onStatus] - (status, payload)
     * @param {AbortSignal} [options.signal]
     * @param {number} [options.intervalMs]
     * @returns {Promise<string>}
     */
    async streamOrder(orderId, { onStatus = null, signal = null, intervalMs = 3000 } = {}) {
        const wait = (ms) =>
            new Promise((resolve, reject) => {
                if (signal?.aborted) {
                    reject(abortError());
                    return;
                }
                const onAbort = () => {
                    clearTimeout(timer);
                    reject(abortError());
                };
                const timer = setTimeout(() => {
                    signal?.removeEventListener('abort', onAbort);
                    resolve();
                }, ms);
                signal?.addEventListener('abort', onAbort, { once: true });
            });

        let status = 'pending';
        while (true) {
            if (signal?.aborted) throw abortError();
            const { order } = await this.getOrder(orderId, { signal });
            status = order.status || 'pending';
            onStatus?.(status, order);
            if (['paid', 'expired', 'failed'].includes(status)) return status;
            await wait(intervalMs);
        }
    }

    /**
     * OpenAI-compatible base URL for external CLI tools. Keys are scoped to a
     * workspace on the Bitdigo Platform gateway.
     */
    apiKeyBaseUrl() {
        return this.baseUrl.endsWith('/v1') ? this.baseUrl : `${this.baseUrl}/v1`;
    }

    /** Resolve (or create) the workspace that owns PocketZap API keys. */
    async ensureWorkspaceId() {
        const existing = storageWorkspaceId();
        if (existing) return existing;
        if (!this._workspacePending) {
            this._workspacePending = (async () => {
                const listRaw = await this.request('/v1/workspaces', { workspace: false });
                const list = unwrapPlatformEnvelope(listRaw);
                const workspaces = Array.isArray(list)
                    ? list
                    : Array.isArray(list?.workspaces)
                    ? list.workspaces
                    : [];
                const owned = workspaces.filter(
                    (workspace) => !workspace?.role || workspace.role === 'owner'
                );
                let chosen =
                    owned.find((workspace) => String(workspace.slug || '').startsWith('personal-')) ||
                    owned[0];
                if (!chosen) {
                    const createdRaw = await this.request('/v1/workspaces', {
                        method: 'POST',
                        body: { name: 'Personal' },
                        workspace: false,
                    });
                    chosen = unwrapPlatformEnvelope(createdRaw);
                }
                const id = chosen?.id;
                if (!id) throw new AiError('AI service returned no workspace', { status: 502 });
                storageService.setLocal(config.storage.keys.AI_WORKSPACE_ID, id);
                return id;
            })().finally(() => {
                this._workspacePending = null;
            });
        }
        return this._workspacePending;
    }

    async listApiKeys() {
        await this.ensureWorkspaceId();
        const raw = await this.request('/v1/keys');
        const data = unwrapPlatformEnvelope(raw);
        const list = Array.isArray(data) ? data : Array.isArray(data?.keys) ? data.keys : [];
        return {
            keys: list.map(normalizeApiKey),
            availableApps: Array.isArray(data?.availableApps)
                ? data.availableApps
                : [{ id: config.ai.appId, name: 'PocketZap' }],
        };
    }

    async createApiKey(input) {
        const { name, expiresInDays = null } = input || {};
        await this.ensureWorkspaceId();
        const days = Number(expiresInDays);
        const expiresAt =
            Number.isFinite(days) && days > 0
                ? new Date(Date.now() + days * 86_400_000).toISOString()
                : null;
        const raw = await this.request('/v1/keys', {
            method: 'POST',
            body: {
                name: String(name || '').trim(),
                scopes: ['ai:read', 'ai:agents'],
                env: 'live',
                ...(expiresAt ? { expiresAt } : {}),
            },
        });
        const data = unwrapPlatformEnvelope(raw) || {};
        const apiKey = asText(data.key);
        return { key: normalizeApiKey(data), apiKey };
    }

    async revokeApiKey(id) {
        await this.ensureWorkspaceId();
        const raw = await this.request(`/v1/keys/${encodeURIComponent(id)}`, {
            method: 'DELETE',
        });
        return unwrapPlatformEnvelope(raw);
    }
}

export const aiService = new AiService();

export default aiService;
