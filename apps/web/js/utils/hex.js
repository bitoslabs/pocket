/**
 * Hex helpers shared by the Nostr crypto paths.
 *
 * nostr-tools v2 returns secret keys as `Uint8Array` and expects bytes for
 * `getPublicKey` / `finalizeEvent`, while the app persists keys as hex strings.
 *
 * @module utils/hex
 */

/** Encode bytes as lowercase hex. */
export function bytesToHex(bytes) {
    return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
}

/** Decode a hex string into bytes. */
export function hexToBytes(hex) {
    const value = String(hex || '').trim();
    if (!/^[0-9a-f]+$/i.test(value) || value.length % 2 !== 0) {
        throw new Error('Invalid hex value');
    }
    const bytes = new Uint8Array(value.length / 2);
    for (let i = 0; i < bytes.length; i += 1) {
        bytes[i] = parseInt(value.slice(i * 2, i * 2 + 2), 16);
    }
    return bytes;
}
