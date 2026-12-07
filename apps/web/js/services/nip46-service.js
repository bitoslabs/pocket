/**
 * NIP-46 remote signer service.
 *
 * A disposable client key talks NIP-44-encrypted JSON-RPC to a remote signer
 * over kind 24133 events. The user's key never reaches this app. Supports both
 * a `bunker://` token and the client-initiated `nostrconnect://` QR flow.
 *
 * The protocol itself is delegated to the canonical `BunkerSigner` from
 * nostr-tools (vendored in `vendor/nostr-nip46.js`) so the web client follows
 * the same connection/`switch_relays`/callback behaviour as the native apps
 * and other working web clients.
 *
 * @module services/nip46-service
 */

import { config } from '../config.js';
import { bytesToHex, hexToBytes } from '../utils/hex.js';
import { storageService } from './storage-service.js';
import {
    BunkerSigner,
    createNostrConnectURI,
    parseBunkerInput,
} from '../vendor/nostr-nip46.js';

const CONNECT_TIMEOUT = 120000;
const REQUEST_TIMEOUT = 30000;
const QR_TIMEOUT = 180000;

// Dedicated NIP-46 relay used by the reference web clients (nostr-login,
// window.nostr.js). General-purpose relays may drop ephemeral kind 24133 events.
const DEDICATED_NIP46_RELAYS = ['wss://relay.nsec.app'];

const randomHex = (bytes = 16) => {
    const data = new Uint8Array(bytes);
    crypto.getRandomValues(data);
    return Array.from(data, (b) => b.toString(16).padStart(2, '0')).join('');
};

const isHexPubkey = (value) => typeof value === 'string' && /^[0-9a-f]{64}$/i.test(value);

const normalizeRelays = (relays) => {
    const out = [];
    for (const raw of relays || []) {
        try {
            const url = new URL(String(raw).trim());
            if (url.protocol !== 'wss:' && url.protocol !== 'ws:') continue;
            let normalized = url.toString();
            if (url.pathname === '/' && !url.search && !url.hash) {
                normalized = normalized.replace(/\/$/, '');
            }
            if (!out.includes(normalized)) out.push(normalized);
        } catch {
            // Ignore malformed relay entries.
        }
    }
    return out;
};

const abortError = () => new DOMException('Connection cancelled', 'AbortError');

class Nip46Service {
    constructor() {
        this._signer = null;
        this._clientSecret = null;
        this._bunker = null;
        this._userPubkey = null;
    }

    isConnected() {
        return Boolean(this._signer && this._userPubkey && this._bunker);
    }

    hasStoredConnection() {
        return Boolean(storageService.getLocal(config.storage.keys.NIP46));
    }

    getPublicKey() {
        return this._userPubkey;
    }

    _tools() {
        const tools = typeof window !== 'undefined' ? window.NostrTools : null;
        if (!tools?.generateSecretKey || !tools.getPublicKey) {
            throw new Error('Crypto library is not loaded. Refresh and try again.');
        }
        return tools;
    }

    _metadata() {
        const origin = typeof window !== 'undefined' ? window.location.origin : '';
        return {
            name: 'PocketZap',
            url: origin,
            image: origin ? `${origin}/assets/icons/icon-192.png` : '',
        };
    }

    async _raceAbort(promise, signal, timeoutMs) {
        return new Promise((resolve, reject) => {
            let timer = null;
            const onAbort = () => {
                cleanup();
                reject(abortError());
            };
            const cleanup = () => {
                if (timer) clearTimeout(timer);
                timer = null;
                signal?.removeEventListener('abort', onAbort);
            };
            if (signal?.aborted) {
                reject(abortError());
                return;
            }
            signal?.addEventListener('abort', onAbort, { once: true });
            if (timeoutMs) timer = setTimeout(onAbort, timeoutMs);
            promise.then(
                (value) => {
                    cleanup();
                    resolve(value);
                },
                (error) => {
                    cleanup();
                    reject(error);
                }
            );
        });
    }

