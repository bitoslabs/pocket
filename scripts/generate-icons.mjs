/**
 * Generate every PocketZap icon and splash asset from the canonical
 * shared-resources logo:
 *   - PWA icons (apps/web/assets/icons)
 *   - Android launcher, adaptive, monochrome, and splash drawables
 *   - iOS AppIcon asset catalog + splash image
 *   - macOS AppIcon.icns
 *   - desktop-ui window icon (raw RGBA)
 *
 * Pure Node (no dependencies): a small SVG parser + supersampled scanline
 * rasterizer covering the subset used by the logo — <path> (M/L/H/V/C/S/Q/T/Z),
 * <polygon>, <rect> (with rx), <circle>/<ellipse>, solid and linear-gradient
 * fills, and class rules declared in a <style> block. Shapes are painted in
 * document order.
 */

import { execFileSync } from 'node:child_process';
import { deflateSync } from 'node:zlib';
import {
  mkdirSync,
  mkdtempSync,
  readFileSync,
  rmSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const SIZES = [72, 96, 128, 144, 152, 192, 384, 512];
const SUPERSAMPLE = 4;

const here = dirname(fileURLToPath(import.meta.url));
const repoRoot = join(here, '..');
const sharedIconsDir = join(repoRoot, 'shared-resources', 'icons');
const webIconsDir = join(repoRoot, 'apps', 'web', 'assets', 'icons');
const logoFile = join(sharedIconsDir, 'logo.svg');

// ---- path flattening ------------------------------------------------------

function tokenizePath(d) {
  const tokens = [];
  const re = /([MmLlHhVvCcSsQqTtAaZz])|(-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?)/g;
  let match;
  while ((match = re.exec(d))) tokens.push(match[1] ?? parseFloat(match[2]));
  return tokens;
}

function segmentsOf(tokens) {
  const segments = [];
  for (const token of tokens) {
    if (typeof token === 'string') segments.push({ cmd: token, args: [] });
    else if (segments.length) segments[segments.length - 1].args.push(token);
  }
  return segments;
}

function flattenPath(d) {
  const subpaths = [];
  let cur = null;
  let x = 0;
  let y = 0;
  let pcx = null;
  let pcy = null;
  let lastCmd = '';

  const start = (px, py) => {
    x = px;
    y = py;
    cur = [[px, py]];
    subpaths.push(cur);
  };
  const line = (px, py) => {
    if (!cur) start(x, y);
    x = px;
    y = py;
    cur.push([px, py]);
  };
  const curve = (c1x, c1y, c2x, c2y, px, py) => {
    if (!cur) start(x, y);
    const fromX = x;
    const fromY = y;
    const length =
      Math.hypot(c1x - fromX, c1y - fromY) +
      Math.hypot(c2x - c1x, c2y - c1y) +
      Math.hypot(px - c2x, py - c2y);
    const steps = Math.min(96, Math.max(8, Math.ceil(length / 2)));
    for (let s = 1; s <= steps; s++) {
      const t = s / steps;
      const mt = 1 - t;
      const bx = mt * mt * mt * fromX + 3 * mt * mt * t * c1x + 3 * mt * t * t * c2x + t * t * t * px;
      const by = mt * mt * mt * fromY + 3 * mt * mt * t * c1y + 3 * mt * t * t * c2y + t * t * t * py;
      cur.push([bx, by]);
    }
    x = px;
    y = py;
  };

  for (const { cmd, args } of segmentsOf(tokenizePath(d))) {
    const rel = cmd === cmd.toLowerCase();
    const upper = cmd.toUpperCase();
    let i = 0;

    if (upper === 'Z') {
      if (cur) cur = null;
      pcx = pcy = null;
      lastCmd = upper;
      continue;
    }

    if (upper === 'M' || upper === 'L' || upper === 'T') {
      let first = true;
      while (i + 1 < args.length) {
        const px = args[i++] + (rel ? x : 0);
        const py = args[i++] + (rel ? y : 0);
        if (upper === 'M' && first) start(px, py);
        else line(px, py);
        first = false;
        pcx = pcy = null;
        lastCmd = 'L';
      }
      continue;
    }

    if (upper === 'H' || upper === 'V') {
      while (i < args.length) {
        if (upper === 'H') line(args[i++] + (rel ? x : 0), y);
        else line(x, args[i++] + (rel ? y : 0));
        pcx = pcy = null;
        lastCmd = 'L';
      }
      continue;
    }

    if (upper === 'C' || upper === 'S') {
      while (i + (upper === 'S' ? 3 : 5) < args.length) {
        const ox = rel ? x : 0;
        const oy = rel ? y : 0;
        let c1x;
        let c1y;
        let c2x;
        let c2y;
        if (upper === 'C') {
          c1x = args[i++] + ox;
          c1y = args[i++] + oy;
        } else {
          const hasPrev = lastCmd === 'C' || lastCmd === 'S' || lastCmd === 'Q' || lastCmd === 'T';
          c1x = hasPrev ? 2 * x - pcx : x;
          c1y = hasPrev ? 2 * y - pcy : y;
        }
        c2x = args[i++] + ox;
        c2y = args[i++] + oy;
        const px = args[i++] + ox;
        const py = args[i++] + oy;
        curve(c1x, c1y, c2x, c2y, px, py);
        pcx = c2x;
        pcy = c2y;
        lastCmd = upper;
      }
      continue;
    }

    if (upper === 'Q') {
      while (i + 3 < args.length) {
        const ox = rel ? x : 0;
        const oy = rel ? y : 0;
        const c1x = args[i++] + ox;
        const c1y = args[i++] + oy;
        const px = args[i++] + ox;
        const py = args[i++] + oy;
        curve(c1x, c1y, c1x, c1y, px, py);
        pcx = c1x;
        pcy = c1y;
        lastCmd = 'Q';
      }
      continue;
    }

    if (upper === 'A') {
      while (i + 6 < args.length) {
        const ox = rel ? x : 0;
        const oy = rel ? y : 0;
        i += 5;
        line(args[i++] + ox, args[i++] + oy);
        pcx = pcy = null;
        lastCmd = 'L';
      }
      continue;
    }
  }

  return subpaths.filter((poly) => poly.length > 2);
}

// ---- element → polygons ---------------------------------------------------

function parseAttributes(source) {
  const attrs = {};
  const re = /([\w:-]+)\s*=\s*"([^"]*)"/g;
  let match;
  while ((match = re.exec(source))) attrs[match[1]] = match[2];
  return attrs;
}

