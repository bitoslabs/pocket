/**
 * Theme - dark/light mode, accent color + app font
 *
 * Persists to localStorage and drives CSS custom properties / attributes on <html>.
 * Accent is derived (light/deep/soft variants) so any colour works.
 *
 * @module core/theme
 */

import { config } from '../config.js';
import { store } from './state.js';
import { storageService } from '../services/storage-service.js';

const THEME_KEY = config.storage.keys.THEME; // 'app_theme'
const ACCENT_KEY = 'app_accent';
const FONT_KEY = config.storage.keys.FONT || 'app_font';

export const DEFAULT_ACCENT = '#F7931A';
export const DEFAULT_FONT = 'default';

export const ACCENT_PRESETS = [
  { name: 'Violet', hex: '#8B5CF6' },
  { name: 'Indigo', hex: '#6366F1' },
  { name: 'Blue', hex: '#3B82F6' },
  { name: 'Cyan', hex: '#22D3EE' },
  { name: 'Emerald', hex: '#22C55E' },
  { name: 'Amber', hex: '#F59E0B' },
  { name: 'Orange', hex: '#F7931A' },
  { name: 'Rose', hex: '#F43F5E' },
  { name: 'Pink', hex: '#EC4899' },
];

export const FONT_PRESETS = [
  {
    id: 'default',
    labelKey: 'profile.fontDefault',
    previewFamily:
      '"Space Grotesk", "Chanthavong", "Noto Sans Thai", "Inter", system-ui, sans-serif',
    sample: 'Aa ກຂ',
    fullWidth: true,
  },
  {
    id: 'chanthavong',
    name: 'Chanthavong',
    previewFamily: '"Chanthavong", "Inter", system-ui, sans-serif',
    sample: 'ສະບາຍດີ',
  },
  {
    id: 'kom',
    name: 'Kom',
    previewFamily: '"Kom", "Inter", system-ui, sans-serif',
    sample: 'ສະບາຍດີ',
  },
  {
    id: 'pixelify',
    name: 'Pixelify Sans',
    previewFamily: '"Pixelify Sans", "Chanthavong", system-ui, sans-serif',
    sample: 'Pixel 01',
  },
  {
    id: 'rainy-hearts',
    name: 'Rainy Hearts',
    previewFamily: '"Rainy Hearts", "Chanthavong", system-ui, sans-serif',
    sample: 'Rainy ♥',
  },
];

const SUPPORTED_FONTS = FONT_PRESETS.map((f) => f.id);
const FONT_ALIASES = {
  'pixelify sans': 'pixelify',
  'pixelify-sans': 'pixelify',
  pixelifysans: 'pixelify',
  'rainy hearts': 'rainy-hearts',
  rainyhearts: 'rainy-hearts',
};

export function normalizeFont(font) {
  if (!font) return DEFAULT_FONT;
  const key = String(font).trim().toLowerCase();
  const mapped = FONT_ALIASES[key] || key;
  return SUPPORTED_FONTS.includes(mapped) ? mapped : DEFAULT_FONT;
}

const clamp = (n) => Math.max(0, Math.min(255, Math.round(n)));

