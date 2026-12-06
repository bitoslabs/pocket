/**
 * Release Service - OS detection and latest GitHub Release asset resolver
 *
 * Fetches the latest public release from GitHub Releases and maps platform
 * installers (Android APK, macOS DMG/ZIP, Windows ZIP, Linux DEB/TAR.GZ,
 * and SHA256SUMS.txt), with graceful fallback when offline or before the
 * first release is published.
 *
 * @module services/release-service
 */

import { config } from '../config.js';

const REPO_SLUG = 'bitoslabs/pocket';
const RELEASES_URL = `${config.app.repository}/releases/latest`;
const ALL_RELEASES_URL = `${config.app.repository}/releases`;
const API_URL = `https://api.github.com/repos/${REPO_SLUG}/releases/latest`;

let _cache = null;
let _inflight = null;

/**
 * Detect the visitor's primary platform from userAgent / userAgentData.
 * @returns {'android' | 'macos' | 'windows' | 'linux' | 'ios' | 'web'}
 */
export function detectPlatform(uaInput = '', platformInput = '') {
  const ua = String(
    uaInput || (typeof navigator !== 'undefined' ? navigator.userAgent : '')
  ).toLowerCase();
  const plat = String(
    platformInput ||
      (typeof navigator !== 'undefined'
        ? navigator.userAgentData?.platform || navigator.platform || ''
        : '')
  ).toLowerCase();

  if (ua.includes('android')) return 'android';
  if (/iphone|ipad|ipod/.test(ua) || (plat === 'macintel' && typeof navigator !== 'undefined' && navigator.maxTouchPoints > 1)) {
    return 'ios';
  }
  if (plat.includes('mac') || ua.includes('mac os x') || ua.includes('macintosh')) {
    return 'macos';
  }
  if (plat.includes('win') || ua.includes('windows')) return 'windows';
  if (plat.includes('linux') || ua.includes('linux')) return 'linux';
  return 'web';
}

/**
 * Format bytes into a concise human-readable size (e.g. "14.2 MB").
 * @param {number} bytes
 * @returns {string}
 */
export function formatBytes(bytes) {
  const n = Number(bytes);
  if (!Number.isFinite(n) || n <= 0) return '';
  const units = ['B', 'KB', 'MB', 'GB'];
  let idx = 0;
  let val = n;
  while (val >= 1024 && idx < units.length - 1) {
    val /= 1024;
    idx++;
  }
  return `${val >= 10 || idx === 0 ? val.toFixed(0) : val.toFixed(1)} ${units[idx]}`;
}

function findAsset(assets, matcher) {
  const found = (assets || []).find((a) => matcher(String(a?.name || '').toLowerCase()));
  if (!found || !found.browser_download_url) return null;
  return {
    name: found.name,
    url: found.browser_download_url,
    size: formatBytes(found.size),
    bytes: Number(found.size) || 0,
  };
}

/**
 * Normalize a raw GitHub Release API response into platform download metadata.
 */
export function parseRelease(data) {
  const assets = Array.isArray(data?.assets) ? data.assets : [];
  const tag = String(data?.tag_name || `v${config.app.version}`);
  const version = tag.replace(/^v/i, '');
  const htmlUrl = data?.html_url || RELEASES_URL;

  const androidApk = findAsset(assets, (n) => n.endsWith('.apk'));
  const macDmg = findAsset(assets, (n) => n.includes('macos') && n.endsWith('.dmg'));
  const macZip = findAsset(assets, (n) => n.includes('macos') && n.endsWith('.zip'));
  const winZip = findAsset(assets, (n) => n.includes('windows') && n.endsWith('.zip'));
  const linuxDeb = findAsset(assets, (n) => n.includes('linux') && n.endsWith('.deb'));
  const linuxTar = findAsset(assets, (n) => n.includes('linux') && n.endsWith('.tar.gz'));
  const checksums = findAsset(assets, (n) => n.includes('sha256'));

  return {
    live: Boolean(data?.tag_name),
    tag,
    version,
    publishedAt: data?.published_at || '',
    releaseUrl: htmlUrl,
    allReleasesUrl: ALL_RELEASES_URL,
    checksums,
    platforms: {
      android: {
        id: 'android',
        primary: androidApk || { name: 'Android APK', url: htmlUrl, size: '' },
        secondary: null,
        ext: '.apk',
        arch: 'arm64 / x86_64',
      },
      macos: {
        id: 'macos',
        primary: macDmg || macZip || { name: 'macOS DMG', url: htmlUrl, size: '' },
        secondary: macDmg && macZip ? macZip : null,
        ext: '.dmg',
        arch: 'Apple Silicon (arm64)',
      },
      windows: {
        id: 'windows',
        primary: winZip || { name: 'Windows ZIP', url: htmlUrl, size: '' },
        secondary: null,
        ext: '.zip',
        arch: 'Windows 10/11 (x86_64)',
      },
      linux: {
        id: 'linux',
        primary: linuxDeb || linuxTar || { name: 'Linux Package', url: htmlUrl, size: '' },
        secondary: linuxDeb && linuxTar ? linuxTar : null,
        ext: '.deb / .tar.gz',
        arch: 'x86_64 (Debian / Portable)',
      },
    },
  };
}

/**
 * Fetch the latest GitHub Release (cached per session, safe offline fallback).
 * @param {{ force?: boolean }} [options]
 */
export async function getLatestRelease({ force = false } = {}) {
  if (_cache && !force) return _cache;
  if (_inflight && !force) return _inflight;

  const fallback = parseRelease(null);

  if (typeof fetch !== 'function' || (typeof navigator !== 'undefined' && navigator.onLine === false)) {
    return fallback;
  }

  _inflight = (async () => {
    const controller = typeof AbortController === 'function' ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), 5000) : null;
    try {
      const res = await fetch(API_URL, {
        headers: { Accept: 'application/vnd.github+json' },
        signal: controller?.signal,
      });
      if (!res.ok) return fallback;
      const json = await res.json();
      _cache = parseRelease(json);
      return _cache;
    } catch {
      return fallback;
    } finally {
      if (timer) clearTimeout(timer);
      _inflight = null;
    }
  })();

  return _inflight;
}

export default {
  detectPlatform,
  formatBytes,
  parseRelease,
  getLatestRelease,
};