function rectPolygon(attrs) {
  const x = parseFloat(attrs.x ?? 0);
  const y = parseFloat(attrs.y ?? 0);
  const w = parseFloat(attrs.width ?? 0);
  const h = parseFloat(attrs.height ?? 0);
  const rx = Math.min(parseFloat(attrs.rx ?? attrs.ry ?? 0), w / 2, h / 2);
  if (!(rx > 0)) return [[[x, y], [x + w, y], [x + w, y + h], [x, y + h]]];
  const pts = [];
  const arc = (cx, cy, start) => {
    const step = Math.PI / 2 / 8;
    for (let a = start; a <= start + Math.PI / 2 + 1e-9; a += step) pts.push([cx + rx * Math.cos(a), cy + rx * Math.sin(a)]);
  };
  arc(x + w - rx, y + rx, -Math.PI / 2);
  arc(x + w - rx, y + h - rx, 0);
  arc(x + rx, y + h - rx, Math.PI / 2);
  arc(x + rx, y + rx, Math.PI);
  return [pts];
}

function ellipsePolygon(attrs) {
  const cx = parseFloat(attrs.cx ?? 0);
  const cy = parseFloat(attrs.cy ?? 0);
  const rx = parseFloat(attrs.rx ?? attrs.r ?? 0);
  const ry = parseFloat(attrs.ry ?? attrs.r ?? 0);
  const pts = [];
  const steps = 64;
  for (let s = 0; s < steps; s++) {
    const a = (s / steps) * Math.PI * 2;
    pts.push([cx + rx * Math.cos(a), cy + ry * Math.sin(a)]);
  }
  return [pts];
}

function polygonPoints(attrs) {
  const nums = (attrs.points ?? '').match(/-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?/g) ?? [];
  const pts = [];
  for (let i = 0; i + 1 < nums.length; i += 2) pts.push([parseFloat(nums[i]), parseFloat(nums[i + 1])]);
  return pts.length > 2 ? [pts] : [];
}

function parseColor(value) {
  if (!value) return null;
  const text = value.trim();
  const rgb = text.match(/^rgba?\(([^)]+)\)$/i);
  if (rgb) {
    const parts = rgb[1].split(/[\s,]+/).filter(Boolean).map(Number);
    if (parts.length >= 3 && parts.slice(0, 3).every(Number.isFinite)) {
      return parts.slice(0, 3).map((channel) => Math.max(0, Math.min(255, Math.round(channel))));
    }
    return null;
  }
  const hex = text.replace('#', '');
  const expand = (part) => (part.length === 1 ? part + part : part);
  if (/^[0-9a-fA-F]{3}$/.test(hex)) return [0, 2, 4].map((i) => parseInt(expand(hex[i]), 16));
  if (/^[0-9a-fA-F]{6}$/.test(hex)) return [0, 2, 4].map((i) => parseInt(hex.slice(i, i + 2), 16));
  if (/^[0-9a-fA-F]{8}$/.test(hex)) return [0, 2, 4].map((i) => parseInt(hex.slice(i, i + 2), 16));
  return null;
}

