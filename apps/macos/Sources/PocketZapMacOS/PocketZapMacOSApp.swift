import AppKit
import SwiftUI
import PocketZapKit
import RustBridge
import AppSecurity
import DesignSystem
import CoreUI
import FeatureDashboard
import FeatureTransactions
import FeatureJournal
import FeatureBudgets
import FeatureSettings

@main
struct PocketZapMacOSApp: App {
    @State private var session = SessionStore()
    @State private var selection: SidebarSection? = .dashboard
    @State private var isLocked = false
    @State private var showLogin = false
    @State private var isBooting = true
    @State private var didBootstrap = false
    @StateObject private var theme = PocketZapThemeStore()

    init() {
        NSApplication.shared.setActivationPolicy(.regular)
        DispatchQueue.main.async {
            NSApplication.shared.activate()
        }
        if let url = Bundle.module.url(forResource: "AppIcon", withExtension: "icns"),
           let image = NSImage(contentsOf: url) {
            NSApplication.shared.applicationIconImage = image
        }
    }

    var body: some Scene {
        WindowGroup("PocketZap") {
            ZStack {
                Group {
                    if isLocked {
                        LockScreen(
                            model: session.model,
                            vault: session.vault,
                            biometricGate: session.biometricGate,
                            onUnlock: { isLocked = false },
                            onUseSecret: {
                                isLocked = false
                                showLogin = true
                            },
                            onGuest: { isLocked = false }
                        )
                    } else {
                        splitView
                            .id(theme.accentHex)
                    }
                }
                .opacity(isBooting ? 0 : 1)
                .allowsHitTesting(!isBooting)

                if isBooting {
                    PocketZapSplashView()
                        .transition(.opacity)
                }
            }
            .frame(minWidth: 960, minHeight: 640)
            .preferredColorScheme(theme.colorScheme)
            .tint(theme.accent)
            .fontDesign(theme.fontDesign)
            .environmentObject(theme)
            .environment(\.pocketZapCompact, theme.compact)
            .sheet(
                isPresented: Binding(
                    get: { showLogin && !isBooting },
                    set: { showLogin = $0 }
                )
            ) {
                LoginView(
                    model: session.model,
                    vault: session.vault,
                    biometricGate: session.biometricGate
                ) {
                    showLogin = false
                }
            }
            .task { await bootstrap() }
            .onAppear { applyWindowAppearance(theme.mode) }
            .onChange(of: theme.mode) { _, mode in
                applyWindowAppearance(mode)
            }
        }
    }

    private var splitView: some View {
        NavigationSplitView {
            List(SidebarSection.allCases, selection: $selection) { section in
                Label(section.title, systemImage: section.icon)
                    .tag(section)
            }
            .navigationSplitViewColumnWidth(min: 190, ideal: 230)
            .safeAreaInset(edge: .bottom) {
                accountFooter
            }
        } detail: {
            NavigationStack {
                detailView(for: selection ?? .dashboard)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
        }
    }

    @ViewBuilder
    private func detailView(for section: SidebarSection) -> some View {
        switch section {
        case .dashboard:
            DashboardView(
                model: session.model,
                onOpenLedger: { selection = .transactions },
                onOpenSettings: { selection = .settings },
                onOpenBudgets: { selection = .budgets },
                onAddExpense: { selection = .transactions },
                onAddIncome: { selection = .transactions },
                onWriteJournal: { selection = .journal }
            )
        case .transactions:
            TransactionsView(model: session.model)
        case .journal:
            JournalView(model: session.model)
        case .budgets:
            BudgetsView(model: session.model)
        case .settings:
            SettingsView(
                model: session.model,
                vault: session.vault,
                biometricGate: session.biometricGate
            ) {
                isLocked = true
            }
        }
    }

    private var accountFooter: some View {
        HStack(spacing: 8) {
            Image(systemName: session.model.authenticated ? "person.crop.circle.fill.badge.checkmark" : "person.crop.circle")
                .foregroundStyle(PocketZapColors.accent)
            VStack(alignment: .leading, spacing: 1) {
                Text(session.model.authenticated ? "Signed in" : "Guest")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Text(shortIdentity)
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
                    .lineLimit(1)
            }
            Spacer()
        }
        .padding(8)
    }

    private var accountMenu: some View {
        Menu {
            Button {
                showLogin = true
            } label: {
                Label(session.model.authenticated ? "Switch account" : "Sign in", systemImage: "key")
            }
            if session.model.authenticated {
                Button {
                    isLocked = true
                } label: {
                    Label("Lock", systemImage: "lock")
                }
            }
            Button {
                Task { await session.model.refreshAll() }
            } label: {
                Label("Refresh", systemImage: "arrow.clockwise")
            }
        } label: {
            Image(systemName: "person.crop.circle")
        }
    }

    private var shortIdentity: String {
        if let npub = session.model.npub, !npub.isEmpty {
            return npub.count > 18 ? "\(npub.prefix(12))…\(npub.suffix(4))" : npub
        }
        return session.model.owner
    }

    private func applyWindowAppearance(_ mode: PocketZapThemeMode) {
        switch mode {
        case .system:
            NSApp.appearance = nil
        case .light:
            NSApp.appearance = NSAppearance(named: .aqua)
        case .dark:
            NSApp.appearance = NSAppearance(named: .darkAqua)
        }
    }

    private func bootstrap() async {
        guard !didBootstrap else { return }
        didBootstrap = true
        let outcome = await session.bootstrapAndUnlock()
        switch outcome {
        case .unlocked:
            break
        case .locked:
            isLocked = true
        case .needsLogin:
            showLogin = true
        }
        try? await Task.sleep(for: .milliseconds(550))
        withAnimation(.easeOut(duration: 0.35)) {
            isBooting = false
        }
    }
}

private enum SidebarSection: String, CaseIterable, Identifiable {
    case dashboard, transactions, journal, budgets, settings
    var id: String { rawValue }
    var title: String {
        switch self {
        case .dashboard: return "Dashboard"
        case .transactions: return "Ledger"
        case .journal: return "Journal"
        case .budgets: return "Budgets"
        case .settings: return "Settings"
        }
    }
    var icon: String {
        switch self {
        case .dashboard: return "bolt.fill"
        case .transactions: return "list.bullet.rectangle"
        case .journal: return "lock.doc"
        case .budgets: return "chart.pie"
        case .settings: return "gearshape"
        }
    }
}
