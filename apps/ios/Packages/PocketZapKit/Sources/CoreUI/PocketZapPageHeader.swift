import SwiftUI
import DesignSystem

/// Uniform 34pt circular action button for top pill headers across all tabs.
public struct PocketZapHeaderIconButton: View {
    private let systemImage: String
    private let label: String
    private let active: Bool
    private let accentStyle: Bool
    private let action: () -> Void

    public init(
        systemImage: String,
        label: String,
        active: Bool = false,
        accentStyle: Bool = false,
        action: @escaping () -> Void
    ) {
        self.systemImage = systemImage
        self.label = label
        self.active = active
        self.accentStyle = accentStyle
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle((active || accentStyle) ? PocketZapColors.accent : PocketZapColors.text2)
                .frame(width: 34, height: 34)
                .background(
                    (accentStyle
                        ? PocketZapColors.accent.opacity(0.12)
                        : (active ? PocketZapColors.accent.opacity(0.14) : PocketZapColors.surface2.opacity(0.7))),
                    in: Circle()
                )
                .overlay {
                    if accentStyle {
                        Circle().strokeBorder(PocketZapColors.accent.opacity(0.25), lineWidth: 1)
                    }
                }
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

/// Unified top-of-page pill header shared across Home, Ledger, Goals, and Journal.
public struct PocketZapPageHeader<Actions: View>: View {
    private let systemImage: String
    private let title: String
    private let subtitle: String?
    private let useGradientIcon: Bool
    private let useBrandMark: Bool
    private let actions: Actions

    public init(
        systemImage: String,
        title: String,
        subtitle: String? = nil,
        useGradientIcon: Bool = false,
        useBrandMark: Bool = false,
        @ViewBuilder actions: () -> Actions
    ) {
        self.systemImage = systemImage
        self.title = title
        self.subtitle = subtitle
        self.useGradientIcon = useGradientIcon
        self.useBrandMark = useBrandMark
        self.actions = actions()
    }

    public var body: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            if useBrandMark {
                PocketZapBrandMark(
                    accent: PocketZapColors.accent,
                    outlineColor: PocketZapColors.text,
                    wingColor: PocketZapColors.surface2
                )
                .frame(width: 36, height: 34)
            } else {
                Image(systemName: systemImage)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(useGradientIcon ? Color.white : PocketZapColors.accent)
                    .frame(width: 34, height: 34)
                    .background {
                        if useGradientIcon {
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(PocketZapTheme.accentGradient)
                        } else {
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(PocketZapColors.accent.opacity(0.14))
                        }
                    }
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.headline.weight(.bold))
                    .foregroundStyle(PocketZapColors.text)
                    .lineLimit(1)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 4)

            HStack(spacing: 6) {
                actions
            }
        }
        .padding(.horizontal, PocketZapSpacing.md)
        .padding(.vertical, 9)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(PocketZapColors.surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }
}

/// Anchored trailing AI Assistant + Profile Avatar buttons shared across iOS top-level headers.
/// On macOS, the native window toolbar and TabView already expose Assistant & Settings.
public struct PocketZapHeaderTrailingActions: View {
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    @AppStorage("pocketzap.profileName") private var profileName = ""
    @AppStorage("pocketzap.profilePicture") private var profilePicture = ""

    private let authenticated: Bool
    private let owner: String
    private let onOpenAssistant: () -> Void
    private let onOpenSettings: () -> Void

    public init(
        authenticated: Bool,
        owner: String,
        onOpenAssistant: @escaping () -> Void,
        onOpenSettings: @escaping () -> Void
    ) {
        self.authenticated = authenticated
        self.owner = owner
        self.onOpenAssistant = onOpenAssistant
        self.onOpenSettings = onOpenSettings
    }

    public var body: some View {
        #if os(iOS)
        PocketZapHeaderIconButton(
            systemImage: "sparkles",
            label: i18n.t("nav.assistant"),
            accentStyle: true,
            action: onOpenAssistant
        )
        Button(action: onOpenSettings) {
            PocketZapProfileAvatar(
                name: avatarName,
                pictureURL: profilePicture,
                size: 34,
                statusColor: authenticated ? PocketZapColors.income : PocketZapColors.accent
            )
        }
        .buttonStyle(.plain)
        .accessibilityLabel(i18n.t("profile.title"))
        #else
        EmptyView()
        #endif
    }

    private var avatarName: String {
        if !profileName.isEmpty { return profileName }
        if authenticated { return owner.isEmpty ? "Account" : owner }
        return "Guest"
    }
}