function parseGradients(svg) {
  const gradients = {};
  const gradientRe = /<(linearGradient|radialGradient)\b([^>]*)>([\s\S]*?)<\/\1>/g;
  let match;
  while ((match = gradientRe.exec(svg))) {
    if (match[1] !== 'linearGradient') continue;
    const attrs = parseAttributes(match[2]);
    if (!attrs.id) continue;
    const stops = [];
    for (const stop of match[3].matchAll(/<stop\b([^>]*?)\/?>/g)) {
      const stopAttrs = parseAttributes(stop[1]);
      const style = stopAttrs.style ?? '';
      const colorValue =
        stopAttrs['stop-color'] ?? style.match(/stop-color\s*:\s*([^;]+)/)?.[1]?.trim();
      const color = parseColor(colorValue);
      if (!color) continue;
      const rawOffset = (stopAttrs.offset ?? '0').trim();
      const offset = rawOffset.endsWith('%')
        ? parseFloat(rawOffset) / 100
        : parseFloat(rawOffset);
      stops.push({ offset: Math.max(0, Math.min(1, Number.isFinite(offset) ? offset : 0)), color });
    }
    stops.sort((a, b) => a.offset - b.offset);
    if (!stops.length) continue;
    gradients[attrs.id] = {
      x1: parseFloat(attrs.x1 ?? 0),
      y1: parseFloat(attrs.y1 ?? 0),
      x2: parseFloat(attrs.x2 ?? 1),
      y2: parseFloat(attrs.y2 ?? 0),
      units: attrs.gradientUnits ?? 'objectBoundingBox',
      stops,
    };
  }
  return gradients;
}

function paintOf(attrs, classFills, gradients) {
  const fill = attrs.fill ?? (attrs.class ? classFills[attrs.class] : undefined);
  if (!fill || fill === 'none' || fill === 'transparent') return null;
  const url = fill.match(/^url\(\s*#([^)\s]+)\s*\)$/);
  if (url) {
    const gradient = gradients[url[1]];
    return gradient ? { gradient } : null;
  }
  const color = parseColor(fill);
  return color ? { color } : null;
}

function parseSvg(svg) {
  const viewBox = (svg.match(/viewBox\s*=\s*"([^"]*)"/)?.[1] ?? '0 0 100 100').trim().split(/[\s,]+/).map(Number);
  const [minX, minY, viewW, viewH] = viewBox.length === 4 ? viewBox : [0, 0, viewBox[2], viewBox[3]];

  const classFills = {};
  const style = svg.match(/<style[^>]*>([\s\S]*?)<\/style>/)?.[1] ?? '';
  for (const rule of style.matchAll(/\.([\w-]+)\s*\{([^}]*)\}/g)) {
    const fill = rule[2].match(/fill\s*:\s*([^;}]+)/);
    if (fill) classFills[rule[1]] = fill[1].trim();
  }

  const gradients = parseGradients(svg);
  const shapes = [];
  const elementRe = /<(path|rect|polygon|circle|ellipse)\b([^>]*?)\/?>/g;
  let element;
  while ((element = elementRe.exec(svg))) {
    const tag = element[1];
    const attrs = parseAttributes(element[2]);
    const paint = paintOf(attrs, classFills, gradients);
    if (!paint) continue;
    let subpaths = [];
    if (tag === 'path' && attrs.d) subpaths = flattenPath(attrs.d);
    else if (tag === 'rect') subpaths = rectPolygon(attrs);
    else if (tag === 'polygon') subpaths = polygonPoints(attrs);
    else if (tag === 'circle' || tag === 'ellipse') subpaths = ellipsePolygon(attrs);
    if (subpaths.length) shapes.push({ paint, subpaths });
  }

  return { minX, minY, viewW, viewH, shapes };
}

function paintAt(paint, x, y, bbox) {
  if (paint.color) return paint.color;
  const gradient = paint.gradient;
  let gx = x;
  let gy = y;
  if (gradient.units !== 'userSpaceOnUse') {
    gx = bbox.width ? (x - bbox.minX) / bbox.width : 0;
    gy = bbox.height ? (y - bbox.minY) / bbox.height : 0;
  }
  const dx = gradient.x2 - gradient.x1;
  const dy = gradient.y2 - gradient.y1;
  const lengthSq = dx * dx + dy * dy;
  let t = lengthSq > 0 ? ((gx - gradient.x1) * dx + (gy - gradient.y1) * dy) / lengthSq : 0;
  t = Math.max(0, Math.min(1, t));
  const stops = gradient.stops;
  if (t <= stops[0].offset) return stops[0].color;
  for (let i = 1; i < stops.length; i++) {
    const stop = stops[i];
    if (t <= stop.offset) {
      const prev = stops[i - 1];
      const span = stop.offset - prev.offset;
      const f = span > 0 ? (t - prev.offset) / span : 0;
      return [
        Math.round(prev.color[0] + (stop.color[0] - prev.color[0]) * f),
        Math.round(prev.color[1] + (stop.color[1] - prev.color[1]) * f),
        Math.round(prev.color[2] + (stop.color[2] - prev.color[2]) * f),
      ];
    }
  }
  return stops[stops.length - 1].color;
}

// ---- rasterizer -----------------------------------------------------------

