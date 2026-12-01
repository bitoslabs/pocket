/**
 * Generate Swift (iOS/macOS) and Kotlin (Android) DesignSystem tokens from
 * shared-resources/design-tokens.json — single UX/UI source of truth.
 */

import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';

const root = process.cwd();
const tokens = JSON.parse(
  readFileSync(join(root, 'shared-resources', 'design-tokens.json'), 'utf8')
);

function hexToRgbDoubles(hex) {
  const clean = hex.replace('#', '');
  const r = (parseInt(clean.slice(0, 2), 16) / 255).toFixed(4);
  const g = (parseInt(clean.slice(2, 4), 16) / 255).toFixed(4);
  const b = (parseInt(clean.slice(4, 6), 16) / 255).toFixed(4);
  return { r, g, b };
}

function hexToKotlinArgb(hex) {
  return `0xFF${hex.replace('#', '').toUpperCase()}`;
}

// ---- Swift (PocketZapKit/DesignSystem) ------------------------------------

const swiftColors = Object.entries(tokens.colors)
  .map(([name, hex]) => {
    const { r, g, b } = hexToRgbDoubles(hex);
    return `    public static let ${name} = Color(red: ${r}, green: ${g}, blue: ${b})`;
  })
  .join('\n');

const swiftSpacing = Object.entries(tokens.spacing)
  .map(([name, val]) => `    public static let ${name}: CGFloat = ${val}`)
  .join('\n');

const swiftRadius = Object.entries(tokens.radius)
  .map(([name, val]) => `    public static let ${name}: CGFloat = ${val}`)
  .join('\n');

const swiftOut = `// Auto-generated from shared-resources/design-tokens.json — DO NOT EDIT BY HAND.
import SwiftUI

public enum PocketZapColors {
${swiftColors}
    /// Legacy alias for accent
    public static let primary = accent
    public static let surfaceDark = bg
    public static let cardDark = surface
}

public enum PocketZapSpacing {
${swiftSpacing}
}

public enum PocketZapRadius {
${swiftRadius}
}
`;

const swiftPath = join(
  root,
  'apps/ios/Packages/PocketZapKit/Sources/DesignSystem/PocketZapColors.swift'
);
mkdirSync(dirname(swiftPath), { recursive: true });
writeFileSync(swiftPath, swiftOut);

// ---- Kotlin (:core:designsystem) ------------------------------------------

const ktColors = Object.entries(tokens.colors)
  .map(([name, hex]) => `    const val ${name}: Long = ${hexToKotlinArgb(hex)}L`)
  .join('\n');

const ktSpacing = Object.entries(tokens.spacing)
  .map(([name, val]) => `    const val ${name}: Int = ${val}`)
  .join('\n');

const ktRadius = Object.entries(tokens.radius)
  .map(([name, val]) => `    const val ${name}: Int = ${val}`)
  .join('\n');

const ktOut = `// Auto-generated from shared-resources/design-tokens.json — DO NOT EDIT BY HAND.
package space.bitos.pocketzap.core.designsystem

object PocketZapColors {
${ktColors}
}

object PocketZapSpacing {
${ktSpacing}
}

object PocketZapRadius {
${ktRadius}
}
`;

const ktPath = join(
  root,
  'apps/android/core/designsystem/src/main/java/space/bitos/pocketzap/core/designsystem/DesignTokens.kt'
);
mkdirSync(dirname(ktPath), { recursive: true });
writeFileSync(ktPath, ktOut);

console.log('Synced design tokens -> Swift (PocketZapKit) & Kotlin (:core:designsystem)');
