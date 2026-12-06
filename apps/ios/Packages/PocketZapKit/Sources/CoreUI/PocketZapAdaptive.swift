import SwiftUI
import DesignSystem

/// Adaptive layout posture for iOS, iPadOS Split View, macOS, and foldable/compact screens.
public enum PocketZapLayoutMode: Sendable, Equatable {
    case coverCompact
    case phoneStandard
    case twoPane
}

private struct PocketZapLayoutModeKey: EnvironmentKey {
    static let defaultValue: PocketZapLayoutMode = .phoneStandard
}

public extension EnvironmentValues {
    var pocketZapLayoutMode: PocketZapLayoutMode {
        get { self[PocketZapLayoutModeKey.self] }
        set { self[PocketZapLayoutModeKey.self] = newValue }
    }
}

/// Measures container geometry & horizontal size class and propagates
/// `pocketZapLayoutMode` (plus automatic `pocketZapCompact` when narrow).
public struct PocketZapAdaptiveContainer<Content: View>: View {
    @Environment(\.pocketZapCompact) private var userCompact
    #if os(iOS)
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    #endif
    private let content: (PocketZapLayoutMode) -> Content

    public init(@ViewBuilder content: @escaping (PocketZapLayoutMode) -> Content) {
        self.content = content
    }

    public var body: some View {
        GeometryReader { proxy in
            let mode = resolveMode(size: proxy.size)
            content(mode)
                .frame(width: proxy.size.width, height: proxy.size.height)
                .environment(\.pocketZapLayoutMode, mode)
                .environment(\.pocketZapCompact, userCompact || mode == .coverCompact)
        }
    }

    private func resolveMode(size: CGSize) -> PocketZapLayoutMode {
        if size.width < 340 || size.height < 420 {
            return .coverCompact
        }
        #if os(iOS)
        if horizontalSizeClass == .regular && size.width >= 600 {
            return .twoPane
        }
        #endif
        if size.width >= 680 {
            return .twoPane
        }
        return .phoneStandard
    }
}

/// Two-pane split container when `pocketZapLayoutMode == .twoPane`.
public struct PocketZapTwoPane<Primary: View, Secondary: View>: View {
    @Environment(\.pocketZapLayoutMode) private var layoutMode
    private let spacing: CGFloat
    private let primary: () -> Primary
    private let secondary: () -> Secondary

    public init(
        spacing: CGFloat = PocketZapSpacing.xl,
        @ViewBuilder primary: @escaping () -> Primary,
        @ViewBuilder secondary: @escaping () -> Secondary
    ) {
        self.spacing = spacing
        self.primary = primary
        self.secondary = secondary
    }

    public var body: some View {
        if layoutMode == .twoPane {
            HStack(alignment: .top, spacing: spacing) {
                primary()
                    .frame(maxWidth: .infinity, alignment: .topLeading)
                secondary()
                    .frame(maxWidth: .infinity, alignment: .topLeading)
            }
        } else {
            primary()
        }
    }
}
