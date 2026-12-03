import SwiftUI
import DesignSystem

/// Circular kind 0 avatar with an initials fallback that stays visible while
/// the remote picture loads or if the URL cannot be fetched.
public struct PocketZapProfileAvatar: View {
    private let name: String
    private let pictureURL: String
    private let size: CGFloat
    private let statusColor: Color?

    public init(
        name: String,
        pictureURL: String,
        size: CGFloat = 44,
        statusColor: Color? = nil
    ) {
        self.name = name
        self.pictureURL = pictureURL
        self.size = size
        self.statusColor = statusColor
    }

    public var body: some View {
        ZStack(alignment: .bottomTrailing) {
            ZStack {
                Circle()
                    .fill(
                        LinearGradient(
                            colors: [
                                PocketZapColors.accent.opacity(0.24),
                                PocketZapColors.accent.opacity(0.10),
                            ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )

                Image(systemName: "person.fill")
                    .font(.system(size: size * 0.48, weight: .semibold))
                    .foregroundStyle(PocketZapColors.accent)

                if let url = URL(string: pictureURL), !pictureURL.isEmpty {
                    AsyncImage(url: url) { phase in
                        if case .success(let image) = phase {
                            image
                                .resizable()
                                .scaledToFill()
                                .transition(.opacity)
                        }
                    }
                }
            }
            .frame(width: size, height: size)
            .clipShape(Circle())
            .overlay(
                Circle().strokeBorder(PocketZapColors.accent.opacity(0.45), lineWidth: 1.25)
            )

            if let statusColor {
                let dotSize = max(8, size * 0.28)
                Circle()
                    .fill(statusColor)
                    .frame(width: dotSize, height: dotSize)
                    .overlay(
                        Circle().strokeBorder(PocketZapColors.bg, lineWidth: 1.5)
                    )
                    .offset(x: 1, y: 1)
            }
        }
        .accessibilityLabel("Profile picture for \(name)")
    }

    private var initial: String {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let first = trimmed.first else { return "P" }
        return String(first).uppercased()
    }
}
