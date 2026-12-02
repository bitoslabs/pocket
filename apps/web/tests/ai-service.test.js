import test from 'node:test';
import assert from 'node:assert/strict';

import {
  AiError,
  buildUserContent,
  createSseParser,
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
