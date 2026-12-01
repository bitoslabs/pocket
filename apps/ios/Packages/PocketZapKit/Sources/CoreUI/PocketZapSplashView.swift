import SwiftUI
import DesignSystem

/// Branded launch screen shared by the iOS and macOS apps. The same mark is
/// used by the native launch screen / app icon so the handoff is seamless.
public struct PocketZapSplashView: View {
    private let message: String
    private let tagline: String

    public init(
        message: String = "Loading your private corner…",
        tagline: String = "Powered by BitOS and Nostr · Bitcoin Lightning"
    ) {
        self.message = message
        self.tagline = tagline
    }

    public var body: some View {
        ZStack {
            PocketZapColors.bg.ignoresSafeArea()

            VStack(spacing: PocketZapSpacing.lg) {
                Image("SplashLogo", bundle: .module)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 112, height: 112)
                    .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                    .shadow(color: PocketZapColors.accent.opacity(0.35), radius: 24, y: 10)

                VStack(spacing: PocketZapSpacing.xs) {
                    Text("PocketZap")
                        .font(.title.bold())
                        .foregroundStyle(PocketZapColors.text)
                    Text("Sovereign ledger & private journal")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.text2)
                    Text(tagline)
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                        .multilineTextAlignment(.center)
                }

                ProgressView()
                    .controlSize(.small)
                    .tint(PocketZapColors.accent)

                Text(message)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
            .padding(PocketZapSpacing.xxl)
        }
    }
}
