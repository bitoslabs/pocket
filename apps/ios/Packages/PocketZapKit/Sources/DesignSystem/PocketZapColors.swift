// Auto-generated from shared-resources/design-tokens.json — DO NOT EDIT BY HAND.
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
    public static let bg = pzDynamic(
        light: Color(red: 0.9608, green: 0.9529, blue: 0.9843),
        dark: Color(red: 0.0431, green: 0.0353, blue: 0.0706)
    )
    public static let surface = pzDynamic(
        light: Color(red: 1.0000, green: 1.0000, blue: 1.0000),
        dark: Color(red: 0.0824, green: 0.0627, blue: 0.1255)
    )
    public static let surface2 = pzDynamic(
        light: Color(red: 0.9451, green: 0.9255, blue: 0.9804),
        dark: Color(red: 0.1137, green: 0.0902, blue: 0.1608)
    )
    public static let surface3 = pzDynamic(
        light: Color(red: 0.9020, green: 0.8667, blue: 0.9608),
        dark: Color(red: 0.1451, green: 0.1216, blue: 0.2078)
    )
    public static let border = pzDynamic(
        light: Color(red: 0.8510, green: 0.8157, blue: 0.9255),
        dark: Color(red: 0.1647, green: 0.1373, blue: 0.2510)
    )
    public static let borderSoft = pzDynamic(
        light: Color(red: 0.9098, green: 0.8824, blue: 0.9608),
        dark: Color(red: 0.1333, green: 0.1098, blue: 0.2000)
    )
    public static let text = pzDynamic(
        light: Color(red: 0.1059, green: 0.0863, blue: 0.1882),
        dark: Color(red: 0.9373, green: 0.9176, blue: 0.9686)
    )
    public static let text2 = pzDynamic(
        light: Color(red: 0.2941, green: 0.2588, blue: 0.3961),
        dark: Color(red: 0.7255, green: 0.6902, blue: 0.8000)
    )
    public static let muted = pzDynamic(
        light: Color(red: 0.5216, green: 0.4863, blue: 0.6196),
        dark: Color(red: 0.4902, green: 0.4510, blue: 0.5882)
    )
    /// Driven by the native appearance settings at runtime.
    public static var accent: Color { PocketZapAccentRuntime.color }
    public static let zap = pzDynamic(
        light: Color(red: 0.9608, green: 0.6196, blue: 0.0431),
        dark: Color(red: 1.0000, green: 0.7608, blue: 0.2941)
    )
    public static let income = pzDynamic(
        light: Color(red: 0.1333, green: 0.7725, blue: 0.3686),
        dark: Color(red: 0.2902, green: 0.8706, blue: 0.5020)
    )
    public static let expense = pzDynamic(
        light: Color(red: 0.9373, green: 0.2667, blue: 0.2667),
        dark: Color(red: 0.9725, green: 0.4431, blue: 0.4431)
    )
    /// Legacy aliases (computed so they follow light/dark + accent changes).
    public static var primary: Color { accent }
    public static var surfaceDark: Color { bg }
    public static var cardDark: Color { surface }
}

public enum PocketZapSpacing {
    public static let xs: CGFloat = 4
    public static let sm: CGFloat = 8
    public static let md: CGFloat = 12
    public static let base: CGFloat = 16
    public static let lg: CGFloat = 20
    public static let xl: CGFloat = 24
    public static let xxl: CGFloat = 32
}

public enum PocketZapRadius {
    public static let xs: CGFloat = 4
    public static let sm: CGFloat = 8
    public static let md: CGFloat = 10
    public static let button: CGFloat = 12
    public static let input: CGFloat = 12
    public static let xl: CGFloat = 14
    public static let card: CGFloat = 18
    public static let modal: CGFloat = 22
}
