import SwiftUI
import DesignSystem

/// Smooth diagonal shimmer overlay aligned with PocketZap's light/dark surface
/// palette. Respects the user's Reduce Motion preference.
public struct PocketZapShimmerModifier: ViewModifier {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var phase: CGFloat = -1.2

    private let active: Bool
    private let onAccent: Bool

    public init(active: Bool = true, onAccent: Bool = false) {
        self.active = active
        self.onAccent = onAccent
    }

    public func body(content: Content) -> some View {
        if !active || reduceMotion {
            content
        } else {
            content
                .overlay {
                    GeometryReader { proxy in
                        let width = max(proxy.size.width, 1)
                        LinearGradient(
                            colors: shimmerColors,
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                        .frame(width: width * 1.4)
                        .offset(x: phase * width * 1.4)
                    }
                    .allowsHitTesting(false)
                }
                .clipped()
                .onAppear {
                    phase = -1.2
                    withAnimation(
                        .linear(duration: 1.25)
                            .repeatForever(autoreverses: false)
                    ) {
                        phase = 1.2
                    }
                }
        }
    }

    private var shimmerColors: [Color] {
        if onAccent {
            return [
                .clear,
                .white.opacity(0.24),
                .clear,
            ]
        }
        return [
            .clear,
            PocketZapColors.surface3.opacity(0.75),
            .clear,
        ]
    }
}

public extension View {
    func pocketZapShimmer(active: Bool = true, onAccent: Bool = false) -> some View {
        modifier(PocketZapShimmerModifier(active: active, onAccent: onAccent))
    }
}

/// Reusable rounded skeleton bar for placeholder text, cards, and tiles.
public struct PocketZapSkeletonBlock: View {
    private let width: CGFloat?
    private let height: CGFloat
    private let cornerRadius: CGFloat
    private let onAccent: Bool

    public init(
        width: CGFloat? = nil,
        height: CGFloat = 14,
        cornerRadius: CGFloat? = nil,
        onAccent: Bool = false
    ) {
        self.width = width
        self.height = height
        self.cornerRadius = cornerRadius ?? (height / 2)
        self.onAccent = onAccent
    }

    public var body: some View {
        RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
            .fill(onAccent ? Color.white.opacity(0.18) : PocketZapColors.surface2)
            .frame(width: width, height: height)
            .frame(maxWidth: width == nil ? .infinity : nil, alignment: .leading)
            .pocketZapShimmer(onAccent: onAccent)
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
    }
}

/// Circular skeleton placeholder for icons and avatars.
public struct PocketZapSkeletonCircle: View {
    private let size: CGFloat
    private let onAccent: Bool

    public init(size: CGFloat, onAccent: Bool = false) {
        self.size = size
        self.onAccent = onAccent
    }

    public var body: some View {
        Circle()
            .fill(onAccent ? Color.white.opacity(0.18) : PocketZapColors.surface2)
            .frame(width: size, height: size)
            .pocketZapShimmer(onAccent: onAccent)
            .clipShape(Circle())
    }
}
