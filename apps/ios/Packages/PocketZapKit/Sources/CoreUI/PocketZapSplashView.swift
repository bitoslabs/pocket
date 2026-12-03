import SwiftUI
import DesignSystem

/// Branded launch screen shared by the iOS and macOS apps. Mirrors the
/// minimal dark-gradient splash design with a spring-scaled brand mark,
/// faded-in wordmark/subtitle, and bottom "from ⚡ BitOS · Nostr" footer.
public struct PocketZapSplashView: View {
    private let subtitle: String
    private let version: String

    @State private var appeared = false

    private let splashTop = Color(red: 0x0B / 255, green: 0x09 / 255, blue: 0x12 / 255)
    private let splashBottom = Color(red: 0x15 / 255, green: 0x10 / 255, blue: 0x20 / 255)
    private let splashTertiary = Color(red: 0x9C / 255, green: 0xA3 / 255, blue: 0xAF / 255)
    private let splashQuaternary = Color(red: 0x6B / 255, green: 0x72 / 255, blue: 0x80 / 255)

    public init(
        subtitle: String = "Sovereign ledger & private journal",
        version: String = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
    ) {
        self.subtitle = subtitle
        self.version = version
    }

    public var body: some View {
        ZStack {
            LinearGradient(
                colors: [splashTop, splashBottom],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 0) {
                Spacer(minLength: 0)

                PocketZapBrandMark(accent: PocketZapColors.accent)
                    .frame(width: 112, height: 112)
                    .shadow(color: PocketZapColors.accent.opacity(0.45), radius: 28)
                    .scaleEffect(appeared ? 1 : 0.4)

                Spacer().frame(height: PocketZapSpacing.xl)

                VStack(spacing: PocketZapSpacing.xs) {
                    Text("PocketZap")
                        .font(.system(size: 24, weight: .black))
                        .tracking(-1)
                        .foregroundStyle(.white)
                    Text(subtitle)
                        .font(.system(size: 13))
                        .foregroundStyle(splashTertiary)
                        .multilineTextAlignment(.center)
                }
                .opacity(appeared ? 1 : 0)

                Spacer(minLength: 0)

                VStack(spacing: PocketZapSpacing.sm) {
                    HStack(spacing: 4) {
                        Text("from")
                            .font(.system(size: 12, weight: .medium))
                            .tracking(1.5)
                            .foregroundStyle(splashQuaternary)
                        Image(systemName: "bolt.fill")
                            .font(.system(size: 11))
                            .foregroundStyle(PocketZapColors.accent.opacity(0.75))
                        Text("BitOS · Nostr")
                            .font(.system(size: 13, weight: .semibold))
                            .tracking(0.5)
                            .foregroundStyle(splashTertiary)
                    }
                    Text("v\(version)")
                        .font(.system(size: 12))
                        .foregroundStyle(splashQuaternary)
                }
                .opacity(appeared ? 1 : 0)
            }
            .padding(.horizontal, PocketZapSpacing.xl)
            .padding(.vertical, PocketZapSpacing.xxl)
        }
        .onAppear {
            withAnimation(.spring(response: 0.6, dampingFraction: 0.6)) {
                appeared = true
            }
        }
    }
}
