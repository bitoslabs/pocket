import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
import AppSecurity
import FeatureDashboard
import FeatureTransactions
import FeatureJournal
import FeatureBudgets
import FeatureSettings

private enum AppTab: Hashable {
    case dashboard
    case ledger
    case journal
    case budgets
    case settings
}

@MainActor
public struct PocketZapRootView: View {
    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate

    @State private var showLogin = false
    @State private var isLocked = false
    @State private var isBooting = true
    @State private var didRunUnlock = false
    @State private var selectedTab: AppTab = .dashboard
    @State private var pendingIntent: PocketZapIntent?
    @StateObject private var theme = PocketZapThemeStore()

    public init(
        model: AppModel,
        vault: any SecretKeyVault,
        biometricGate: BiometricGate = BiometricGate()
    ) {
        self.model = model
        self.vault = vault
        self.biometricGate = biometricGate
    }

    public var body: some View {
        ZStack {
            Group {
                if isLocked {
                    LockScreen(
                        model: model,
                        vault: vault,
                        biometricGate: biometricGate,
                        onUnlock: { isLocked = false },
                        onUseSecret: {
                            isLocked = false
                            showLogin = true
                        },
                        onGuest: {
                            isLocked = false
                        }
                    )
                } else {
                    tabs
                }
            }
            .opacity(isBooting ? 0 : 1)
            .allowsHitTesting(!isBooting)

            if isBooting {
                PocketZapSplashView()
                    .transition(.opacity)
            }
        }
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
            LoginView(model: model, vault: vault, biometricGate: biometricGate) {
                showLogin = false
            }
        }
        .task { await start() }
    }

    private func start() async {
        await runUnlockFlow()
        try? await Task.sleep(for: .milliseconds(550))
        withAnimation(.easeOut(duration: 0.35)) {
            isBooting = false
        }
    }

    private var tabs: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                DashboardView(
                    model: model,
                    onOpenLedger: { selectedTab = .ledger },
                    onOpenSettings: { selectedTab = .settings },
                    onOpenBudgets: { selectedTab = .budgets },
                    onAddExpense: {
                        pendingIntent = .newExpense
                        selectedTab = .ledger
                    },
                    onAddIncome: {
                        pendingIntent = .newIncome
                        selectedTab = .ledger
                    },
                    onWriteJournal: {
                        pendingIntent = .newJournal
                        selectedTab = .journal
                    }
                )
                .background(PocketZapColors.bg)
                .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Home", systemImage: "bolt.fill") }
            .tag(AppTab.dashboard)

            NavigationStack {
                TransactionsView(model: model, intent: $pendingIntent)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Ledger", systemImage: "list.bullet.rectangle") }
            .tag(AppTab.ledger)

            NavigationStack {
                JournalView(model: model, intent: $pendingIntent)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Journal", systemImage: "lock.doc") }
            .tag(AppTab.journal)

            NavigationStack {
                BudgetsView(model: model)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Budgets", systemImage: "chart.pie") }
            .tag(AppTab.budgets)

            NavigationStack {
                SettingsView(model: model, vault: vault, biometricGate: biometricGate) {
                    isLocked = true
                }
                .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Settings", systemImage: "gearshape") }
            .tag(AppTab.settings)
        }
        .tint(theme.accent)
        .pocketZapTabBarChrome(scheme: theme.colorScheme)
        .id(theme.accentHex)
    }

    private var accountMenu: some View {
        Menu {
            Button {
                theme.mode = theme.mode == .dark ? .light : .dark
            } label: {
                Label(
                    theme.mode == .dark ? "Light mode" : "Dark mode",
                    systemImage: theme.mode == .dark ? "sun.max.fill" : "moon.fill"
                )
            }
            if model.authenticated {
                Label(model.npub?.prefix(18).description ?? model.owner, systemImage: "person.crop.circle.badge.checkmark")
                Button {
                    isLocked = true
                } label: {
                    Label("Lock", systemImage: "lock")
                }
            }
            Button {
                showLogin = true
            } label: {
                Label(model.authenticated ? "Switch account" : "Sign in", systemImage: "key")
            }
            Button {
                Task { await model.refreshAll() }
            } label: {
                Label("Refresh", systemImage: "arrow.clockwise")
            }
        } label: {
            Image(systemName: model.authenticated ? "person.crop.circle.fill.badge.checkmark" : "person.crop.circle")
                .foregroundStyle(PocketZapColors.accent)
        }
    }

    private func runUnlockFlow() async {
        await model.bootstrap()
        guard !didRunUnlock else { return }
        didRunUnlock = true

        guard let nsec = try? vault.loadNsec(), !nsec.isEmpty else {
            if !model.authenticated {
                showLogin = true
            }
            return
        }

        if biometricGate.isAvailable {
            let allowed = await biometricGate.authenticate()
            if allowed {
                _ = await model.signIn(secret: nsec)
            } else {
                isLocked = true
            }
        } else {
            _ = await model.signIn(secret: nsec)
        }
    }
}


private extension View {
    @ViewBuilder
    func pocketZapTabBarChrome(scheme: ColorScheme?) -> some View {
        #if os(iOS)
        self
            .toolbarBackground(PocketZapColors.surface, for: .tabBar)
            .toolbarBackground(.visible, for: .tabBar)
            .toolbarColorScheme(scheme, for: .tabBar)
        #else
        self
        #endif
    }
}
