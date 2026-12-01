import SwiftUI
import DesignSystem

public struct PocketZapCard<Content: View>: View {
    private let content: Content
    @Environment(\.pocketZapCompact) private var compact

    public init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    public var body: some View {
        content.pocketZapCard(padding: compact ? 14 : 18)
    }
}

/// Accent gradient hero surface for the primary balance.
public struct PocketZapHeroCard<Content: View>: View {
    private let content: Content
    @Environment(\.pocketZapCompact) private var compact

    public init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    public var body: some View {
        content
            .padding(compact ? 16 : 20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                ZStack {
                    PocketZapTheme.heroGradient
                    Circle()
                        .fill(.white.opacity(0.16))
                        .frame(width: 220, height: 220)
                        .blur(radius: 44)
                        .offset(x: 130, y: -90)
                    Circle()
                        .fill(PocketZapColors.zap.opacity(0.20))
                        .frame(width: 160, height: 160)
                        .blur(radius: 40)
                        .offset(x: -120, y: 110)
                }
            )
            .clipShape(RoundedRectangle(cornerRadius: PocketZapTheme.heroRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: PocketZapTheme.heroRadius, style: .continuous)
                    .strokeBorder(.white.opacity(0.16), lineWidth: PocketZapTheme.hairline)
            )
            .shadow(color: PocketZapTheme.heroShadow, radius: 26, x: 0, y: 14)
    }
}
