import SwiftUI
import DesignSystem
import CoreUI
import AICore

#if os(iOS)
import UIKit
#elseif os(macOS)
import AppKit
#endif

internal enum PocketZapAboutInfo {
    static let homepageURL = URL(string: "https://bitos.space")!
    static let repositoryURL = URL(string: "https://github.com/bitoslabs/pocket")!
    static let privacyURL = URL(string: "https://pocket.bitos.space/privacy.html")!
    static let downloadsURL = URL(string: "https://pocket.bitos.space/download.html")!
    static let njumpBase = "https://njump.me/"
    static let ownerNpub = "npub12l8q8wph9ygk0hv00pf8g558pvftr0hav2r8npfq66nm04sswnwsylp57e"
    static let contributorNpub = "npub1ujh9lp7vw38yatm0vsxy7xuwxl3j98qvnyatyyg9xszufpyxn2fskqagph"

    static var ownerURL: URL { URL(string: "\(njumpBase)\(ownerNpub)")! }
    static var contributorURL: URL { URL(string: "\(njumpBase)\(contributorNpub)")! }

    static func shortNpub(_ npub: String) -> String {
        guard npub.count > 20 else { return npub }
        return "\(npub.prefix(12))…\(npub.suffix(8))"
    }
}

internal struct SettingsAboutView: View {
    let appVersion: String

    @Environment(\.openURL) private var openURL
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    @State private var copiedBanner: String?

    var body: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
            if let copiedBanner {
                HStack(spacing: 8) {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(PocketZapColors.income)
                    Text(copiedBanner)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Spacer()
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .fill(PocketZapColors.income.opacity(0.12))
                )
                .transition(.opacity.combined(with: .move(edge: .top)))
            }

            heroCard
            whatsInsideCard
            contributorCard
            // Direct Lightning tips are hidden in App Store builds; external
            // payment calls to action violate Guideline 3.1.1.
            if !AIConfig.isStoreBuild {
                donateCard
            }

