/**
 * Validate i18n key parity across shared-resources/i18n/{en,th,lo}.json.
 * Usage: node scripts/sync-i18n.mjs [--check]
 */

import { readFileSync } from 'node:fs';
import { join } from 'node:path';

const i18nDir = join(process.cwd(), 'shared-resources', 'i18n');
const langs = ['en', 'th', 'lo'];

function flattenKeys(obj, prefix = '', out = new Set()) {
  for (const [k, v] of Object.entries(obj || {})) {
    const key = prefix ? `${prefix}.${k}` : k;
    if (v && typeof v === 'object' && !Array.isArray(v)) {
      flattenKeys(v, key, out);
    } else {
      out.add(key);
    }
  }
  return out;
}

const catalogs = Object.fromEntries(
  langs.map((l) => [l, flattenKeys(JSON.parse(readFileSync(join(i18nDir, `${l}.json`), 'utf8')))])
);

const base = catalogs.en;
let warnings = 0;

for (const lang of langs.slice(1)) {
  const missing = [...base].filter((k) => !catalogs[lang].has(k));
  const extra = [...catalogs[lang]].filter((k) => !base.has(k));
  if (missing.length || extra.length) {
    warnings += missing.length + extra.length;
    console.warn(`[i18n] ${lang}.json: ${missing.length} missing, ${extra.length} extra keys vs en.json`);
  }
}

console.log(`i18n check — en: ${base.size} keys, th: ${catalogs.th.size} keys, lo: ${catalogs.lo.size} keys${warnings ? ` (${warnings} diffs)` : ' (100% parity)'}`);
