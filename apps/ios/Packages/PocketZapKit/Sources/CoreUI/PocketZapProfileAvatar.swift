import SwiftUI
import DesignSystem

/// Circular kind 0 avatar with an initials fallback that stays visible while
/// the remote picture loads or if the URL cannot be fetched.
public struct PocketZapProfileAvatar: View {
    private let name: String
    private let pictureURL: String
    private let size: CGFloat

    public init(name: String, pictureURL: String, size: CGFloat = 44) {
        self.name = name
        self.pictureURL = pictureURL
        self.size = size
    }

    public var body: some View {
        ZStack {
            Circle()
                .fill(PocketZapColors.accent.opacity(0.14))

            Text(initial)
                .font(.system(size: size * 0.38, weight: .bold))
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
            Circle().strokeBorder(PocketZapColors.accent.opacity(0.35), lineWidth: 1)
        )
        .accessibilityLabel("Profile picture for \(name)")
    }

    private var initial: String {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let first = trimmed.first else { return "P" }
        return String(first).uppercased()
    }
}
