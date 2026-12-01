import SwiftUI
import DesignSystem

public struct PocketZapSectionHeader: View {
    private let title: String
    private let subtitle: String?

    public init(_ title: String, subtitle: String? = nil) {
        self.title = title
        self.subtitle = subtitle
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.headline)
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

public struct PocketZapStatTile: View {
    private let title: String
    private let value: String
    private let tint: Color

    public init(title: String, value: String, tint: Color = PocketZapColors.text2) {
        self.title = title
        self.value = value
        self.tint = tint
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.xs) {
            Text(title)
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
            Text(value)
                .font(.headline.monospacedDigit())
                .foregroundStyle(tint)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

public struct PocketZapProgressBar: View {
    private let value: Double
    private let tint: Color
    private let height: CGFloat

    public init(value: Double, tint: Color = PocketZapColors.accent, height: CGFloat = 8) {
        self.value = value
        self.tint = tint
        self.height = height
    }

    public var body: some View {
        GeometryReader { geometry in
            ZStack(alignment: .leading) {
                RoundedRectangle(cornerRadius: height / 2, style: .continuous)
                    .fill(PocketZapColors.surface3)
                RoundedRectangle(cornerRadius: height / 2, style: .continuous)
                    .fill(tint)
                    .frame(width: max(0, min(1, value)) * geometry.size.width)
            }
        }
        .frame(height: height)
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
            .background(tint.opacity(0.18))
            .foregroundStyle(tint)
            .clipShape(Capsule())
    }
}

public struct PocketZapEmptyState: View {
    private let title: String
    private let message: String
    private let systemImage: String

    public init(title: String, message: String, systemImage: String = "tray") {
        self.title = title
        self.message = message
        self.systemImage = systemImage
    }

    public var body: some View {
        VStack(spacing: PocketZapSpacing.sm) {
            Image(systemName: systemImage)
                .font(.system(size: 28, weight: .light))
                .foregroundStyle(PocketZapColors.muted)
            Text(title)
                .font(.headline)
                .foregroundStyle(PocketZapColors.text2)
            Text(message)
                .font(.caption)
                .multilineTextAlignment(.center)
                .foregroundStyle(PocketZapColors.muted)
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
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.md, style: .continuous))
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
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.md, style: .continuous))
    }
}
