/**
 * AI Authentication Service — Bitdigo Platform Nostr auth.
 *
 * Two auth modes are supported by the gateway:
 *   - challenge + signed kind:22242 event -> JWT pair (default for chat/SSE)
 *   - NIP-98 kind:27235 header for stateless calls
 *
 * Gateway responses use the `{ status, data }` envelope; this module unwraps it
 * so the rest of the app only sees the payload. The access token stays in
 * memory. Only the refresh token and its expiry are persisted; refresh happens
 * shortly before the access token expires.
 *
 * @module services/ai-auth-service
 */

import { config } from '../config.js';
import { authService } from './auth-service.js';
import { storageService } from './storage-service.js';

const KIND_AUTH = 22242;
const KIND_NIP98 = 27235;

/** Encode bytes as lowercase hex. */
export function bytesToHex(bytes) {
    return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

/**
 * SHA-256 of a string, as lowercase hex. Used for the NIP-98 payload tag.
 * @param {string} value
 * @returns {Promise<string>}
 */
export async function sha256Hex(value) {
    const data = new TextEncoder().encode(String(value ?? ''));
    const digest = await crypto.subtle.digest('SHA-256', data);
    return bytesToHex(new Uint8Array(digest));
}

/**
 * Build the exact NIP-98 event fields for a request. Signing is left to the
 * caller so this can be unit-tested without a signer.
 * @param {Object} options
 * @param {string} options.url - Exact full request URL
 * @param {string} options.method - HTTP method
 * @param {string} [options.payloadHash] - SHA-256 hex of the raw body
 * @param {number} [options.createdAt] - Unix seconds (defaults to now)
 * @returns {Object}
 */
export function buildNip98Event({ url, method, payloadHash = '', createdAt = null }) {
    const tags = [
        ['u', String(url)],
        ['method', String(method || 'GET').toUpperCase()],
    ];
    if (payloadHash) tags.push(['payload', payloadHash]);
    return {
        kind: KIND_NIP98,
        created_at: createdAt ?? Math.floor(Date.now() / 1000),
        tags,
        content: '',
    };
}

/** Base64 the signed NIP-98 event for the Authorization header. */
export function nip98Authorization(signedEvent) {
    return `Nostr ${btoa(JSON.stringify(signedEvent))}`;
}

/**
 * Unwrap the platform `{ status: "success", data: ... }` envelope.
 * Returns the input unchanged for legacy/flat payloads and error bodies.
 * @param {*} payload
 * @returns {*}
 */
export function unwrapPlatformEnvelope(payload) {
    if (payload && typeof payload === 'object' && payload.status === 'success' && 'data' in payload) {
        return payload.data;
    }
    return payload;
}

/**
 * Headers for auth calls. `X-App-Key` is only included when configured; the
 * service requires it for an explicit app id once REQUIRE_APP_KEYS is on.
 * @param {Object} [options]
 * @param {string} [options.appId]
 * @param {string} [options.appKey]
 * @param {boolean} [options.hasBody]
 * @returns {Object}
 */
export function aiAuthHeaders({
    appId = config.ai.appId,
    appKey = config.ai.appKey,
    hasBody = false,
} = {}) {
    const headers = { Accept: 'application/json', 'X-App-Id': appId };
    if (hasBody) headers['Content-Type'] = 'application/json';
    if (appKey) headers['X-App-Key'] = appKey;
    return headers;
}

class AiAuthService {
    constructor() {
        this._accessToken = null;
        this._accessExpiresAt = 0;
        this._refreshToken = null;
        this._refreshExpiresAt = 0;
        this._pending = null;
    }

    /** Whether an access token is currently held in memory. */
    hasSession() {
        return Boolean(this._accessToken) && Date.now() < this._accessExpiresAt;
    }

    /** Whether a non-expired refresh token is persisted. */
    hasStoredRefresh() {
        this._loadStoredRefresh();
        return Boolean(this._refreshToken) && Date.now() < this._refreshExpiresAt;
    }

    /**
     * Return a valid access token, refreshing or running the challenge login
     * when needed. Concurrent callers share one login promise.
     * @param {Object} [options]
     * @param {boolean} [options.force=false] - Ignore the current access token
     * @returns {Promise<string>}
     */
    async getAccessToken({ force = false } = {}) {
        if (!force && this.hasSession()) return this._accessToken;

        if (!this._pending) {
            this._pending = this._refreshOrLogin({ force })
                .finally(() => {
                    this._pending = null;
                });
        }
        return this._pending;
    }

    /**
     * Authorization header for a JSON API call.
     * @returns {Promise<string>}
     */
    async authorizationHeader() {
        const token = await this.getAccessToken();
        return `Bearer ${token}`;
    }

    /**
     * NIP-98 Authorization header for a stateless signed request.
     * The caller must send the exact `body` string that was hashed.
     * @param {Object} options
     * @param {string} options.path - Path beginning with `/`
     * @param {string} [options.method='POST']
     * @param {string} [options.body=''] - Exact raw request body
     * @returns {Promise<string>}
     */
    async nip98Header({ path, method = 'POST', body = '' }) {
        const base = String(config.ai.baseUrl || '').replace(/\/+$/, '');
        const url = `${base}${path}`;
        const payloadHash = body ? await sha256Hex(body) : '';
        const event = buildNip98Event({ url, method, payloadHash });
        const signed = await authService.signEvent(event);
        return nip98Authorization(signed);
    }

    /** Forget the in-memory access token but keep a usable refresh token. */
    clearAccessToken() {
        this._accessToken = null;
        this._accessExpiresAt = 0;
        this._pending = null;
    }

    /**
     * Revoke the refresh session server-side, then clear local credentials.
     * Best effort: local clear always runs, even when offline.
     */
    async logout() {
        this._loadStoredRefresh();
        const refreshToken = this._refreshToken;
        if (refreshToken) {
            try {
                await fetch(`${config.ai.baseUrl}/v1/auth/logout`, {
                    method: 'POST',
                    headers: aiAuthHeaders({ hasBody: true }),
                    body: JSON.stringify({ refreshToken }),
                    keepalive: true,
                });
            } catch {
                /* local sign-out still completes if the network call fails */
            }
        }
        this.clear();
    }

    /** Forget all in-memory and persisted AI credentials. */
    clear() {
        this._accessToken = null;
        this._accessExpiresAt = 0;
        this._refreshToken = null;
        this._refreshExpiresAt = 0;
        this._pending = null;
        storageService.removeLocal(config.storage.keys.AI_ACCESS_TOKEN);
        storageService.removeLocal(config.storage.keys.AI_REFRESH_TOKEN);
        storageService.removeLocal(config.storage.keys.AI_TOKEN_EXPIRY);
        storageService.removeLocal(config.storage.keys.AI_WORKSPACE_ID);
    }

    async _refreshOrLogin({ force = false } = {}) {
        this._loadStoredRefresh();

        if (this._refreshToken && Date.now() < this._refreshExpiresAt) {
            try {
                return await this._refresh();
            } catch (err) {
                console.warn('[AiAuth] Refresh failed, signing in again:', err.message);
                this.clear();
            }
        }

        return this._login();
    }

    _loadStoredRefresh() {
        if (this._refreshToken) return;
        const token = storageService.getLocal(config.storage.keys.AI_REFRESH_TOKEN);
        const expiry = Number(storageService.getLocal(config.storage.keys.AI_TOKEN_EXPIRY, 0)) || 0;
        if (!token || !expiry || Date.now() >= expiry) return;
        this._refreshToken = token;
        this._refreshExpiresAt = expiry;
    }

    async _refresh() {
        const response = await fetch(`${config.ai.baseUrl}/v1/auth/refresh`, {
            method: 'POST',
            headers: aiAuthHeaders({ hasBody: true }),
            body: JSON.stringify({ refreshToken: this._refreshToken }),
        });
        const data = await response.json().catch(() => ({}));
        const payload = unwrapPlatformEnvelope(data);
        const tokens = payload?.tokens ?? payload;
        if (!response.ok || !tokens?.accessToken) {
            throw new Error(data?.error?.message || 'AI session refresh failed');
        }
        return this._acceptTokens(tokens);
    }

    async _login() {
        const challengeRes = await fetch(`${config.ai.baseUrl}/v1/auth/challenge`, {
            method: 'POST',
            headers: aiAuthHeaders({ hasBody: true }),
            body: JSON.stringify({ appId: config.ai.appId }),
        });
        const challengeBody = await challengeRes.json().catch(() => ({}));
        const challenge = unwrapPlatformEnvelope(challengeBody);
        if (!challengeRes.ok || !challenge?.challenge) {
            throw new Error(challengeBody?.error?.message || 'Could not start AI sign-in');
        }

        const event = await authService.signEvent({
            kind: KIND_AUTH,
            created_at: Math.floor(Date.now() / 1000),
            tags: [
                ['challenge', challenge.challenge],
                ['domain', new URL(config.ai.baseUrl).host],
            ],
            content: 'Sign in to Bitdigo AI',
        });

        const verifyRes = await fetch(`${config.ai.baseUrl}/v1/auth/verify`, {
            method: 'POST',
            headers: aiAuthHeaders({ hasBody: true }),
            body: JSON.stringify({
                event,
                appId: config.ai.appId,
            }),
        });
        const verifyBody = await verifyRes.json().catch(() => ({}));
        const verified = unwrapPlatformEnvelope(verifyBody);
        const tokens = verified?.tokens ?? verified;
        if (!verifyRes.ok || !tokens?.accessToken) {
            throw new Error(verifyBody?.error?.message || 'AI sign-in failed');
        }
        return this._acceptTokens(tokens);
    }

    _acceptTokens(tokens) {
        const accessExpiresIn = Number(tokens?.accessExpiresIn) || 0;
        const refreshExpiresIn = Number(tokens?.refreshExpiresIn) || 0;
        if (!tokens?.accessToken) throw new Error('AI service returned no access token');

        this._accessToken = tokens.accessToken;
        this._accessExpiresAt =
            Date.now() + Math.max(0, accessExpiresIn * 1000 - config.ai.tokenRefreshSkewMs);

        if (tokens.refreshToken) {
            this._refreshToken = tokens.refreshToken;
            this._refreshExpiresAt = Date.now() + refreshExpiresIn * 1000;
            storageService.setLocal(config.storage.keys.AI_REFRESH_TOKEN, tokens.refreshToken);
            storageService.setLocal(config.storage.keys.AI_TOKEN_EXPIRY, this._refreshExpiresAt);
        }

        return this._accessToken;
    }
}

export const aiAuthService = new AiAuthService();

export default aiAuthService;
