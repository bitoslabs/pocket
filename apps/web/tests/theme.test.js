import test from 'node:test';
import assert from 'node:assert/strict';

import {
  DEFAULT_FONT,
  FONT_PRESETS,
  apply,
  getFont,
  initTheme,
  normalizeFont,
  setFont,
} from '../js/core/theme.js';

function installMockDom() {
  const storage = new Map();
  globalThis.localStorage = {
    getItem: (k) => (storage.has(k) ? storage.get(k) : null),
    setItem: (k, v) => storage.set(k, String(v)),
    removeItem: (k) => storage.delete(k),
    clear: () => storage.clear(),
  };

  const attrs = new Map();
  const props = new Map();
  globalThis.document = {
    documentElement: {
      setAttribute: (k, v) => attrs.set(k, String(v)),
      removeAttribute: (k) => attrs.delete(k),
      getAttribute: (k) => attrs.get(k) ?? null,
      style: {
        setProperty: (k, v) => props.set(k, String(v)),
      },
    },
    getElementById: () => null,
    querySelector: () => null,
  };

  return { storage, attrs, props };
}

test('FONT_PRESETS includes default, Chanthavong, Kom, Pixelify Sans and Rainy Hearts', () => {
  assert.deepEqual(
    FONT_PRESETS.map((f) => f.id),
    ['default', 'chanthavong', 'kom', 'pixelify', 'rainy-hearts']
  );
});

test('normalizeFont resolves presets, aliases and unknown values', () => {
  assert.equal(normalizeFont('chanthavong'), 'chanthavong');
  assert.equal(normalizeFont('Kom'), 'kom');
  assert.equal(normalizeFont('Pixelify Sans'), 'pixelify');
  assert.equal(normalizeFont('pixelify-sans'), 'pixelify');
  assert.equal(normalizeFont('Rainy Hearts'), 'rainy-hearts');
  assert.equal(normalizeFont('rainyhearts'), 'rainy-hearts');
  assert.equal(normalizeFont('unknown-font'), DEFAULT_FONT);
  assert.equal(normalizeFont(''), DEFAULT_FONT);
  assert.equal(normalizeFont(null), DEFAULT_FONT);
});

test('setFont updates data-font on <html> and persists to localStorage', () => {
  const { storage, attrs } = installMockDom();

  setFont('kom');
  assert.equal(getFont(), 'kom');
  assert.equal(attrs.get('data-font'), 'kom');
  assert.equal(JSON.parse(storage.get('app_font')), 'kom');

  setFont('rainy-hearts');
  assert.equal(getFont(), 'rainy-hearts');
  assert.equal(attrs.get('data-font'), 'rainy-hearts');

  // Default clears data-font so script-aware CSS rules apply naturally
  setFont('default');
  assert.equal(getFont(), 'default');
  assert.equal(attrs.has('data-font'), false);
});

test('initTheme restores saved font preference', () => {
  const { storage, attrs } = installMockDom();
  storage.set('app_font', JSON.stringify('pixelify'));

  initTheme();
  assert.equal(getFont(), 'pixelify');
  assert.equal(attrs.get('data-font'), 'pixelify');

  apply('dark', '#8B5CF6', 'default');
});
