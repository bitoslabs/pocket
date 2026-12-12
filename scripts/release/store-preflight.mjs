#!/usr/bin/env node
/**
 * Store submission preflight.
 *
 * Verifies the repository state that both stores require before packaging:
 * version sync, iOS privacy/permission declarations, Android manifest and
 * signing policy, icon dimensions, and store metadata files.
 *
 * Usage: node scripts/release/store-preflight.mjs
 * Exit code 1 when a required check fails.
 */

import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

const root = process.cwd();
let failures = 0;
let warnings = 0;

const pass = (msg) => console.log(`\x1b[32m✓\x1b[0m ${msg}`);
const warn = (msg) => {
  warnings++;
  console.log(`\x1b[33m!\x1b[0m ${msg}`);
};
const fail = (msg) => {
  failures++;
  console.log(`\x1b[31m✗\x1b[0m ${msg}`);
};
const read = (path) => readFileSync(join(root, path), 'utf8');
const has = (path) => existsSync(join(root, path));

console.log('PocketZap store preflight\n');

// ---- version ---------------------------------------------------------------
const version = read('VERSION').trim();
if (/^\d+\.\d+\.\d+$/.test(version)) {
  pass(`VERSION is ${version}`);
} else {
  fail(`VERSION must be MAJOR.MINOR.PATCH (got "${version}")`);
}

try {
  execFileSync('node', ['scripts/sync-version.mjs', '--check'], { stdio: 'pipe' });
  pass('Web, iOS, and macOS versions match VERSION');
} catch {
  fail('Version drift. Run: node scripts/sync-version.mjs');
}

// Android versionCode must stay above the legacy 1.0.x store builds.
const gradle = read('apps/android/app/build.gradle.kts');
if (/100000\s*\+/.test(gradle)) {
  pass('Android versionCode uses the 100000 base');
} else {
  fail('Android versionCode base is missing (expected 100000 + MAJOR*10000 + ...)');
}
if (/-PrequireSigning|requireSigning/.test(gradle)) {
  pass('Android store builds can require a release keystore');
} else {
  fail('Android requireSigning guard is missing');
}

// ---- iOS declarations ------------------------------------------------------
const projectYml = read('apps/ios/project.yml');
const iosKeys = [
  ['NSCameraUsageDescription', 'camera'],
  ['NSFaceIDUsageDescription', 'Face ID'],
  ['NSMicrophoneUsageDescription', 'microphone'],
  ['NSSpeechRecognitionUsageDescription', 'speech recognition'],
  ['ITSAppUsesNonExemptEncryption', 'export compliance'],
  ['PZStoreBuild', 'store-build flag'],
];
for (const [key, label] of iosKeys) {
  if (projectYml.includes(key)) pass(`Info.plist declares ${label} (${key})`);
  else fail(`Info.plist is missing ${label} (${key})`);
}

if (has('apps/ios/PocketZapApp/PrivacyInfo.xcprivacy')) {
  const privacy = read('apps/ios/PocketZapApp/PrivacyInfo.xcprivacy');
  if (privacy.includes('NSPrivacyAccessedAPICategoryUserDefaults') && privacy.includes('CA92.1')) {
    pass('Privacy manifest declares the UserDefaults required-reason API');
  } else {
    fail('Privacy manifest is missing the UserDefaults/CA92.1 declaration');
  }
  if (privacy.includes('<key>NSPrivacyTracking</key>')) {
    pass('Privacy manifest declares tracking status');
  } else {
    fail('Privacy manifest is missing NSPrivacyTracking');
  }
} else {
  fail('Missing apps/ios/PocketZapApp/PrivacyInfo.xcprivacy');
}

// ---- Android manifest ------------------------------------------------------
const manifest = read('apps/android/app/src/main/AndroidManifest.xml');
if (manifest.includes('android:allowBackup="false"')) {
  pass('Android backup is disabled');
} else {
  warn('Android allowBackup is not false');
}
const networkConfig = read('apps/android/app/src/main/res/xml/network_security_config.xml');
if (networkConfig.includes('cleartextTrafficPermitted="false"')) {
  pass('Android release network config is HTTPS-only');
} else {
  fail('Android release network config allows cleartext traffic');
}

// ---- icons -----------------------------------------------------------------
function pngSize(path) {
  if (!has(path)) return null;
  const buffer = readFileSync(join(root, path));
  if (buffer.subarray(1, 4).toString() !== 'PNG') return null;
  return { width: buffer.readUInt32BE(16), height: buffer.readUInt32BE(20) };
}

const playIcon = pngSize('store/play/graphics/icon-512.png');
if (playIcon?.width === 512 && playIcon?.height === 512) {
  pass('Play store icon is 512×512');
} else {
  fail('store/play/graphics/icon-512.png must be a 512×512 PNG');
}

const iosIcon = pngSize('apps/ios/PocketZapApp/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png');
if (iosIcon?.width === 1024 && iosIcon?.height === 1024) {
  pass('iOS AppIcon is 1024×1024');
} else {
  fail('iOS AppIcon-1024.png must be a 1024×1024 PNG');
}

// ---- store metadata --------------------------------------------------------
const requiredDocs = [
  'store/README.md',
  'store/play/listing/en-US.md',
  'store/play/data-safety.md',
  'store/play/graphics/README.md',
  'store/appstore/listing/en-US.md',
  'store/appstore/app-privacy.md',
  'store/appstore/review-notes.md',
  'docs/store-release.md',
];
for (const path of requiredDocs) {
  if (has(path)) pass(`Found ${path}`);
  else fail(`Missing ${path}`);
}

// ---- secrets hygiene -------------------------------------------------------
let tracked = '';
try {
  tracked = execFileSync('git', ['ls-files'], { encoding: 'utf8' });
} catch {
  warn('Not a git checkout; skipped tracked-secret scan');
}
if (tracked) {
  const leaked = tracked
    .split('\n')
    .filter((path) => /(^|\/)(keystore\.properties|[^/]+\.(jks|keystore|p12|p8))$/.test(path));
  if (leaked.length) {
    fail(`Signing material is tracked in git: ${leaked.join(', ')}`);
  } else {
    pass('No keystore, .p12, or .p8 signing material is tracked');
  }
}

// ---- summary ---------------------------------------------------------------
console.log('');
if (failures) {
  console.log(`\x1b[31m${failures} check(s) failed\x1b[0m, ${warnings} warning(s).`);
  process.exit(1);
}
console.log(`\x1b[32mStore preflight passed\x1b[0m (${warnings} warning(s)).`);
