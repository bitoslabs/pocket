import SwiftUI

/// Layered visual language built on the canonical PocketZap tokens.
/// Keeps the brand palette intact while giving native surfaces depth.
public enum PocketZapTheme {
    public static let cardRadius: CGFloat = 20
    public static let heroRadius: CGFloat = 24
    public static let tileRadius: CGFloat = 14
    public static let controlRadius: CGFloat = 14
    public static let hairline: CGFloat = 1

    public static let cardGradient = LinearGradient(
        colors: [PocketZapColors.surface, PocketZapColors.surface2],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    public static let heroGradient = LinearGradient(
        colors: [
            Color(red: 0.506, green: 0.322, blue: 0.941),
            Color(red: 0.353, green: 0.192, blue: 0.784),
        ],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    public static let accentGradient = LinearGradient(
        colors: [
            Color(red: 0.663, green: 0.475, blue: 1.000),
            PocketZapColors.accent,
        ],
        startPoint: .topLeading,
        endPoint: .bottomTrailing
    )

    public static let cardShadow = Color.black.opacity(0.32)
    public static let heroShadow = PocketZapColors.accent.opacity(0.28)
}

public extension View {
    /// Standard layered card surface used across every native screen.
    func pocketZapCard(padding: CGFloat = 18) -> some View {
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
            .shadow(color: PocketZapTheme.cardShadow, radius: 18, x: 0, y: 10)
    }

    /// Compact, raised surface for stat tiles and inline groups.
    func pocketZapTile(tint: Color = PocketZapColors.accent, padding: CGFloat = 12) -> some View {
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
