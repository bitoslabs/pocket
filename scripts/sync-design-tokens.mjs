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
    if (name === 'accent') {
      return [
        '    /// Driven by the native appearance settings at runtime.',
        '    public static var accent: Color { PocketZapAccentRuntime.color }',
      ].join('\n');
    }
    const lightHex = (tokens.colorsLight && tokens.colorsLight[name]) || hex;
    const dark = hexToRgbDoubles(hex);
    const light = hexToRgbDoubles(lightHex);
    return [
      `    public static let ${name} = pzDynamic(`,
      `        light: Color(red: ${light.r}, green: ${light.g}, blue: ${light.b}),`,
      `        dark: Color(red: ${dark.r}, green: ${dark.g}, blue: ${dark.b})`,
      '    )',
    ].join('\n');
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
#if canImport(UIKit)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

private func pzDynamic(light: Color, dark: Color) -> Color {
#if canImport(UIKit)
    return Color(UIColor { traits in
        traits.userInterfaceStyle == .dark ? UIColor(dark) : UIColor(light)
    })
#elseif canImport(AppKit)
    return Color(NSColor(name: nil) { appearance in
        let isDark = appearance.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua
        return isDark ? NSColor(dark) : NSColor(light)
    })
#else
    return dark
#endif
}

public enum PocketZapColors {
${swiftColors}
    /// Legacy aliases (computed so they follow light/dark + accent changes).
    public static var primary: Color { accent }
    public static var surfaceDark: Color { bg }
    public static var cardDark: Color { surface }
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

const ktLightColors = Object.entries(tokens.colorsLight || tokens.colors)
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

object PocketZapColorsLight {
${ktLightColors}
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
