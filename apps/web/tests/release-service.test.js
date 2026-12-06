import test from 'node:test';
import assert from 'node:assert/strict';
import { detectPlatform, formatBytes, parseRelease } from '../js/services/release-service.js';

test('detectPlatform identifies mobile and desktop OSes', () => {
  assert.equal(detectPlatform('Mozilla/5.0 (Linux; Android 14; Pixel 8)', 'Linux armv8l'), 'android');
  assert.equal(detectPlatform('Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)', 'MacIntel'), 'macos');
  assert.equal(detectPlatform('Mozilla/5.0 (Windows NT 10.0; Win64; x64)', 'Win32'), 'windows');
  assert.equal(detectPlatform('Mozilla/5.0 (X11; Linux x86_64)', 'Linux x86_64'), 'linux');
  assert.equal(detectPlatform('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)', 'iPhone'), 'ios');
});

test('formatBytes formats human-readable asset sizes', () => {
  assert.equal(formatBytes(0), '');
  assert.equal(formatBytes(512), '512 B');
  assert.equal(formatBytes(1536), '1.5 KB');
  assert.equal(formatBytes(14_800_000), '14 MB');
});

test('parseRelease maps GitHub Release assets to platform entries', () => {
  const rel = parseRelease({
    tag_name: 'v1.2.3',
    html_url: 'https://github.com/bitoslabs/pocket/releases/tag/v1.2.3',
    assets: [
      { name: 'PocketZap-1.2.3-android.apk', size: 15_000_000, browser_download_url: 'https://example.com/app.apk' },
      { name: 'PocketZap-1.2.3-macos-arm64.dmg', size: 12_000_000, browser_download_url: 'https://example.com/app.dmg' },
      { name: 'PocketZap-1.2.3-macos-arm64.zip', size: 11_000_000, browser_download_url: 'https://example.com/app-mac.zip' },
      { name: 'PocketZap-1.2.3-windows-x86_64.zip', size: 10_000_000, browser_download_url: 'https://example.com/app-win.zip' },
      { name: 'PocketZap-1.2.3-linux-amd64.deb', size: 9_000_000, browser_download_url: 'https://example.com/app.deb' },
      { name: 'PocketZap-1.2.3-linux-x86_64.tar.gz', size: 8_500_000, browser_download_url: 'https://example.com/app.tar.gz' },
      { name: 'SHA256SUMS.txt', size: 512, browser_download_url: 'https://example.com/SHA256SUMS.txt' },
    ],
  });

  assert.equal(rel.live, true);
  assert.equal(rel.version, '1.2.3');
  assert.equal(rel.platforms.android.primary.url, 'https://example.com/app.apk');
  assert.equal(rel.platforms.macos.primary.url, 'https://example.com/app.dmg');
  assert.equal(rel.platforms.macos.secondary.url, 'https://example.com/app-mac.zip');
  assert.equal(rel.platforms.windows.primary.url, 'https://example.com/app-win.zip');
  assert.equal(rel.platforms.linux.primary.url, 'https://example.com/app.deb');
  assert.equal(rel.platforms.linux.secondary.url, 'https://example.com/app.tar.gz');
  assert.equal(rel.checksums.url, 'https://example.com/SHA256SUMS.txt');
});