function rasterizeRgba(size, { minX, minY, viewW, viewH, shapes }) {
  const ss = SUPERSAMPLE;
  const w = size * ss;
  const h = size * ss;
  const scaleX = w / viewW;
  const scaleY = h / viewH;
  const buf = new Uint8ClampedArray(w * h * 4);

  for (const shape of shapes) {
    const edges = [];
    let minShapeY = Infinity;
    let maxShapeY = -Infinity;
    let bboxMinX = Infinity;
    let bboxMinY = Infinity;
    let bboxMaxX = -Infinity;
    let bboxMaxY = -Infinity;
    for (const poly of shape.subpaths) {
      for (let i = 0; i < poly.length; i++) {
        const [x1, y1] = poly[i];
        const [x2, y2] = poly[(i + 1) % poly.length];
        bboxMinX = Math.min(bboxMinX, x1);
        bboxMinY = Math.min(bboxMinY, y1);
        bboxMaxX = Math.max(bboxMaxX, x1);
        bboxMaxY = Math.max(bboxMaxY, y1);
        if (y1 === y2) continue;
        edges.push([x1, y1, x2, y2]);
        minShapeY = Math.min(minShapeY, y1, y2);
        maxShapeY = Math.max(maxShapeY, y1, y2);
      }
    }
    if (!edges.length) continue;
    const bbox = {
      minX: bboxMinX,
      minY: bboxMinY,
      width: bboxMaxX - bboxMinX,
      height: bboxMaxY - bboxMinY,
    };

    const firstRow = Math.max(0, Math.floor((minShapeY - minY) * scaleY));
    const lastRow = Math.min(h - 1, Math.ceil((maxShapeY - minY) * scaleY));
    const crossings = [];

    for (let py = firstRow; py <= lastRow; py++) {
      const vy = (py + 0.5) / scaleY + minY;
      crossings.length = 0;
      for (const [x1, y1, x2, y2] of edges) {
        if ((y1 <= vy && y2 > vy) || (y2 <= vy && y1 > vy)) {
          const t = (vy - y1) / (y2 - y1);
          crossings.push([x1 + t * (x2 - x1), y2 > y1 ? 1 : -1]);
        }
      }
      if (!crossings.length) continue;
      crossings.sort((a, b) => a[0] - b[0]);

      let winding = 0;
      let spanStart = 0;
      for (const [vx, dir] of crossings) {
        const prev = winding;
        winding += dir;
        if (prev === 0 && winding !== 0) {
          spanStart = vx;
        } else if (prev !== 0 && winding === 0) {
          const from = Math.max(0, Math.round((spanStart - minX) * scaleX));
          const to = Math.min(w, Math.round((vx - minX) * scaleX));
          const row = py * w * 4;
          for (let px = from; px < to; px++) {
            const idx = row + px * 4;
            const color = paintAt(shape.paint, (px + 0.5) / scaleX + minX, vy, bbox);
            buf[idx] = color[0];
            buf[idx + 1] = color[1];
            buf[idx + 2] = color[2];
            buf[idx + 3] = 255;
          }
        }
      }
    }
  }

  const out = Buffer.alloc(size * size * 4);
  const area = ss * ss;
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      let r = 0;
      let g = 0;
      let b = 0;
      let covered = 0;
      for (let sy = 0; sy < ss; sy++) {
        for (let sx = 0; sx < ss; sx++) {
          const idx = ((y * ss + sy) * w + (x * ss + sx)) * 4;
          if (buf[idx + 3]) {
            r += buf[idx];
            g += buf[idx + 1];
            b += buf[idx + 2];
            covered++;
          }
        }
      }
      const outIdx = (y * size + x) * 4;
      if (covered) {
        out[outIdx] = Math.round(r / covered);
        out[outIdx + 1] = Math.round(g / covered);
        out[outIdx + 2] = Math.round(b / covered);
      }
      out[outIdx + 3] = Math.round((covered * 255) / area);
    }
  }
  return out;
}

/**
 * Center the drawing inside a square canvas so a wide logo is never stretched.
 * A fraction below 1 adds breathing room (used by Android adaptive icons and
 * store artwork). A fraction of 0.66 keeps the artwork inside the ~72dp
 * adaptive-icon keyhole.
 */
function squareViewBox(logo, fraction = 1) {
  const side = Math.max(logo.viewW, logo.viewH) / fraction;
  return {
    ...logo,
    minX: logo.minX - (side - logo.viewW) / 2,
    minY: logo.minY - (side - logo.viewH) / 2,
    viewW: side,
    viewH: side,
  };
}

function roundedRectSubpath(x, y, width, height, radius) {
  const r = Math.min(radius, width / 2, height / 2);
  if (!(r > 0)) return [[[x, y], [x + width, y], [x + width, y + height], [x, y + height]]];
  const points = [];
  const arc = (cx, cy, start) => {
    const step = Math.PI / 2 / 8;
    for (let a = start; a <= start + Math.PI / 2 + 1e-9; a += step) {
      points.push([cx + r * Math.cos(a), cy + r * Math.sin(a)]);
    }
  };
  arc(x + width - r, y + r, -Math.PI / 2);
  arc(x + width - r, y + height - r, 0);
  arc(x + r, y + height - r, Math.PI / 2);
  arc(x + r, y + r, Math.PI);
  return [points];
}

function withBackground(logo, color) {
  return {
    ...logo,
    shapes: [
      {
        paint: { color },
        subpaths: [
          [
            [logo.minX, logo.minY],
            [logo.minX + logo.viewW, logo.minY],
            [logo.minX + logo.viewW, logo.minY + logo.viewH],
            [logo.minX, logo.minY + logo.viewH],
          ],
        ],
      },
      ...logo.shapes,
    ],
  };
}

