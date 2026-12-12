/**
 * Propagate the canonical repo VERSION into every app's build & About metadata.
 *
 * Usage:
 *   node scripts/sync-version.mjs          # Write the version into each app
 *   node scripts/sync-version.mjs --check  # Verify no drift (exits 1 on mismatch)
 *
 * Android and the desktop UI read VERSION at build time, but the web app,
 * iOS project, and macOS bundle need generated values in their source files.
 */

import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const checkOnly = process.argv.includes('--check');
const root = process.cwd();
const version = readFileSync(join(root, 'VERSION'), 'utf8')
  .trim()
  .replace(/^v/i, '');

if (!/^\d+\.\d+\.\d+$/.test(version)) {
  console.error(`[version] VERSION must be MAJOR.MINOR.PATCH (found "${version}")`);
  process.exit(1);
}

const [major, minor, patch] = version.split('.').map(Number);
// Android versionCode and iOS CFBundleVersion share one monotonic number.
// The 100000 base keeps new builds above the legacy 1.0.x store builds
// (1.0.1 -> 10101) and leaves room for future major versions. VERSION must
// never move backwards; see docs/store-release.md.
const buildNumber = 100000 + major * 10000 + minor * 100 + patch;

const targets = [
  {
    file: 'apps/web/js/config.js',
    apply: (source) =>
      source.replace(
        /(\bapp:\s*\{[\s\S]*?\bversion:\s*')[^']*(')/,
        `$1${version}$2`
      ),
  },
  {
    file: 'apps/web/index.html',
    apply: (source) =>
      source.replace(
        /(<div class="loader-version">v)[^<]*(<\/div>)/,
        `$1${version}$2`
      ),
  },
  {
    file: 'apps/ios/project.yml',
    apply: (source) =>
      source
        .replace(/(MARKETING_VERSION:\s*")[^"]*(")/, `$1${version}$2`)
        .replace(/(CURRENT_PROJECT_VERSION:\s*")[^"]*(")/, `$1${buildNumber}$2`),
  },
  {
    file: 'apps/macos/Info.plist',
    apply: (source) =>
      source
        .replace(
          /(<key>CFBundleShortVersionString<\/key>\s*<string>)[^<]*(<\/string>)/,
          `$1${version}$2`
        )
        .replace(
          /(<key>CFBundleVersion<\/key>\s*<string>)[^<]*(<\/string>)/,
          `$1${buildNumber}$2`
        ),
  },
];

let errors = 0;
let changed = 0;

for (const target of targets) {
  const path = join(root, target.file);
  const source = readFileSync(path, 'utf8');
  const next = target.apply(source);
  if (next === source) continue;

  changed++;
  if (checkOnly) {
    errors++;
    console.error(`[version] ${target.file}: out of sync with VERSION`);
  } else {
    writeFileSync(path, next);
    console.log(`[version] updated ${target.file}`);
  }
}

if (checkOnly && errors) {
  console.error(`[version] run "node scripts/sync-version.mjs" to update ${changed} file(s)`);
  process.exit(1);
}

console.log(
  checkOnly
    ? `Version OK — ${version} (build ${buildNumber})`
    : `Version ${version} synced (build ${buildNumber})`
);
