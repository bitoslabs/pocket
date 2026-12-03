import SwiftUI
import DesignSystem

internal enum AppTab: Hashable {
    case dashboard
    case ledger
    case journal
    case budgets
    case assistant
    case settings

    var peerIndex: Int? {
        switch self {
        case .dashboard: return 0
        case .ledger: return 1
        case .budgets: return 2
        case .journal: return 3
        case .assistant, .settings: return nil
        }
    }
}

#if os(iOS)
import UIKit

internal enum PocketZapIOSMotion {
    static func tabAnimation(reduceMotion: Bool) -> Animation {
        reduceMotion
            ? .easeOut(duration: 0.16)
            : .spring(response: 0.30, dampingFraction: 0.88)
    }

    static func tabTransition(direction: CGFloat, reduceMotion: Bool) -> AnyTransition {
        if reduceMotion {
            return .opacity
        }
        return .asymmetric(
            insertion: .offset(x: direction * 28)
                .combined(with: .opacity)
                .combined(with: .scale(scale: 0.985)),
            removal: .offset(x: -direction * 18)
                .combined(with: .opacity)
        )
    }

    @MainActor
    static func lightHaptic() {
        let generator = UIImpactFeedbackGenerator(style: .light)
        generator.impactOccurred()
    }
}

private struct PocketZapBarItemStyle: ButtonStyle {
    let selected: Bool

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background {
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(
                        selected
                            ? Color.clear
                            : (configuration.isPressed ? PocketZapColors.surface2 : Color.clear)
                    )
            }
            .scaleEffect(configuration.isPressed ? 0.95 : 1)
            .animation(.spring(response: 0.22, dampingFraction: 0.78), value: configuration.isPressed)
    }
}

internal struct PocketZapBottomBar: View {
    let selection: AppTab
    let onSelect: (AppTab) -> Void
    let onAdd: () -> Void

    @Namespace private var pillNamespace
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @EnvironmentObject private var i18n: PocketZapLocalizationStore

    private let order: [AppTab] = [.dashboard, .ledger, .budgets, .journal]

    var body: some View {
        HStack(spacing: 0) {
            item(order[0])
            item(order[1])
            addButton
            item(order[2])
            item(order[3])
        }
        .padding(.vertical, 6)
        .padding(.horizontal, 8)
        .background {
            UnevenRoundedRectangle(
                topLeadingRadius: 24,
                topTrailingRadius: 24,
                style: .continuous
            )
            .fill(PocketZapColors.surface)
            .ignoresSafeArea(edges: .bottom)
        }
        .overlay(alignment: .top) {
            Rectangle()
                .fill(PocketZapColors.borderSoft)
                .frame(height: 1)
        }
    }

    private func item(_ tab: AppTab) -> some View {
        let selected = selection == tab
        return Button {
            if !selected {
                PocketZapIOSMotion.lightHaptic()
                onSelect(tab)
            }
        } label: {
            VStack(spacing: 3) {
                ZStack {
                    if selected {
                        Capsule(style: .continuous)
                            .fill(PocketZapColors.accent.opacity(0.14))
                            .frame(width: 44, height: 28)
                            .matchedGeometryEffect(id: "activeTabPill", in: pillNamespace)
                    } else {
                        Color.clear
                            .frame(width: 44, height: 28)
                    }
                    Image(systemName: icon(for: tab))
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(selected ? PocketZapColors.accent : PocketZapColors.muted)
                }
                Text(label(for: tab))
                    .font(.system(size: 10, weight: selected ? .semibold : .medium))
                    .foregroundStyle(selected ? PocketZapColors.accent : PocketZapColors.muted)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
        .buttonStyle(PocketZapBarItemStyle(selected: selected))
        .animation(PocketZapIOSMotion.tabAnimation(reduceMotion: reduceMotion), value: selection)
        .accessibilityLabel(label(for: tab))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var addButton: some View {
        Button {
            PocketZapIOSMotion.lightHaptic()
            onAdd()
        } label: {
            VStack(spacing: 3) {
                Image(systemName: "plus")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 44, height: 28)
                    .background(
                        PocketZapColors.accent,
                        in: Capsule(style: .continuous)
                    )
                Text(i18n.t("common.add"))
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundStyle(PocketZapColors.accent)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
        .buttonStyle(PocketZapBarItemStyle(selected: false))
        .accessibilityLabel(addAccessibilityLabel)
    }

    private var addAccessibilityLabel: String {
        switch selection {
        case .journal: return "Add journal entry"
        case .budgets: return "Add budget"
        default: return "Add transaction"
        }
    }

    private func label(for tab: AppTab) -> String {
        switch tab {
        case .dashboard: return i18n.t("nav.home")
        case .ledger: return i18n.t("nav.ledger")
        case .journal: return i18n.t("nav.journal")
        case .budgets: return i18n.t("nav.goals")
        case .assistant: return i18n.t("nav.assistant")
        case .settings: return i18n.t("nav.profile")
        }
    }

    private func icon(for tab: AppTab) -> String {
        switch tab {
        case .dashboard: return "house.fill"
        case .ledger: return "list.bullet.rectangle"
        case .journal: return "book.closed.fill"
        case .budgets: return "target"
        case .assistant: return "sparkles"
        case .settings: return "person.crop.circle"
        }
    }
}
#endif