/**
 * Build a pure-SVG dark-native splash mark from the canonical logo.svg:
 * - No white background box (transparent canvas)
 * - Outlines & antennae recolored to crisp off-white (#F5F3FF)
 * - Wings tinted softly translucent white so they float cleanly on dark bg
 * - Lightning stinger uses the vibrant brand gradient
 * - Generous safe-area padding (`fraction`) so wings never clip on iOS or Android
 */
function buildDarkSplashSvg(source, { size = 120, fraction = 0.68 } = {}) {
  const viewBox = (source.match(/viewBox\s*=\s*"([^"]*)"/)?.[1] ?? '0 0 199.926 134.35')
    .trim()
    .split(/[\s,]+/)
    .map(Number);
  const [minX, minY, viewW, viewH] = viewBox.length === 4 ? viewBox : [0, 0, viewBox[2], viewBox[3]];
  const side = Math.max(viewW, viewH) / fraction;
  const canvasX = minX - (side - viewW) / 2;
  const canvasY = minY - (side - viewH) / 2;

  let inner = source
    .replace(/^[\s\S]*?<svg\b[^>]*>/, '')
    .replace(/<\/svg>\s*$/, '');

  // Recolor dark-native classes: crisp light outlines, translucent wings
  inner = inner
    .replace(/\.cls-2\{fill:#ffffff\}/, '.cls-2{fill:#ffffff;fill-opacity:0.16}')
    .replace(/\.cls-3\{fill:#000000\}/, '.cls-3{fill:#f5f3ff}');

  // Highlight the lightning stinger with the brand gradient & keep wallet button crisp white
  inner = inner
    .replace(
      /(<path d="M84\.548 134\.35[^"]*"\s+)class="cls-3"/,
      '$1class="cls-1"',
    )
    .replace(
      /(<circle cx="116\.869" cy="51\.504" r="6\.481"\s+)class="cls-2"/,
      '$1fill="#ffffff"',
    );

  return `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="${canvasX} ${canvasY} ${side} ${side}" role="img" aria-labelledby="splashLogoTitle">
  <title id="splashLogoTitle">PocketZap</title>
  <svg x="${minX}" y="${minY}" width="${viewW}" height="${viewH}" viewBox="${viewBox.join(' ')}">
${inner}
  </svg>
</svg>
`;
}

/**
 * Build a pure Android VectorDrawable (108dp × 108dp) for the cold-start
 * splash screen. Uses 0.60 framing so the bee wings stay comfortably inside
 * Android 12+'s circular splash icon mask with zero clipping.
 */
function buildAndroidSplashVectorXml(source, { fraction = 0.60 } = {}) {
  const viewBox = (source.match(/viewBox\s*=\s*"([^"]*)"/)?.[1] ?? '0 0 199.926 134.35')
    .trim()
    .split(/[\s,]+/)
    .map(Number);
  const [minX, minY, viewW, viewH] = viewBox.length === 4 ? viewBox : [0, 0, viewBox[2], viewBox[3]];
  const side = Math.max(viewW, viewH) / fraction;
  const tx = (side - viewW) / 2 - minX;
  const ty = (side - viewH) / 2 - minY;

  const paths = [];
  const tagRe = /<(path|circle)\b([^>]*)\/?>/gi;
  let match;
  while ((match = tagRe.exec(source))) {
    const tag = match[1].toLowerCase();
    const attrs = {};
    for (const a of match[2].matchAll(/([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"/g)) {
      attrs[a[1]] = a[2];
    }
    const cls = attrs.class ?? '';
    if (tag === 'circle') {
      const cx = parseFloat(attrs.cx ?? '0');
      const cy = parseFloat(attrs.cy ?? '0');
      const r = parseFloat(attrs.r ?? '0');
      const d = `M${(cx - r).toFixed(3)},${cy.toFixed(3)} a${r.toFixed(3)},${r.toFixed(3)} 0 1,0 ${(r * 2).toFixed(3)},0 a${r.toFixed(3)},${r.toFixed(3)} 0 1,0 ${(-r * 2).toFixed(3)},0 Z`;
      paths.push(`        <path android:fillColor="#FFFFFFFF" android:pathData="${d}" />`);
    } else if (attrs.d) {
      let fill = '#FFF5F3FF';
      if (cls === 'cls-1' || cls === 'cls-4' || attrs.d.startsWith('M84.548 134.35')) {
        fill = '#FFF59F10';
      } else if (cls === 'cls-2') {
        fill = '#29FFFFFF';
      }
      paths.push(`        <path android:fillColor="${fill}" android:pathData="${attrs.d}" />`);
    }
  }

  return `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="${side.toFixed(3)}"
    android:viewportHeight="${side.toFixed(3)}">
    <group
        android:translateX="${tx.toFixed(3)}"
        android:translateY="${ty.toFixed(3)}">
${paths.join('\n')}
    </group>
</vector>
`;
}

/**
 * Split the canonical logo into two transparent RGBA layers for desktop egui:
 * - body: wallet body + clasp + lightning stinger (pure white alpha mask so egui
 *         can tint it dynamically with the active theme accent color)
 * - frame: crisp off-white outlines/antennae + soft translucent wings + white dot
 */
function buildDynamicSplashLayers(logo, fraction = 0.78) {
  const framed = squareViewBox(logo, fraction);
  const bodyShapes = [];
  const frameShapes = [];

  for (let idx = 0; idx < framed.shapes.length; idx++) {
    const shape = framed.shapes[idx];
    const isGradient = Boolean(shape.paint.gradient);
    const color = shape.paint.color;
    const isBlack = color && color[0] === 0 && color[1] === 0 && color[2] === 0;
    const isWhite = color && color[0] === 255 && color[1] === 255 && color[2] === 255;
    // Shape index 12 in logo.svg is the lightning stinger (black path right after hex outline)
    const isStinger = idx === 12 && isBlack;
    // Shape index 15 is the wallet button circle
    const isButtonDot = idx === 15 && isWhite;

    if (isGradient || isStinger) {
      bodyShapes.push({ ...shape, paint: { color: [255, 255, 255] } });
    } else if (isButtonDot) {
      frameShapes.push({ ...shape, paint: { color: [255, 255, 255] } });
    } else if (isWhite) {
      // Soft translucent wings (approx 18% opacity over dark background)
      frameShapes.push({ ...shape, paint: { color: [64, 58, 82] } });
    } else if (isBlack) {
      frameShapes.push({ ...shape, paint: { color: [245, 243, 255] } });
    }
  }

  return {
    body: { ...framed, shapes: bodyShapes },
    frame: { ...framed, shapes: frameShapes },
  };
}

function rasterize(size, logo, fraction = 1, opaque = false) {
  return encodePng(size, rasterizeRgba(size, squareViewBox(logo, fraction)), opaque);
}

function rasterizeOpaque(size, logo, fraction = 1) {
  return rasterize(size, logo, fraction, true);
}

function writeFile(file, data) {
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, data);
}

// ---- PNG encoder ----------------------------------------------------------

function crc32(buf) {
  let c = ~0;
  for (let i = 0; i < buf.length; i++) {
    c ^= buf[i];
    for (let k = 0; k < 8; k++) c = (c >>> 1) ^ (0xedb88320 & -(c & 1));
  }
  return ~c >>> 0;
}

function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, 'ascii');
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([len, typeBuf, data, crc]);
}

function encodePng(size, rgba, opaque = false) {
  const channels = opaque ? 3 : 4;
  const rowBytes = size * channels;
  const raw = Buffer.alloc((rowBytes + 1) * size);
  for (let y = 0; y < size; y++) {
    const rowStart = y * (rowBytes + 1);
    raw[rowStart] = 0; // filter: none
    for (let x = 0; x < size; x++) {
      const src = (y * size + x) * 4;
      const dst = rowStart + 1 + x * channels;
      raw[dst] = rgba[src];
      raw[dst + 1] = rgba[src + 1];
      raw[dst + 2] = rgba[src + 2];
      if (!opaque) raw[dst + 3] = rgba[src + 3];
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(size, 0);
  ihdr.writeUInt32BE(size, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = opaque ? 2 : 6; // RGB or RGBA
  const sig = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  return Buffer.concat([
    sig,
    chunk('IHDR', ihdr),
    chunk('IDAT', deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

// ---- main -----------------------------------------------------------------

const logoSvgContent = readFileSync(logoFile, 'utf8');
const logo = parseSvg(logoSvgContent);
if (!logo.shapes.length) {
  console.error(`No drawable shapes found in ${sharedIconsDir}`);
  process.exit(1);
}

/**
 * Wrap the canonical logo in a square SVG so the mark stays centered without
 * stretching. Used for the favicon and the square PWA/app mark.
 */
function squareLogoSvg(source, { background, fraction = 0.8, plateInset = 0.03, radius = 0.22 }) {
  const viewBox = (source.match(/viewBox\s*=\s*"([^"]*)"/)?.[1] ?? '0 0 100 100')
    .trim()
    .split(/[\s,]+/)
    .map(Number);
  const [minX, minY, viewW, viewH] = viewBox.length === 4 ? viewBox : [0, 0, viewBox[2], viewBox[3]];
  const side = Math.max(viewW, viewH) / fraction;
  const canvasX = minX - (side - viewW) / 2;
  const canvasY = minY - (side - viewH) / 2;
  const inset = side * plateInset;
  const plateSize = side - inset * 2;
  const inner = source
    .replace(/^[\s\S]*?<svg\b[^>]*>/, '')
    .replace(/<\/svg>\s*$/, '');
  const plate = background
    ? `<rect x="${canvasX + inset}" y="${canvasY + inset}" width="${plateSize}" height="${plateSize}" rx="${plateSize * radius}" fill="${background}"/>`
    : '';
  return `<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" viewBox="${canvasX} ${canvasY} ${side} ${side}" role="img" aria-labelledby="logoTitle">
  <title id="logoTitle">PocketZap</title>
  ${plate}
  <svg x="${minX}" y="${minY}" width="${viewW}" height="${viewH}" viewBox="${viewBox.join(' ')}">
${inner}
  </svg>
</svg>
`;
}

// Store icons must be full-bleed and opaque (iOS rejects alpha, and maskable
// PWA icons need an opaque safe area), so paint a light base behind the logo.
const appIconLogo = withBackground(squareViewBox(logo, 0.86), [255, 255, 255]);

// Adaptive monochrome icons read best as the logo's line work: reuse the black
// outlines and recolor them white. Fall back to a full white silhouette when a
// logo has no black paths.
const outlineShapes = logo.shapes.filter((shape) => {
  const color = shape.paint.color;
  return color && color[0] === 0 && color[1] === 0 && color[2] === 0;
});
const monochromeLogo = {
  ...logo,
  shapes: (outlineShapes.length ? outlineShapes : logo.shapes).map((shape) => ({
    ...shape,
    paint: { color: [255, 255, 255] },
  })),
};
const darkSplashSvg = buildDarkSplashSvg(logoSvgContent, { size: 120, fraction: 0.68 });
const androidSplashVectorXml = buildAndroidSplashVectorXml(logoSvgContent, { fraction: 0.60 });
const dynamicSplashLayers = buildDynamicSplashLayers(logo, 0.78);

// ---- Web / PWA ------------------------------------------------------------

mkdirSync(webIconsDir, { recursive: true });
writeFile(join(webIconsDir, 'logo.svg'), logoSvgContent);
writeFile(join(webIconsDir, 'logo-splash.svg'), darkSplashSvg);
const squareMarkSvg = squareLogoSvg(logoSvgContent, { background: '#ffffff' });
writeFile(join(webIconsDir, 'logo-mark.svg'), squareMarkSvg);
writeFile(join(webIconsDir, 'logo-icon.svg'), squareMarkSvg);
writeFile(join(sharedIconsDir, 'logo-mark.svg'), squareMarkSvg);
writeFile(join(sharedIconsDir, 'logo-icon.svg'), squareMarkSvg);
writeFile(join(sharedIconsDir, 'logo-splash.svg'), darkSplashSvg);
writeFile(join(sharedIconsDir, 'icon-512.png'), rasterizeOpaque(512, appIconLogo));

for (const size of SIZES) {
  writeFile(join(webIconsDir, `icon-${size}.png`), rasterizeOpaque(size, appIconLogo));
}
console.log(`wrote ${SIZES.length} PWA icons + logo SVGs -> ${webIconsDir}`);

// ---- Android --------------------------------------------------------------

const androidRes = join(repoRoot, 'apps', 'android', 'app', 'src', 'main', 'res');
const androidUiRes = join(
  repoRoot,
  'apps',
  'android',
  'core',
  'ui',
  'src',
  'main',
  'res',
);
const androidDensities = [
  ['mdpi', 1],
  ['hdpi', 1.5],
  ['xhdpi', 2],
  ['xxhdpi', 3],
  ['xxxhdpi', 4],
];

for (const [density, scale] of androidDensities) {
  const dir = join(androidRes, `mipmap-${density}`);
  const legacy = Math.round(48 * scale);
  const adaptive = Math.round(108 * scale);
  writeFile(join(dir, 'ic_launcher.png'), rasterizeOpaque(legacy, appIconLogo));
  writeFile(join(dir, 'ic_launcher_round.png'), rasterizeOpaque(legacy, appIconLogo));
  writeFile(
    join(dir, 'ic_launcher_foreground.png'),
    rasterize(adaptive, logo, 0.66),
  );
  writeFile(
    join(dir, 'ic_launcher_monochrome.png'),
    rasterize(adaptive, monochromeLogo, 0.66),
  );
}

const adaptiveIcon = `<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
`;
for (const name of ['ic_launcher.xml', 'ic_launcher_round.xml']) {
  writeFile(join(androidRes, 'mipmap-anydpi-v26', name), adaptiveIcon);
}

writeFile(
  join(androidRes, 'values', 'colors.xml'),
  `<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">#FFFFFF</color>
    <color name="pz_splash_background">#0B0912</color>
</resources>
`,
);

writeFile(
  join(androidRes, 'drawable', 'pz_splash_background.xml'),
  `<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@color/pz_splash_background" />
    <item
        android:width="120dp"
        android:height="120dp"
        android:drawable="@drawable/pz_splash_logo"
        android:gravity="center" />
</layer-list>
`,
);

rmSync(join(androidUiRes, 'drawable-nodpi', 'pz_splash_logo.png'), { force: true });
writeFile(
  join(androidUiRes, 'drawable', 'pz_splash_logo.xml'),
  androidSplashVectorXml,
);
console.log(`wrote Android launcher + adaptive + vector splash assets`);

// ---- iOS ------------------------------------------------------------------

const iosAssets = join(repoRoot, 'apps', 'ios', 'PocketZapApp', 'Assets.xcassets');
const appIconSet = join(iosAssets, 'AppIcon.appiconset');
const splashImageSet = join(iosAssets, 'SplashLogo.imageset');
const launchColors = join(iosAssets, 'LaunchBackground.colorset');
const coreUiResources = join(
  repoRoot,
  'apps',
  'ios',
  'Packages',
  'PocketZapKit',
  'Sources',
  'CoreUI',
  'Resources',
);

writeFile(
  join(iosAssets, 'Contents.json'),
  `${JSON.stringify({ info: { author: 'xcode', version: 1 } }, null, 2)}\n`,
);

const appIconSpecs = [
  ['AppIcon-20@2x.png', 40, 'iphone', '2x', '20x20'],
  ['AppIcon-20@3x.png', 60, 'iphone', '3x', '20x20'],
  ['AppIcon-29@2x.png', 58, 'iphone', '2x', '29x29'],
  ['AppIcon-29@3x.png', 87, 'iphone', '3x', '29x29'],
  ['AppIcon-40@2x.png', 80, 'iphone', '2x', '40x40'],
  ['AppIcon-40@3x.png', 120, 'iphone', '3x', '40x40'],
  ['AppIcon-60@2x.png', 120, 'iphone', '2x', '60x60'],
  ['AppIcon-60@3x.png', 180, 'iphone', '3x', '60x60'],
  ['AppIcon-76.png', 76, 'ipad', '1x', '76x76'],
  ['AppIcon-76@2x.png', 152, 'ipad', '2x', '76x76'],
  ['AppIcon-83.5@2x.png', 167, 'ipad', '2x', '83.5x83.5'],
  ['AppIcon-1024.png', 1024, 'ios-marketing', '1x', '1024x1024'],
];
for (const [name, size] of appIconSpecs) {
  writeFile(join(appIconSet, name), rasterizeOpaque(size, appIconLogo));
}
writeFile(
  join(appIconSet, 'Contents.json'),
  `${JSON.stringify(
    {
      images: appIconSpecs.map(([filename, , idiom, scale, size]) => ({
        filename,
        idiom,
        scale,
        size,
      })),
      info: { author: 'xcode', version: 1 },
    },
    null,
    2,
  )}\n`,
);

for (const legacyPng of ['SplashLogo.png', 'SplashLogo@2x.png', 'SplashLogo@3x.png']) {
  rmSync(join(splashImageSet, legacyPng), { force: true });
  rmSync(join(coreUiResources, legacyPng), { force: true });
}
writeFile(join(splashImageSet, 'SplashLogo.svg'), darkSplashSvg);
writeFile(
  join(splashImageSet, 'Contents.json'),
  `${JSON.stringify(
    {
      images: [
        { filename: 'SplashLogo.svg', idiom: 'universal' },
      ],
      info: { author: 'xcode', version: 1 },
      properties: {
        'preserves-vector-representation': true,
      },
    },
    null,
    2,
  )}\n`,
);

writeFile(
  join(launchColors, 'Contents.json'),
  `${JSON.stringify(
    {
      colors: [
        {
          color: {
            'color-space': 'srgb',
            components: { alpha: '1.000', blue: '0x12', green: '0x09', red: '0x0B' },
          },
          idiom: 'universal',
        },
      ],
      info: { author: 'xcode', version: 1 },
    },
    null,
    2,
  )}\n`,
);
console.log(`wrote iOS AppIcon, splash image set, and launch color`);

// ---- macOS ----------------------------------------------------------------

if (process.platform === 'darwin') {
  const macResources = join(
    repoRoot,
    'apps',
    'macos',
    'Sources',
    'PocketZapMacOS',
    'Resources',
  );
  const iconRoot = mkdtempSync(join(tmpdir(), 'pocketzap-icon-'));
  const iconset = join(iconRoot, 'AppIcon.iconset');
  const macIconSpecs = [
    ['icon_16x16.png', 16],
    ['icon_16x16@2x.png', 32],
    ['icon_32x32.png', 32],
    ['icon_32x32@2x.png', 64],
    ['icon_128x128.png', 128],
    ['icon_128x128@2x.png', 256],
    ['icon_256x256.png', 256],
    ['icon_256x256@2x.png', 512],
    ['icon_512x512.png', 512],
    ['icon_512x512@2x.png', 1024],
  ];
  for (const [name, size] of macIconSpecs) {
    writeFile(join(iconset, name), rasterizeOpaque(size, appIconLogo));
  }
  const icns = join(macResources, 'AppIcon.icns');
  mkdirSync(dirname(icns), { recursive: true });
  try {
    execFileSync('iconutil', ['-c', 'icns', iconset, '-o', icns]);
    console.log(`wrote macOS AppIcon.icns`);
  } catch (error) {
    console.warn(`macOS AppIcon generation skipped: ${error.message}`);
  } finally {
    rmSync(iconRoot, { recursive: true, force: true });
  }
}

// ---- Desktop (Windows / Linux egui shell) ---------------------------------

const desktopAssets = join(repoRoot, 'apps', 'desktop-ui', 'assets');
writeFile(join(desktopAssets, 'pz_icon_256.rgba'), rasterizeRgba(256, appIconLogo));
writeFile(join(desktopAssets, 'pz_splash_body_256.rgba'), rasterizeRgba(256, dynamicSplashLayers.body));
writeFile(join(desktopAssets, 'pz_splash_frame_256.rgba'), rasterizeRgba(256, dynamicSplashLayers.frame));
console.log(`wrote desktop window icon + dynamic splash layers`);