            Text("By BitOS · v\(appVersion) · Powered by the open social economy.")
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
                .padding(.horizontal, 4)
        }
        .animation(.easeOut(duration: 0.2), value: copiedBanner)
    }

    private var heroCard: some View {
        aboutCard {
            HStack(spacing: 12) {
                PocketZapBrandMark(
                    accent: PocketZapColors.accent,
                    outlineColor: PocketZapColors.text,
                    wingColor: PocketZapColors.surface2
                )
                .frame(width: 34, height: 30)
                .frame(width: 52, height: 52)
                .background(
                    PocketZapColors.accent.opacity(0.14),
                    in: RoundedRectangle(cornerRadius: 15, style: .continuous)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 15, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )

                VStack(alignment: .leading, spacing: 2) {
                    Text("PocketZap")
                        .font(.title3.weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(i18n.t("about.tagline"))
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.text2)
                }
                Spacer(minLength: 0)
            }

            HStack(spacing: 6) {
                PocketZapBadge("v\(appVersion)", tint: PocketZapColors.accent)
                PocketZapBadge("Non-custodial", tint: PocketZapColors.text2)
                PocketZapBadge("Open source", tint: PocketZapColors.text2)
            }

            HStack(spacing: 8) {
                actionButton(
                    icon: "globe",
                    title: "bitos.space",
                    primary: true
                ) {
                    openURL(PocketZapAboutInfo.homepageURL)
                }
                actionButton(
                    icon: "chevron.left.forwardslash.chevron.right",
                    title: "Source",
                    primary: false
                ) {
                    openURL(PocketZapAboutInfo.repositoryURL)
                }
            }
            HStack(spacing: 8) {
                actionButton(
                    icon: "lock.shield",
                    title: "Privacy",
                    primary: false
                ) {
                    openURL(PocketZapAboutInfo.privacyURL)
                }
                actionButton(
                    icon: "arrow.down.circle",
                    title: "Downloads",
                    primary: false
                ) {
                    openURL(PocketZapAboutInfo.downloadsURL)
                }
            }
        }
    }

    private var whatsInsideCard: some View {
        aboutCard {
            Text("What's inside")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(PocketZapColors.text)

            featureRow(
                icon: "lock.fill",
                title: "Private journal",
                subtitle: "Entries encrypted with NIP-04 and stored as notes-to-self."
            )
            Divider().overlay(PocketZapColors.borderSoft)
            featureRow(
                icon: "bolt.fill",
                title: "Sats tracker",
                subtitle: "Zap receipts in and out, with budgets, reports and categories."
            )
            Divider().overlay(PocketZapColors.borderSoft)
            featureRow(
                icon: "icloud.slash.fill",
                title: "Offline & yours",
                subtitle: "Local-first on this device, optional Nostr sync, export anytime."
            )
        }
    }

    private var contributorCard: some View {
        aboutCard {
            HStack {
                Text("Contributor")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Spacer()
                PocketZapBadge("Core", tint: PocketZapColors.accent)
            }

            nostrKeyBox(
                icon: "person.fill",
                label: "Nostr public key",
                npub: PocketZapAboutInfo.contributorNpub
            )

            HStack(spacing: 8) {
                actionButton(
                    icon: "doc.on.doc",
                    title: "Copy npub",
                    primary: false
                ) {
                    copyToClipboard(PocketZapAboutInfo.contributorNpub, label: "Contributor npub copied")
                }
                actionButton(
                    icon: "arrow.up.right.square",
                    title: "View on Nostr",
                    primary: false
                ) {
                    openURL(PocketZapAboutInfo.contributorURL)
                }
            }
        }
    }

    private var donateCard: some View {
        aboutCard {
            HStack {
                Text("Donate")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Spacer()
                PocketZapBadge("⚡ sats", tint: PocketZapColors.accent)
            }

            Text("Support the maintainer with a Lightning zap. No middlemen.")
                .font(.caption)
                .foregroundStyle(PocketZapColors.text2)

            nostrKeyBox(
                icon: "bolt.fill",
                label: "Maintainer",
                npub: PocketZapAboutInfo.ownerNpub
            )

            HStack(spacing: 8) {
                actionButton(
                    icon: "bolt.fill",
                    title: "Zap on Nostr",
                    primary: true
                ) {
                    openURL(PocketZapAboutInfo.ownerURL)
                }
                actionButton(
                    icon: "doc.on.doc",
                    title: "Copy npub",
                    primary: false
                ) {
                    copyToClipboard(PocketZapAboutInfo.ownerNpub, label: "Owner npub copied")
                }
            }
        }
    }

    private func aboutCard<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            content()
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(PocketZapColors.surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    private func featureRow(icon: String, title: String, subtitle: String) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(PocketZapColors.accent)
                .frame(width: 34, height: 34)
                .background(
                    PocketZapColors.accent.opacity(0.12),
                    in: RoundedRectangle(cornerRadius: 10, style: .continuous)
                )

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Text(subtitle)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.text2)
            }
            Spacer(minLength: 0)
        }
    }

    private func nostrKeyBox(icon: String, label: String, npub: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon)
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(PocketZapColors.accent)
                .frame(width: 32, height: 32)
                .background(
                    PocketZapColors.accent.opacity(0.14),
                    in: RoundedRectangle(cornerRadius: 9, style: .continuous)
                )

            VStack(alignment: .leading, spacing: 1) {
                Text(label)
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
                Text(PocketZapAboutInfo.shortNpub(npub))
                    .font(.caption.monospaced().weight(.medium))
                    .foregroundStyle(PocketZapColors.text)
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(PocketZapColors.surface2)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    private func actionButton(
        icon: String,
        title: String,
        primary: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.system(size: 13, weight: .semibold))
                Text(title)
                    .font(.caption.weight(.semibold))
                    .lineLimit(1)
            }
            .foregroundStyle(primary ? Color.white : PocketZapColors.text)
            .frame(maxWidth: .infinity)
            .frame(height: 42)
            .background(
                primary ? PocketZapColors.accent : PocketZapColors.surface2,
                in: RoundedRectangle(cornerRadius: 14, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(primary ? Color.clear : PocketZapColors.borderSoft, lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }

    private func copyToClipboard(_ value: String, label: String) {
        #if os(iOS)
        UIPasteboard.general.string = value
        #elseif os(macOS)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(value, forType: .string)
        #endif
        copiedBanner = label
        Task {
            try? await Task.sleep(nanoseconds: 2_200_000_000)
            if copiedBanner == label {
                copiedBanner = nil
            }
        }
    }
}