export function normalizeHex(hex) {
  if (!hex) return DEFAULT_ACCENT;
  let h = String(hex).trim().replace(/^#/, '');
  if (h.length === 3) h = h.split('').map((c) => c + c).join('');
  if (!/^[0-9a-fA-F]{6}$/.test(h)) return DEFAULT_ACCENT;
  return '#' + h.toUpperCase();
}

export function hexToRgb(hex) {
  const h = normalizeHex(hex).slice(1);
  const n = parseInt(h, 16);
  return { r: (n >> 16) & 255, g: (n >> 8) & 255, b: n & 255 };
}

const toHex = ({ r, g, b }) =>
  '#' +
  [r, g, b]
    .map((v) => clamp(v).toString(16).padStart(2, '0'))
    .join('')
    .toUpperCase();

const mix = (hex, target, amount) => {
  const { r, g, b } = hexToRgb(hex);
  return toHex({
    r: r + (target - r) * amount,
    g: g + (target - g) * amount,
    b: b + (target - b) * amount,
  });
};

export const lighten = (hex, amount = 0.18) => mix(hex, 255, amount);
export const darken = (hex, amount = 0.28) => mix(hex, 0, amount);

const INK = '#1B1630';
const WHITE = '#FFFFFF';

const channelLuminance = (v) => {
  const c = v / 255;
  return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
};

/** WCAG relative luminance for a hex colour. */
export function luminance(hex) {
  const { r, g, b } = hexToRgb(hex);
  return (
    0.2126 * channelLuminance(r) +
    0.7152 * channelLuminance(g) +
    0.0722 * channelLuminance(b)
  );
}

/** WCAG contrast ratio between two hex colours (1–21). */
export function contrastRatio(a, b) {
  const la = luminance(a);
  const lb = luminance(b);
  const [hi, lo] = la > lb ? [la, lb] : [lb, la];
  return (hi + 0.05) / (lo + 0.05);
}

/**
 * Derive a filled-surface palette for the chosen accent.
 * `surface` is deepened/lightened just enough that `onAccent` text clears 4.5:1,
 * so every preset (and any custom hex) stays readable.
 */
export function accentTokens(accent) {
  const base = normalizeHex(accent);
  const onAccent =
    contrastRatio(WHITE, base) >= contrastRatio(INK, base) ? WHITE : INK;

  let surface = base;
  if (contrastRatio(onAccent, surface) < 4.5) {
    const target = onAccent === WHITE ? 0 : 255;
    for (let step = 1; step <= 16; step += 1) {
      surface = mix(base, target, step * 0.02);
      if (contrastRatio(onAccent, surface) >= 4.5) break;
    }
  }

  // Hover moves away from the text colour so contrast never drops.
  const hover = mix(surface, onAccent === WHITE ? 0 : 255, 0.1);

  return { base, surface, hover, onAccent };
}

/** Browser chrome colour per theme (must match index.html's boot script). */
export const THEME_COLORS = { dark: '#0B0912', light: '#F5F3FB' };

let _theme = 'dark';
let _accent = DEFAULT_ACCENT;
let _font = DEFAULT_FONT;
let _animTimer = 0;

/** Briefly enable the global colour cross-fade (see base.css). */
function flashTransition() {
  if (
    typeof window === 'undefined' ||
    typeof document === 'undefined' ||
    !window.matchMedia ||
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  ) {
    return;
  }
  const root = document.documentElement;
  root.classList.add('theme-anim');
  // Force a style flush so the transition is already part of the element's
  // "before-change" style. Without this, WebKit/Safari skips the transition
  // when the class and the value change land in the same frame, which made
  // plain dividers (`background: var(--border-soft)`) snap/flash while
  // elements that declare their own `transition` eased smoothly.
  void root.offsetHeight;
  clearTimeout(_animTimer);
  _animTimer = window.setTimeout(() => root.classList.remove('theme-anim'), 260);
}

/** Apply theme + accent + font to the document (no persistence).
 *  Only the accent family is set inline; the derived variants (`--accent-2`,
 *  `--accent-deep`, `--accent-soft`, legacy aliases) come from CSS
 *  `color-mix()` so light/dark can tune them independently. */
export function apply(theme = _theme, accent = _accent, font = _font) {
  _theme = theme === 'light' ? 'light' : 'dark';
  _accent = normalizeHex(accent);
  _font = normalizeFont(font);

  if (typeof document !== 'undefined' && document.documentElement) {
    const root = document.documentElement;
    root.setAttribute('data-theme', _theme);
    root.style.setProperty('--accent', _accent);
    const tokens = accentTokens(_accent);
    root.style.setProperty('--accent-surface', tokens.surface);
    root.style.setProperty('--accent-surface-hover', tokens.hover);
    root.style.setProperty('--on-accent', tokens.onAccent);
    if (_font === DEFAULT_FONT) {
      root.removeAttribute('data-font');
    } else {
      root.setAttribute('data-font', _font);
    }

    // Keep the browser chrome in sync
    const meta =
      document.getElementById('themeColorMeta') ||
      document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', THEME_COLORS[_theme]);
  }

  store.set('theme', _theme);
  store.set('accent', _accent);
  store.set('font', _font);
}

export function setTheme(theme) {
  const next = theme === 'light' ? 'light' : 'dark';
  if (next !== _theme) flashTransition();
  apply(next, _accent, _font);
  storageService.setLocal(THEME_KEY, _theme);
}

export function setAccent(accent) {
  const next = normalizeHex(accent);
  if (next !== _accent) flashTransition();
  apply(_theme, next, _font);
  storageService.setLocal(ACCENT_KEY, _accent);
}

export function setFont(font) {
  const next = normalizeFont(font);
  apply(_theme, _accent, next);
  storageService.setLocal(FONT_KEY, _font);
}

export function getTheme() {
  return _theme;
}

export function getAccent() {
  return _accent;
}

export function getFont() {
  return _font;
}

/** Load persisted preferences and apply. Call once at boot. */
export function initTheme() {
  const theme = storageService.getLocal(THEME_KEY) || config.ui.defaultTheme || 'dark';
  const accent = storageService.getLocal(ACCENT_KEY) || DEFAULT_ACCENT;
  const font = storageService.getLocal(FONT_KEY) || DEFAULT_FONT;
  apply(theme, accent, font);
}
