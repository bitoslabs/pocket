import test from 'node:test';
import assert from 'node:assert/strict';

import {
  AiError,
  buildUserContent,
  createSseParser,
  normalizeApiKey,
  normalizeBalance,
  normalizeCheckout,
  normalizeGifts,
  normalizePacks,
  parseSseBlock,
  toAiError,
} from '../js/services/ai-service.js';

test('parseSseBlock reads event and multi-line data', () => {
  const event = parseSseBlock('event: delta\ndata: {"text":"hi"}\ndata: tail');
  assert.deepEqual(event, { event: 'delta', data: '{"text":"hi"}\ntail' });
});

test('parseSseBlock ignores comments and blank data', () => {
  assert.equal(parseSseBlock(': ping'), null);
  assert.deepEqual(parseSseBlock('data: hello'), { event: 'message', data: 'hello' });
});

test('createSseParser handles events split across arbitrary chunks', () => {
  const parser = createSseParser();
  const seen = [];

  seen.push(...parser.feed('event: delta\ndata: {"te'));
  seen.push(...parser.feed('xt":"Hel'));
  seen.push(...parser.feed('lo"}\n\nevent: done\ndata: {"ok":true}\n\n'));

  assert.deepEqual(
    seen.map((event) => [event.event, JSON.parse(event.data)]),
    [
      ['delta', { text: 'Hello' }],
      ['done', { ok: true }],
    ]
  );
});

test('createSseParser accepts CRLF and flushes a final block', () => {
  const parser = createSseParser();
  const events = parser.feed('event: usage\r\ndata: {"costUnits":"2"}\r\n\r\n');
  assert.equal(events.length, 1);

  const tail = parser.feed('event: error\ndata: {"code":"x"}');
  assert.deepEqual(tail, []);
  assert.deepEqual(parser.flush(), [{ event: 'error', data: '{"code":"x"}' }]);
});

test('toAiError keeps the service error body and payment state', async () => {
  const response = {
    status: 402,
    json: async () => ({
      error: {
        code: 'payment_required',
        message: 'Insufficient credits',
        details: { balanceUnits: '0' },
      },
      requestId: 'req-1',
    }),
  };

  const error = await toAiError(response);
  assert.ok(error instanceof AiError);
  assert.equal(error.status, 402);
  assert.equal(error.code, 'payment_required');
  assert.equal(error.requestId, 'req-1');
  assert.equal(error.isPaymentRequired, true);
  assert.equal(error.details.balanceUnits, '0');
});

test('buildUserContent keeps text-only messages as strings', () => {
  assert.equal(buildUserContent('  hello  ', null), 'hello');
});

test('buildUserContent emits OpenAI-compatible image parts', () => {
  const content = buildUserContent('What is this?', 'data:image/jpeg;base64,abc');
  assert.deepEqual(content, [
    { type: 'text', text: 'What is this?' },
    { type: 'image_url', image_url: { url: 'data:image/jpeg;base64,abc' } },
  ]);
});

test('buildUserContent supports image-only messages', () => {
  const content = buildUserContent('', 'data:image/png;base64,abc');
  assert.deepEqual(content, [
    { type: 'image_url', image_url: { url: 'data:image/png;base64,abc' } },
  ]);
});

test('normalizeBalance unwraps the credits balance envelope', () => {
  const balance = normalizeBalance({
    status: 'success',
    data: { available: 1250, reserved: 25, walletId: 'w1' },
  });
  assert.equal(balance.balanceUnits, '1250');
  assert.equal(balance.accountId, 'w1');
  assert.equal(balance.available, 1250);
});

test('normalizePacks converts numeric credits and prices to strings', () => {
  const data = normalizePacks({
    status: 'success',
    data: [
      {
        id: 'starter-pack',
        label: '2,500 credits',
        credits: 2500,
        prices: { SAT: 30000, USD: 1900 },
      },
    ],
  });
  assert.deepEqual(data.packs, [
    {
      id: 'starter-pack',
      label: '2,500 credits',
      credits: '2500',
      prices: { SAT: '30000', USD: '1900' },
    },
  ]);
});

test('normalizeGifts maps gift campaigns and claims to legacy fields', () => {
  const data = normalizeGifts({
    status: 'success',
    data: {
      gifts: [
        {
          id: 'g1',
          title: 'Welcome',
          description: 'Starter credits',
          credits: 500,
          targetType: 'app',
          targetAppId: 'pocketzap',
          claimsCount: 2,
          maxClaims: 10,
          startsAt: '2026-01-01T00:00:00Z',
        },
      ],
      claimed: [{ claim: { id: 'c1', giftId: 'g1', credits: 500 } }],
    },
  });
  assert.equal(data.gifts[0].amountUnits, '500');
  assert.equal(data.gifts[0].message, 'Starter credits');
  assert.equal(data.gifts[0].audience, 'app');
  assert.equal(data.gifts[0].claimedCount, 2);
  assert.equal(data.gifts[0].remainingClaims, 8);
  assert.equal(data.gifts[0].claimable, true);
  assert.equal(data.claimed[0].amountUnits, '500');
});

test('normalizeCheckout maps invoice and session to a pending order', () => {
  const checkout = normalizeCheckout({
    status: 'success',
    data: {
      invoice: {
        id: 'inv-1',
        paymentRail: 'bitos_pay',
        provider: 'blink',
        currency: 'SAT',
        amountMinor: 30000,
        creditsToGrant: 2500,
        status: 'pending',
        createdAt: '2026-01-01T00:00:00Z',
      },
      session: {
        sessionId: 'sess-1',
        rail: 'bitos_pay',
        provider: 'blink',
        status: 'pending',
        qrString: 'lnbc1example',
        paymentUrl: 'lightning:lnbc1example',
      },
    },
  });
  assert.equal(checkout.order.id, 'inv-1');
  assert.equal(checkout.order.status, 'pending');
  assert.equal(checkout.order.creditsToGrant, '2500');
  assert.equal(checkout.invoice, 'lnbc1example');
  assert.equal(checkout.provider, 'blink');
});

test('normalizeApiKey supplies appName and string fields', () => {
  const key = normalizeApiKey({
    id: 'key_1',
    name: 'laptop',
    appId: 'pocketzap',
    prefix: 'bdg_live_abcd',
    createdAt: '2026-01-01T00:00:00Z',
  });
  assert.equal(key.appName, 'PocketZap');
  assert.equal(key.lastUsedAt, null);
  assert.equal(key.expiresAt, null);
});
