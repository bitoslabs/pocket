import SwiftUI
import Foundation
#if canImport(UIKit)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

// MARK: - Appearance model

public enum PocketZapThemeMode: String, CaseIterable, Identifiable {
    case system
    case light
    case dark

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .system: return "System"
        case .light: return "Light"
        case .dark: return "Dark"
        }
    }

    public var systemImage: String {
        switch self {
        case .system: return "circle.lefthalf.filled"
        case .light: return "sun.max.fill"
        case .dark: return "moon.fill"
        }
    }
}

public enum PocketZapFontStyle: String, CaseIterable, Identifiable {
    case system
    case serif
    case mono
    case playful

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .system: return "System"
        case .serif: return "Serif"
        case .mono: return "Mono"
        case .playful: return "Playful"
        }
    }

    public var design: Font.Design {
        switch self {
        case .system: return .default
        case .serif: return .serif
        case .mono: return .monospaced
        case .playful: return .rounded
        }
    }
}

public enum PocketZapTextSize: String, CaseIterable, Identifiable {
    case small
    case regular
    case large

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .small: return "A-"
        case .regular: return "A"
        case .large: return "A+"
        }
    }

    public var dynamicTypeSize: DynamicTypeSize {
        switch self {
        case .small: return .small
        case .regular: return .large
        case .large: return .xLarge
        }
    }
}

public struct PocketZapAccentPreset: Identifiable, Hashable, Sendable {
    public let name: String
    public let hex: String

    public var id: String { hex }

    public init(name: String, hex: String) {
        self.name = name
        self.hex = hex
    }
}

public enum PocketZapAccents {
    public static let defaultHex = "#F7931A"

    /// Curated, hue-ordered palette shared with the Android theme picker.
    public static let presets: [PocketZapAccentPreset] = [
        PocketZapAccentPreset(name: "Violet", hex: "#8B5CF6"),
        PocketZapAccentPreset(name: "Indigo", hex: "#6366F1"),
        PocketZapAccentPreset(name: "Blue", hex: "#3B82F6"),
        PocketZapAccentPreset(name: "Cyan", hex: "#22D3EE"),
        PocketZapAccentPreset(name: "Teal", hex: "#14B8A6"),
        PocketZapAccentPreset(name: "Emerald", hex: "#22C55E"),
        PocketZapAccentPreset(name: "Lime", hex: "#84CC16"),
        PocketZapAccentPreset(name: "Amber", hex: "#F59E0B"),
        PocketZapAccentPreset(name: "Orange", hex: "#F7931A"),
        PocketZapAccentPreset(name: "Rose", hex: "#F43F5E"),
        PocketZapAccentPreset(name: "Pink", hex: "#EC4899"),
        PocketZapAccentPreset(name: "Red", hex: "#EF4444"),
        PocketZapAccentPreset(name: "Brown", hex: "#A16207"),
        PocketZapAccentPreset(name: "Slate", hex: "#64748B"),
    ]
}

/// Runtime accent bridge so the generated token file (`PocketZapColors.accent`)
/// can follow the user's choice without rebuilding every screen.
public enum PocketZapAccentRuntime {
    nonisolated(unsafe) public static var hex = PocketZapAccents.defaultHex

    public static var color: Color {
        Color(hex: hex) ?? Color(red: 0.969, green: 0.576, blue: 0.102)
    }

    public static var deep: Color {
        blend(hex, red: 0, green: 0, blue: 0, amount: 0.34)
    }

    public static var bright: Color {
        blend(hex, red: 255, green: 255, blue: 255, amount: 0.22)
    }

    private static func blend(
        _ hex: String,
        red target: Double,
        green targetG: Double,
        blue targetB: Double,
        amount: Double
    ) -> Color {
        var value = hex.trimmingCharacters(in: .whitespacesAndNewlines)
        if value.hasPrefix("#") { value.removeFirst() }
        guard value.count == 6, let rgb = UInt64(value, radix: 16) else {
            return color
        }
        let r = Double((rgb >> 16) & 0xFF)
        let g = Double((rgb >> 8) & 0xFF)
        let b = Double(rgb & 0xFF)
        let mix = { (from: Double, to: Double) in (from + (to - from) * amount) / 255.0 }
        return Color(red: mix(r, target), green: mix(g, targetG), blue: mix(b, targetB))
    }
}

// MARK: - Persistence

@MainActor
public final class PocketZapThemeStore: ObservableObject {
    @Published public var mode: PocketZapThemeMode {
        didSet { persist() }
    }
    @Published public var accentHex: String {
        didSet {
            PocketZapAccentRuntime.hex = accentHex
            persist()
        }
    }
    @Published public var font: PocketZapFontStyle {
        didSet { persist() }
    }
    @Published public var compact: Bool {
        didSet { persist() }
    }
    @Published public var textSize: PocketZapTextSize {
        didSet { persist() }
    }

    private let defaults: UserDefaults

    public init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        let storedMode = defaults.string(forKey: "app_theme") ?? PocketZapThemeMode.light.rawValue
        self.mode = PocketZapThemeMode(rawValue: storedMode) ?? .light
        let storedAccent = defaults.string(forKey: "app_accent") ?? PocketZapAccents.defaultHex
        self.accentHex = Color(hex: storedAccent) != nil
            ? storedAccent.uppercased()
            : PocketZapAccents.defaultHex
        let storedFont = defaults.string(forKey: "app_font") ?? PocketZapFontStyle.system.rawValue
        self.font = PocketZapFontStyle(rawValue: storedFont) ?? .system
        self.compact = defaults.bool(forKey: "app_compact")
        let storedTextSize = defaults.string(forKey: "app_text_size") ?? PocketZapTextSize.regular.rawValue
        self.textSize = PocketZapTextSize(rawValue: storedTextSize) ?? .regular

