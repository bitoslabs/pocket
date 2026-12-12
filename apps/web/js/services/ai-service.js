/**
 * AI Service — bdgo-ai-service transport.
 *
 * JSON requests and the POST/SSE chat stream live here. The browser
 * `EventSource` API cannot send an Authorization header or a POST body, so the
 * stream is read manually from `response.body`.
 *
 * @module services/ai-service
 */

import { config } from '../config.js';
import { store } from '../core/state.js';
import { aiAuthService } from './ai-auth-service.js';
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
        return this.status === 402 || this.code === 'payment_required';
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
    getBalance() {
        return this.request('/v1/billing/balance');
    }

    /** Fetch the balance and publish it to the store for UI subscribers. */
    async refreshBalance() {
        const data = await this.getBalance();
        store.set('ai', { ...data, updatedAt: Date.now() });
        return data;
    }

    /** Credit packs and FX rates. */
    getPacks() {
        return this.request('/v1/billing/packs');
    }

    /** Claimable gifts for this user/app. */
    getGifts() {
        return this.request('/v1/billing/gifts');
    }

    /** Claim a gift; the service credits the personal account exactly once. */
    claimGift(giftId) {
        return this.request(`/v1/billing/gifts/${encodeURIComponent(giftId)}/claim`, {
            method: 'POST',
        });
    }

    /** Available models and per-token credit rates. */
    getModels() {
        return this.request('/v1/ai/models');
    }

    /** Create a Lightning top-up invoice. */
    createLightningTopup({ packId = null, amountSats = null } = {}) {
        return this.request('/v1/billing/topup/lightning', {
            method: 'POST',
            body: {
                ...(packId ? { packId } : {}),
                ...(amountSats ? { amountSats: String(amountSats) } : {}),
            },
        });
    }

    /** Poll one payment order. */
    getOrder(orderId) {
        return this.request(`/v1/billing/orders/${encodeURIComponent(orderId)}`);
    }

    /**
     * Follow a payment order's SSE status stream until it reaches a terminal
     * state. Resolves with the final status.
     * @param {string} orderId
     * @param {Object} [options]
     * @param {Function} [options.onStatus] - (status, payload)
     * @param {AbortSignal} [options.signal]
     * @returns {Promise<string>}
     */
    async streamOrder(orderId, { onStatus = null, signal = null, _retry = false } = {}) {
        const response = await fetch(
            `${this.baseUrl}/v1/billing/orders/${encodeURIComponent(orderId)}/stream`,
            { headers: await this._headers({ Accept: 'text/event-stream' }), signal }
        );
        if (!response.ok) {
            if (response.status === 401 && !_retry) {
                aiAuthService.clearAccessToken();
                return this.streamOrder(orderId, { onStatus, signal, _retry: true });
            }
            throw await toAiError(response);
        }
        if (!response.body) throw new AiError('Order stream unavailable', { status: 502 });

        const parser = createSseParser();
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let status = 'pending';

        const handle = (event) => {
            let data;
            try {
                data = JSON.parse(event.data);
            } catch {
                return null;
            }
            if (event.event === 'status') {
                status = data.status || status;
                onStatus?.(status, data);
                return ['paid', 'expired', 'failed'].includes(status) ? status : null;
            }
            return null;
        };

        try {
            while (true) {
                const { value, done } = await reader.read();
                if (done) break;
                const events = parser.feed(decoder.decode(value, { stream: true }));
                for (const event of events) {
                    if (handle(event)) return status;
                }
            }
            for (const event of parser.flush()) {
                if (handle(event)) return status;
            }
        } finally {
            reader.releaseLock();
        }
        return status;
    }

    /**
     * Personal API keys (`bdgo_sk_...`) for external CLI tools. Key management
     * is personal-scope: never send X-Workspace-Id here.
     */
    apiKeyBaseUrl() {
        return this.baseUrl.endsWith('/v1') ? this.baseUrl : `${this.baseUrl}/v1`;
    }

    listApiKeys() {
        return this.request('/v1/api-keys', { workspace: false });
    }

    createApiKey(input) {
        return this.request('/v1/api-keys', { method: 'POST', body: input, workspace: false });
    }

    revokeApiKey(id) {
        return this.request(`/v1/api-keys/${encodeURIComponent(id)}`, {
            method: 'DELETE',
            workspace: false,
        });
    }
}

export const aiService = new AiService();

export default aiService;
