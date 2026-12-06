/**
 * Validate i18n key & placeholder parity across shared-resources/i18n/{en,th,lo}.json
 * and generate native catalogs for Android and iOS/macOS.
 *
 * Usage:
 *   node scripts/sync-i18n.mjs          # Validate & regenerate native catalogs
 *   node scripts/sync-i18n.mjs --check  # Strict parity & drift check (exits 1 on error)
 */

import { readFileSync, writeFileSync, existsSync, readdirSync } from 'node:fs';
import { join } from 'node:path';

const checkOnly = process.argv.includes('--check');
const root = process.cwd();
const i18nDir = join(root, 'shared-resources', 'i18n');
const langs = ['en', 'th', 'lo'];

function flattenEntries(obj, prefix = '', out = new Map()) {
  for (const [k, v] of Object.entries(obj || {})) {
    const key = prefix ? `${prefix}.${k}` : k;
    if (v && typeof v === 'object' && !Array.isArray(v)) {
      flattenEntries(v, key, out);
    } else {
      out.set(key, String(v ?? ''));
    }
  }
  return out;
}

function extractTokens(text) {
  const matches = text.match(/\{[a-zA-Z0-9_]+\}/g) || [];
  return [...new Set(matches)].sort().join(',');
}

const catalogs = Object.fromEntries(
  langs.map((l) => [l, flattenEntries(JSON.parse(readFileSync(join(i18nDir, `${l}.json`), 'utf8')))])
);

const base = catalogs.en;
let errors = 0;

for (const lang of langs) {
  for (const [k, v] of catalogs[lang]) {
    if (!v.trim()) {
      errors++;
      console.error(`[i18n] ${lang}.json: empty value for "${k}"`);
    }
  }
}

for (const lang of langs.slice(1)) {
  const missing = [...base.keys()].filter((k) => !catalogs[lang].has(k));
  const extra = [...catalogs[lang].keys()].filter((k) => !base.has(k));
  if (missing.length || extra.length) {
    errors += missing.length + extra.length;
    console.error(`[i18n] ${lang}.json: ${missing.length} missing, ${extra.length} extra keys vs en.json`);
  }
  for (const [k, baseVal] of base) {
    const targetVal = catalogs[lang].get(k);
    if (targetVal !== undefined && extractTokens(baseVal) !== extractTokens(targetVal)) {
      errors++;
      console.error(
        `[i18n] ${lang}.json: placeholder mismatch for "${k}" (en=${extractTokens(baseVal)} vs ${lang}=${extractTokens(targetVal)})`
      );
    }
  }
}

function escapeKotlin(str) {
  return str
    .replace(/\\/g, '\\\\')
    .replace(/"/g, '\\"')
    .replace(/\$/g, '\\$')
    .replace(/\n/g, '\\n')
    .replace(/\r/g, '\\r');
}

function escapeSwift(str) {
  return str
    .replace(/\\/g, '\\\\')
    .replace(/"/g, '\\"')
    .replace(/\n/g, '\\n')
    .replace(/\r/g, '\\r');
}

function buildKotlinCatalog() {
  const lines = [
    '// GENERATED FILE — DO NOT EDIT BY HAND.',
    '// Source: shared-resources/i18n/{en,th,lo}.json (run `node scripts/sync-i18n.mjs`)',
    'package space.bitos.pocketzap.core.ui',
    '',
    'internal object PzI18nCatalog {',
  ];
  for (const lang of langs) {
    lines.push(`    val ${lang}: Map<String, String> = mapOf(`);
    for (const [k, v] of catalogs[lang]) {
      lines.push(`        "${escapeKotlin(k)}" to "${escapeKotlin(v)}",`);
    }
    lines.push('    )');
    lines.push('');
  }
  lines.push('}');
  lines.push('');
  return lines.join('\n');
}

function buildSwiftCatalog() {
  const lines = [
    '// GENERATED FILE — DO NOT EDIT BY HAND.',
    '// Source: shared-resources/i18n/{en,th,lo}.json (run `node scripts/sync-i18n.mjs`)',
    'import Foundation',
    '',
    'internal enum PocketZapI18nCatalog {',
  ];
  for (const lang of langs) {
    lines.push(`    static let ${lang}: [String: String] = [`);
    for (const [k, v] of catalogs[lang]) {
      lines.push(`        "${escapeSwift(k)}": "${escapeSwift(v)}",`);
    }
    lines.push('    ]');
    lines.push('');
  }
  lines.push('}');
  lines.push('');
  return lines.join('\n');
}

const targets = [
  {
    path: join(root, 'apps/android/core/ui/src/main/java/space/bitos/pocketzap/core/ui/PzI18nCatalog.kt'),
    content: buildKotlinCatalog(),
  },
  {
    path: join(root, 'apps/ios/Packages/PocketZapKit/Sources/DesignSystem/PocketZapI18nCatalog.swift'),
    content: buildSwiftCatalog(),
  },
];

for (const target of targets) {
  const current = existsSync(target.path) ? readFileSync(target.path, 'utf8') : null;
  if (current !== target.content) {
    if (checkOnly) {
      errors++;
      console.error(`[i18n] Drift detected in ${target.path}. Run \`node scripts/sync-i18n.mjs\`.`);
    } else {
      writeFileSync(target.path, target.content, 'utf8');
    }
  }
}

// Validate every native i18n key lookup resolves in en.json
function walkNative(dir, exts, out = []) {
  if (!existsSync(dir)) return out;
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === 'build' || entry.name === '.build' || entry.name === '.gradle' || entry.name === 'target') {
      continue;
    }
    const full = join(dir, entry.name);
    if (entry.isDirectory()) {
      walkNative(full, exts, out);
    } else if (exts.some((ext) => full.endsWith(ext))) {
      out.push(full);
    }
  }
  return out;
}

const nativeFiles = [
  ...walkNative(join(root, 'apps', 'android'), ['.kt']),
  ...walkNative(join(root, 'apps', 'ios', 'Packages', 'PocketZapKit', 'Sources'), ['.swift']),
  ...walkNative(join(root, 'apps', 'desktop-ui', 'src'), ['.rs']),
];
const keyLookupRe = /(?:pzString|i18n\.t|loc\.t)\(\s*(?:[a-zA-Z0-9_.]+\s*,\s*)?"([a-zA-Z0-9_]+\.[a-zA-Z0-9_.]+)"/g;
for (const file of nativeFiles) {
  const src = readFileSync(file, 'utf8');
  let match;
  while ((match = keyLookupRe.exec(src)) !== null) {
    if (!base.has(match[1])) {
      errors++;
      console.error(`[i18n] Missing key "${match[1]}" referenced in ${file.replace(root + '/', '')}`);
    }
  }
}

console.log(
  `i18n check — en: ${base.size} keys, th: ${catalogs.th.size} keys, lo: ${catalogs.lo.size} keys${errors ? ` (${errors} errors)` : ' (100% parity)'}`
);

if (errors > 0) {
  process.exit(1);
}