        if defaults.integer(forKey: "app_appearance_version") < 2 {
            if self.mode == .dark && self.accentHex.caseInsensitiveCompare("#8B5CF6") == .orderedSame {
                self.mode = .light
                self.accentHex = PocketZapAccents.defaultHex
                defaults.set(self.mode.rawValue, forKey: "app_theme")
                defaults.set(self.accentHex, forKey: "app_accent")
            }
            defaults.set(2, forKey: "app_appearance_version")
        }

        PocketZapAccentRuntime.hex = self.accentHex
    }

    public var colorScheme: ColorScheme? {
        switch mode {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }

    public var accent: Color { PocketZapAccentRuntime.color }

    public var fontDesign: Font.Design { font.design }

    private func persist() {
        defaults.set(mode.rawValue, forKey: "app_theme")
        defaults.set(accentHex, forKey: "app_accent")
        defaults.set(font.rawValue, forKey: "app_font")
        defaults.set(compact, forKey: "app_compact")
        defaults.set(textSize.rawValue, forKey: "app_text_size")
    }
}

// MARK: - Color helpers

public extension Color {
    init?(hex: String) {
        var value = hex.trimmingCharacters(in: .whitespacesAndNewlines)
        if value.hasPrefix("#") { value.removeFirst() }
        if value.count == 3 {
            value = value.map { "\($0)\($0)" }.joined()
        }
        guard value.count == 6, let rgb = UInt64(value, radix: 16) else {
            return nil
        }
        self.init(
            red: Double((rgb >> 16) & 0xFF) / 255.0,
            green: Double((rgb >> 8) & 0xFF) / 255.0,
            blue: Double(rgb & 0xFF) / 255.0
        )
    }

    /// Foreground color that stays legible when drawn on top of this fill.
    var pocketZapOnColor: Color {
        guard let hex = pocketZapHex,
              let rgb = UInt64(hex.dropFirst(), radix: 16) else {
            return .white
        }
        let red = Double((rgb >> 16) & 0xFF) / 255
        let green = Double((rgb >> 8) & 0xFF) / 255
        let blue = Double(rgb & 0xFF) / 255
        let luminance = 0.2126 * red + 0.7152 * green + 0.0722 * blue
        return luminance > 0.45 ? Color.black.opacity(0.78) : .white
    }

    var pocketZapHex: String? {
        #if canImport(UIKit)
        var r: CGFloat = 0
        var g: CGFloat = 0
        var b: CGFloat = 0
        var a: CGFloat = 0
        guard UIColor(self).getRed(&r, green: &g, blue: &b, alpha: &a) else {
            return nil
        }
        return String(format: "#%02X%02X%02X", Int(r * 255), Int(g * 255), Int(b * 255))
        #elseif canImport(AppKit)
        guard let color = NSColor(self).usingColorSpace(.sRGB) else {
            return nil
        }
        return String(
            format: "#%02X%02X%02X",
            Int(color.redComponent * 255),
            Int(color.greenComponent * 255),
            Int(color.blueComponent * 255)
        )
        #else
        return nil
        #endif
    }
}

// MARK: - Density

private struct PocketZapCompactKey: EnvironmentKey {
    static let defaultValue = false
}

public extension EnvironmentValues {
    var pocketZapCompact: Bool {
        get { self[PocketZapCompactKey.self] }
        set { self[PocketZapCompactKey.self] = newValue }
    }
}

// MARK: - Visual language

public enum PocketZapTheme {
    public static let cardRadius: CGFloat = 20
    public static let heroRadius: CGFloat = 24
    public static let tileRadius: CGFloat = 14
    public static let controlRadius: CGFloat = 14
    public static let hairline: CGFloat = 1

    public static var cardGradient: LinearGradient {
        LinearGradient(
            colors: [PocketZapColors.surface, PocketZapColors.surface2],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    public static var heroGradient: LinearGradient {
        LinearGradient(
            colors: [
                PocketZapAccentRuntime.bright,
                PocketZapAccentRuntime.deep,
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    public static var accentGradient: LinearGradient {
        LinearGradient(
            colors: [
                PocketZapAccentRuntime.bright,
                PocketZapAccentRuntime.color,
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }

    public static var cardShadow: Color {
        Color.black.opacity(0.20)
    }

    public static var heroShadow: Color {
        PocketZapAccentRuntime.color.opacity(0.30)
    }
}

public extension View {
    /// Standard layered card surface used across every native screen.
    func pocketZapCard(padding: CGFloat = PocketZapSpacing.lg) -> some View {
        self
            .padding(padding)
            .background(
                RoundedRectangle(cornerRadius: PocketZapTheme.cardRadius, style: .continuous)
                    .fill(PocketZapTheme.cardGradient)
            )
            .overlay(
                RoundedRectangle(cornerRadius: PocketZapTheme.cardRadius, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: PocketZapTheme.hairline)
            )
    }

    /// Compact, raised surface for stat tiles and inline groups.
    func pocketZapTile(tint: Color = PocketZapColors.accent, padding: CGFloat = PocketZapSpacing.md) -> some View {
        self
            .padding(padding)
            .background(
                RoundedRectangle(cornerRadius: PocketZapTheme.tileRadius, style: .continuous)
                    .fill(PocketZapColors.surface2.opacity(0.65))
            )
            .overlay(
                RoundedRectangle(cornerRadius: PocketZapTheme.tileRadius, style: .continuous)
                    .strokeBorder(tint.opacity(0.18), lineWidth: PocketZapTheme.hairline)
            )
    }
}