    _timeoutSignal(signal, timeoutMs) {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), timeoutMs);
        const onAbort = () => controller.abort();
        if (signal) {
            if (signal.aborted) controller.abort();
            else signal.addEventListener('abort', onAbort, { once: true });
        }
        return {
            signal: controller.signal,
            dispose: () => {
                clearTimeout(timer);
                signal?.removeEventListener('abort', onAbort);
            },
        };
    }

    _setConnected(signer, { clientSecretHex, bunker, userPubkey }) {
        this._signer = signer;
        this._clientSecret = clientSecretHex;
        this._bunker = {
            pubkey: bunker.pubkey,
            relays: normalizeRelays(bunker.relays),
            secret: bunker.secret ?? null,
        };
        this._userPubkey = userPubkey;
        this._storeConnection();
    }

    /**
     * Client-initiated login: show a `nostrconnect://` URI, wait for a signer
     * app to approve it, then fetch the remote user pubkey.
     */
    async connectNostrConnect({ relays, onUri, signal, onAuth } = {}) {
        const tools = this._tools();
        const urls = normalizeRelays([...(relays || []), ...DEDICATED_NIP46_RELAYS]);
        if (!urls.length) {
            throw new Error('No relay is available for the signer connection.');
        }

        const clientSecret = tools.generateSecretKey();
        const clientPubkey = tools.getPublicKey(clientSecret);
        const secret = randomHex(16);
        const meta = this._metadata();
        const uri = createNostrConnectURI({
            clientPubkey,
            relays: urls,
            secret,
            name: meta.name,
            url: meta.url,
            image: meta.image,
        });

        onUri?.(uri);
        console.info('[NIP-46] QR ready; listening on', urls);

        let signer = null;
        let kept = false;
        const connection = this._timeoutSignal(signal, QR_TIMEOUT);
        const connectPromise = BunkerSigner.fromURI(
            clientSecret,
            uri,
            { onauth: onAuth },
            connection.signal
        );
        try {
            signer = await this._raceAbort(connectPromise, signal);
            const userPubkey = String(
                await this._raceAbort(signer.getPublicKey(), signal, REQUEST_TIMEOUT)
            )
                .trim()
                .toLowerCase();
            if (!isHexPubkey(userPubkey)) {
                throw new Error('The remote signer returned an invalid public key.');
            }
            kept = true;
            this._setConnected(signer, {
                clientSecretHex: bytesToHex(clientSecret),
                bunker: signer.bp,
                userPubkey,
            });
            console.info('[NIP-46] Signer connected:', signer.bp.pubkey);
            return { userPubkey };
        } catch (error) {
            if (!kept) {
                void connectPromise.then((late) => late.close()).catch(() => {});
            }
            try {
                await signer?.close();
            } catch {
                // Ignore cleanup failures.
            }
            this._reset();
            if (signal?.aborted) throw abortError();
            if (connection.signal.aborted) {
                throw new Error('Timed out waiting for the signer app to scan the QR code.');
            }
            throw error;
        } finally {
            connection.dispose();
        }
    }

    /**
     * Bunker-initiated login with a `bunker://` URL or NIP-05 identifier.
     */
    async connectBunker(input, { onAuth, signal } = {}) {
        const trimmed = String(input || '').trim();
        if (!trimmed) {
            throw new Error('Enter a valid bunker:// URL or NIP-05 address.');
        }
        if (/^nostrconnect:\/\//i.test(trimmed)) {
            throw new Error(
                'nostrconnect:// links are for your signer app to scan or open — paste a bunker:// URL here instead.'
            );
        }
        const bunker = await parseBunkerInput(trimmed);
        if (!bunker) {
            throw new Error('Enter a valid bunker:// URL or NIP-05 address.');
        }
        if (!bunker.relays?.length) {
            throw new Error('That bunker URL has no relay. Add ?relay=wss://… and try again.');
        }

        const tools = this._tools();
        const clientSecret = tools.generateSecretKey();
        const signer = BunkerSigner.fromBunker(clientSecret, bunker, { onauth: onAuth });
        this._signer = signer;
        this._clientSecret = bytesToHex(clientSecret);
        this._bunker = {
            pubkey: bunker.pubkey,
            relays: normalizeRelays(bunker.relays),
            secret: bunker.secret ?? null,
        };

        try {
            await this._raceAbort(signer.connect(this._metadata()), signal, CONNECT_TIMEOUT);
            const userPubkey = String(
                await this._raceAbort(signer.getPublicKey(), signal, CONNECT_TIMEOUT)
            )
                .trim()
                .toLowerCase();
            if (!isHexPubkey(userPubkey)) {
                throw new Error('The remote signer returned an invalid public key.');
            }
            this._userPubkey = userPubkey;
            this._storeConnection();
            console.info('[NIP-46] Bunker connected:', bunker.pubkey);
            return { userPubkey };
        } catch (error) {
            try {
                await signer.close();
            } catch {
                // Ignore cleanup failures.
            }
            this._reset();
            if (signal?.aborted) throw abortError();
            if (error?.name === 'AbortError') {
                throw new Error('The remote signer did not respond in time.');
            }
            throw error;
        }
    }

    restoreFromStorage() {
        const connection = storageService.getLocal(config.storage.keys.NIP46);
        if (!connection?.bunker?.pubkey || !connection.clientSecretKey || !connection.userPubkey) {
            return null;
        }
        const relays = normalizeRelays(connection.bunker.relays);
        if (!relays.length || !isHexPubkey(connection.userPubkey)) return null;

        const bunker = {
            pubkey: connection.bunker.pubkey,
            relays,
            secret: connection.bunker.secret ?? null,
        };
        let signer;
        try {
            signer = BunkerSigner.fromBunker(hexToBytes(connection.clientSecretKey), bunker);
        } catch {
            return null;
        }
        this._signer = signer;
        this._clientSecret = String(connection.clientSecretKey);
        this._bunker = bunker;
        this._userPubkey = String(connection.userPubkey).toLowerCase();
        return { userPubkey: this._userPubkey };
    }

    async signEvent(event) {
        if (!this._signer) throw new Error('No remote signer is connected.');
        return this._raceAbort(this._signer.signEvent(event), null, REQUEST_TIMEOUT);
    }

    nip04Encrypt(pubkey, plaintext) {
        if (!this._signer) return Promise.reject(new Error('No remote signer is connected.'));
        return this._raceAbort(this._signer.nip04Encrypt(pubkey, plaintext), null, REQUEST_TIMEOUT);
    }

    nip04Decrypt(pubkey, ciphertext) {
        if (!this._signer) return Promise.reject(new Error('No remote signer is connected.'));
        return this._raceAbort(this._signer.nip04Decrypt(pubkey, ciphertext), null, REQUEST_TIMEOUT);
    }

    nip44Encrypt(pubkey, plaintext) {
        if (!this._signer) return Promise.reject(new Error('No remote signer is connected.'));
        return this._raceAbort(this._signer.nip44Encrypt(pubkey, plaintext), null, REQUEST_TIMEOUT);
    }

    nip44Decrypt(pubkey, ciphertext) {
        if (!this._signer) return Promise.reject(new Error('No remote signer is connected.'));
        return this._raceAbort(this._signer.nip44Decrypt(pubkey, ciphertext), null, REQUEST_TIMEOUT);
    }

    async ping() {
        if (!this._signer) throw new Error('No remote signer is connected.');
        await this._raceAbort(this._signer.ping(), null, REQUEST_TIMEOUT);
        return true;
    }

    async disconnect({ logout = false } = {}) {
        const signer = this._signer;
        if (signer && logout && this._userPubkey) {
            try {
                await this._raceAbort(signer.logout(), null, 5000);
            } catch {
                // Signer may be offline; still clear the local session.
            }
        }
        try {
            await signer?.close();
        } catch {
            // Ignore cleanup failures.
        }
        this.clearStoredConnection();
        this._reset();
    }

    clearStoredConnection() {
        storageService.removeLocal(config.storage.keys.NIP46);
    }

    _storeConnection() {
        storageService.setLocal(config.storage.keys.NIP46, {
            bunker: this._bunker,
            clientSecretKey: this._clientSecret,
            userPubkey: this._userPubkey,
        });
    }

    _reset() {
        this._signer = null;
        this._clientSecret = null;
        this._bunker = null;
        this._userPubkey = null;
    }
}

export const nip46Service = new Nip46Service();
export default nip46Service;
