import SwiftUI
import DesignSystem

public struct PocketZapSectionHeader: View {
    private let title: String
    private let subtitle: String?
    private let eyebrow: String?

    public init(_ title: String, subtitle: String? = nil, eyebrow: String? = nil) {
        self.title = title
        self.subtitle = subtitle
        self.eyebrow = eyebrow
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            if let eyebrow {
                Text(eyebrow.uppercased())
                    .font(.caption2.weight(.bold))
                    .tracking(0.9)
                    .foregroundStyle(PocketZapColors.accent)
            }
            Text(title)
                .font(.title3.weight(.semibold))
                .foregroundStyle(PocketZapColors.text)
            if let subtitle {
                Text(subtitle)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

public struct PocketZapIconChip: View {
    private let systemImage: String
    private let tint: Color
    private let size: CGFloat

    public init(systemImage: String, tint: Color = PocketZapColors.accent, size: CGFloat = 36) {
        self.systemImage = systemImage
        self.tint = tint
        self.size = size
    }

    public var body: some View {
        Image(systemName: systemImage)
            .font(.system(size: size * 0.40, weight: .semibold))
            .foregroundStyle(tint)
            .frame(width: size, height: size)
            .background(tint.opacity(0.14))
            .clipShape(RoundedRectangle(cornerRadius: size * 0.32, style: .continuous))
    }
}

public struct PocketZapStatTile: View {
    private let title: String
    private let value: String
    private let tint: Color
    private let systemImage: String
    @Environment(\.pocketZapCompact) private var compact

    public init(
        title: String,
        value: String,
        tint: Color = PocketZapColors.text2,
        systemImage: String = "chart.bar.fill"
    ) {
        self.title = title
        self.value = value
        self.tint = tint
        self.systemImage = systemImage
    }

    public var body: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            PocketZapIconChip(systemImage: systemImage, tint: tint, size: 34)
            VStack(alignment: .leading, spacing: 2) {
                Text(title.uppercased())
                    .font(.system(size: 10, weight: .semibold))
                    .tracking(0.7)
                    .foregroundStyle(PocketZapColors.muted)
                    .lineLimit(1)
                Text(value)
                    .font(.callout.weight(.semibold).monospacedDigit())
                    .foregroundStyle(tint)
                    .lineLimit(1)
                    .minimumScaleFactor(0.65)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pocketZapTile(tint: tint, padding: compact ? PocketZapSpacing.sm : PocketZapSpacing.md)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(title): \(value)")
    }
}

public struct PocketZapQuickAction: View {
    private let title: String
    private let systemImage: String
    private let tint: Color
    private let action: () -> Void

    public init(title: String, systemImage: String, tint: Color, action: @escaping () -> Void) {
        self.title = title
        self.systemImage = systemImage
        self.tint = tint
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            VStack(spacing: 6) {
                ZStack {
                    Circle()
                        .fill(tint.opacity(0.16))
                        .frame(width: 30, height: 30)
                    Image(systemName: systemImage)
                        .font(.system(size: 13, weight: .bold))
                }
                Text(title)
                    .font(.caption2.weight(.semibold))
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 10)
            .padding(.horizontal, 4)
            .foregroundStyle(tint)
            .background(tint.opacity(0.10))
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(tint.opacity(0.24), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
        .accessibilityLabel(title)
    }
}

public struct PocketZapProgressBar: View {
    private let value: Double
    private let tint: Color
    private let height: CGFloat
    private let label: String

    public init(
        value: Double,
        tint: Color = PocketZapColors.accent,
        height: CGFloat = 8,
        label: String = "Progress"
    ) {
        self.value = value
        self.tint = tint
        self.height = height
        self.label = label
    }

    public var body: some View {
        GeometryReader { geometry in
            ZStack(alignment: .leading) {
                RoundedRectangle(cornerRadius: height / 2, style: .continuous)
                    .fill(PocketZapColors.surface3)
                RoundedRectangle(cornerRadius: height / 2, style: .continuous)
                    .fill(
                        LinearGradient(
                            colors: [tint.opacity(0.75), tint],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                    )
                    .frame(width: max(0, min(1, value)) * geometry.size.width)
            }
        }
        .frame(height: height)
        .animation(.easeInOut(duration: 0.35), value: value)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityValue("\(Int((min(max(value, 0), 1) * 100).rounded())) percent")
    }
}

public struct PocketZapBadge: View {
    private let text: String
    private let tint: Color

    public init(_ text: String, tint: Color = PocketZapColors.accent) {
        self.text = text
        self.tint = tint
    }

    public var body: some View {
        Text(text)
            .font(.caption2.weight(.semibold))
            .padding(.horizontal, PocketZapSpacing.sm)
            .padding(.vertical, 3)
            .background(tint.opacity(0.16))
            .foregroundStyle(tint)
            .clipShape(Capsule())
    }
}

public struct PocketZapEmptyState: View {
    private let title: String
    private let message: String
    private let systemImage: String
    private let actionTitle: String?
    private let action: (() -> Void)?

    public init(
        title: String,
        message: String,
        systemImage: String = "tray",
        actionTitle: String? = nil,
        action: (() -> Void)? = nil
    ) {
        self.title = title
        self.message = message
        self.systemImage = systemImage
        self.actionTitle = actionTitle
        self.action = action
    }

    public var body: some View {
        VStack(spacing: PocketZapSpacing.sm) {
            PocketZapIconChip(systemImage: systemImage, tint: PocketZapColors.muted, size: 44)
            Text(title)
                .font(.headline)
                .foregroundStyle(PocketZapColors.text2)
            Text(message)
                .font(.caption)
                .multilineTextAlignment(.center)
                .foregroundStyle(PocketZapColors.muted)
            if let actionTitle, let action {
                Button(actionTitle, action: action)
                    .buttonStyle(.borderedProminent)
                    .tint(PocketZapColors.accent)
                    .padding(.top, PocketZapSpacing.xs)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(PocketZapSpacing.lg)
    }
}

public struct PocketZapErrorBanner: View {
    private let message: String
    private let dismiss: () -> Void

    public init(message: String, dismiss: @escaping () -> Void) {
        self.message = message
        self.dismiss = dismiss
    }

    public var body: some View {
        HStack(alignment: .top, spacing: PocketZapSpacing.sm) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(PocketZapColors.expense)
            Text(message)
                .font(.caption)
                .foregroundStyle(PocketZapColors.text)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: dismiss) {
                Image(systemName: "xmark.circle.fill")
                    .foregroundStyle(PocketZapColors.muted)
            }
            .buttonStyle(.plain)
        }
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.expense.opacity(0.12))
        .overlay(
            RoundedRectangle(cornerRadius: PocketZapTheme.tileRadius, style: .continuous)
                .strokeBorder(PocketZapColors.expense.opacity(0.35), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: PocketZapTheme.tileRadius, style: .continuous))
    }
}

public struct PocketZapUnavailableBanner: View {
    public init() {}

    public var body: some View {
        HStack(alignment: .top, spacing: PocketZapSpacing.sm) {
            Image(systemName: "bolt.slash.fill")
                .foregroundStyle(PocketZapColors.zap)
            VStack(alignment: .leading, spacing: 2) {
                Text("Rust core unavailable")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Text("The shared libpocketzap_ffi.dylib could not be loaded. Screens show an empty read-only state; ledger math stays in Rust.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.text2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.zap.opacity(0.10))
        .overlay(
            RoundedRectangle(cornerRadius: PocketZapTheme.tileRadius, style: .continuous)
                .strokeBorder(PocketZapColors.zap.opacity(0.30), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: PocketZapTheme.tileRadius, style: .continuous))
    }
}
