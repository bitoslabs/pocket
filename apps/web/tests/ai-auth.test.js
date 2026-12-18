import test from 'node:test';
import assert from 'node:assert/strict';

import {
  aiAuthHeaders,
  buildNip98Event,
  bytesToHex,
  nip98Authorization,
  sha256Hex,
  unwrapPlatformEnvelope,
} from '../js/services/ai-auth-service.js';

test('aiAuthHeaders includes the app key only when configured', () => {
  assert.deepEqual(aiAuthHeaders({ appId: 'pocketzap', appKey: '', hasBody: true }), {
    Accept: 'application/json',
    'X-App-Id': 'pocketzap',
    'Content-Type': 'application/json',
  });
  assert.equal(
    aiAuthHeaders({ appId: 'pocketzap', appKey: 'secret' })['X-App-Key'],
    'secret'
  );
});

test('sha256Hex hashes UTF-8 text as lowercase hex', async () => {
  assert.equal(
    await sha256Hex(''),
    'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855'
  );
  assert.equal(
    await sha256Hex('abc'),
    'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad'
  );
});

test('bytesToHex pads every byte', () => {
  assert.equal(bytesToHex(new Uint8Array([0, 1, 15, 16, 255])), '00010f10ff');
});

test('buildNip98Event produces the signed-request tags in order', () => {
  const event = buildNip98Event({
    url: 'https://api.bitdigo.com/v1/ai/extract',
    method: 'post',
    payloadHash: 'deadbeef',
    createdAt: 1700000000,
  });

  assert.equal(event.kind, 27235);
  assert.equal(event.created_at, 1700000000);
  assert.equal(event.content, '');
  assert.deepEqual(event.tags, [
    ['u', 'https://api.bitdigo.com/v1/ai/extract'],
    ['method', 'POST'],
    ['payload', 'deadbeef'],
  ]);
});

test('unwrapPlatformEnvelope unwraps success envelopes and leaves errors alone', () => {
  assert.deepEqual(unwrapPlatformEnvelope({ status: 'success', data: { challenge: 'c' } }), {
    challenge: 'c',
  });
  assert.deepEqual(unwrapPlatformEnvelope({ status: 'error', error: { code: 'x' } }), {
    status: 'error',
    error: { code: 'x' },
  });
  assert.deepEqual(unwrapPlatformEnvelope({ challenge: 'c' }), { challenge: 'c' });
});

test('buildNip98Event omits payload for bodyless requests', () => {
  const event = buildNip98Event({ url: 'https://ai.test/v1/ai/models', method: 'GET' });
  assert.deepEqual(event.tags, [
    ['u', 'https://ai.test/v1/ai/models'],
    ['method', 'GET'],
  ]);
});

test('nip98Authorization base64-encodes the signed event', () => {
  const signed = { id: 'x', sig: 'y' };
  assert.equal(
    nip98Authorization(signed),
    `Nostr ${Buffer.from(JSON.stringify(signed)).toString('base64')}`
  );
});
