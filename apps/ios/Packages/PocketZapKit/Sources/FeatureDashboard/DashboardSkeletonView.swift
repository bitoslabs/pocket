import SwiftUI
import DesignSystem
import CoreUI

/// Full Home Dashboard skeleton layout shown during initial load while the
/// Rust core initializes and computes the first snapshot.
struct DashboardSkeletonView: View {
    @Environment(\.pocketZapCompact) private var compact

    var body: some View {
        VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.md : PocketZapSpacing.xl) {
            balanceHeroSkeleton
            quickActionsSkeleton
            DashboardAnalyticsSkeletonCard()
            totalsSkeletonCard
            recentActivitySkeletonCard
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Loading home dashboard")
    }

    private var balanceHeroSkeleton: some View {
        PocketZapHeroCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                HStack {
                    PocketZapSkeletonBlock(width: 96, height: 12, onAccent: true)
                    Spacer()
                    PocketZapSkeletonBlock(width: 48, height: 12, onAccent: true)
                }
                PocketZapSkeletonBlock(width: 196, height: 38, cornerRadius: 10, onAccent: true)
                PocketZapSkeletonBlock(width: 144, height: 12, onAccent: true)
            }
        }
    }

    private var quickActionsSkeleton: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            ForEach(0..<3, id: \.self) { _ in
                PocketZapSkeletonBlock(height: 44, cornerRadius: PocketZapTheme.controlRadius)
                    .overlay(
                        RoundedRectangle(cornerRadius: PocketZapTheme.controlRadius, style: .continuous)
                            .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                    )
            }
        }
    }

    private var totalsSkeletonCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                VStack(alignment: .leading, spacing: 6) {
                    PocketZapSkeletonBlock(width: 72, height: 10)
                    PocketZapSkeletonBlock(width: 112, height: 18)
                    PocketZapSkeletonBlock(width: 180, height: 12)
                }
                ForEach(0..<2, id: \.self) { _ in
                    HStack(spacing: PocketZapSpacing.sm) {
                        ForEach(0..<2, id: \.self) { _ in
                            HStack(spacing: PocketZapSpacing.sm) {
                                PocketZapSkeletonCircle(size: 32)
                                VStack(alignment: .leading, spacing: 6) {
                                    PocketZapSkeletonBlock(width: 52, height: 10)
                                    PocketZapSkeletonBlock(width: 76, height: 14)
                                }
                                Spacer(minLength: 0)
                            }
                            .padding(compact ? PocketZapSpacing.sm : PocketZapSpacing.md)
                            .frame(maxWidth: .infinity)
                            .background(PocketZapColors.surface2.opacity(0.45))
                            .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.xl, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: PocketZapRadius.xl, style: .continuous)
                                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                            )
                        }
                    }
                }
            }
        }
    }

    private var recentActivitySkeletonCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                HStack {
                    VStack(alignment: .leading, spacing: 6) {
                        PocketZapSkeletonBlock(width: 56, height: 10)
                        PocketZapSkeletonBlock(width: 132, height: 18)
                    }
                    Spacer()
                    PocketZapSkeletonBlock(width: 48, height: 12)
                }
                .padding(.bottom, 4)

                ForEach(0..<3, id: \.self) { index in
                    HStack(spacing: PocketZapSpacing.sm) {
                        PocketZapSkeletonBlock(width: 34, height: 34, cornerRadius: 11)
                        VStack(alignment: .leading, spacing: 6) {
                            PocketZapSkeletonBlock(width: 130, height: 13)
                            PocketZapSkeletonBlock(width: 88, height: 10)
                        }
                        Spacer(minLength: 8)
                        VStack(alignment: .trailing, spacing: 5) {
                            PocketZapSkeletonBlock(width: 64, height: 13)
                            PocketZapSkeletonBlock(width: 34, height: 10)
                        }
                    }
                    .padding(.vertical, 3)

                    if index < 2 {
                        Divider().overlay(PocketZapColors.borderSoft)
                    }
                }
            }
        }
    }
}

/// Inline skeleton for the weekly spending card while secondary analytics
/// finish loading after the primary balance hero has already rendered.
struct DashboardAnalyticsSkeletonCard: View {
    private let barHeights: [CGFloat] = [44, 76, 58, 84]

    var body: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 6) {
                        PocketZapSkeletonBlock(width: 68, height: 10)
                        PocketZapSkeletonBlock(width: 164, height: 18)
                        PocketZapSkeletonBlock(width: 138, height: 12)
                    }
                    Spacer(minLength: PocketZapSpacing.sm)
                    PocketZapSkeletonBlock(width: 54, height: 22, cornerRadius: 11)
                }

                HStack(alignment: .bottom, spacing: PocketZapSpacing.sm) {
                    ForEach(Array(barHeights.enumerated()), id: \.offset) { _, height in
                        PocketZapSkeletonBlock(height: height, cornerRadius: 6)
                    }
                }
                .frame(height: 92, alignment: .bottom)
            }
        }
    }
}
