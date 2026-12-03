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
import FeatureAssistant

private enum AppTab: Hashable {
    case dashboard
    case ledger
    case journal
    case budgets
    case assistant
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
    @AppStorage("pocketzap.requireUnlock") private var requireUnlock = true
    @AppStorage("pocketzap.profileName") private var profileName = ""
    @AppStorage("pocketzap.profilePicture") private var profilePicture = ""
    @AppStorage("pocketzap.profileNip05") private var profileNip05 = ""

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
                            Task {
                                _ = await model.logout()
                                isLocked = false
                                showLogin = true
                            }
                        },
                        onGuest: {
                            Task {
                                _ = await model.logout()
                                isLocked = false
                            }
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
        .dynamicTypeSize(theme.textSize.dynamicTypeSize)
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

    @ViewBuilder
    private var tabs: some View {
        #if os(iOS)
        VStack(spacing: 0) {
            tabView
                .toolbar(.hidden, for: .tabBar)
            PocketZapBottomBar(selection: $selectedTab) {
                if selectedTab == .journal {
                    pendingIntent = .newJournal
                } else {
                    pendingIntent = .quickAdd
                    selectedTab = .ledger
                }
            }
        }
        #else
        tabView
        #endif
    }

    private var tabView: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                DashboardView(
                    model: model,
                    onOpenLedger: { selectedTab = .ledger },
                    onOpenSettings: { selectedTab = .settings },
                    onOpenAssistant: { selectedTab = .assistant },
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
                TransactionsView(
                    model: model,
                    intent: $pendingIntent,
                    onManageAccounts: { selectedTab = .settings }
                )
                .toolbar {
                    ToolbarItem(placement: .automatic) { assistantToolbarButton }
                    ToolbarItem(placement: .automatic) { accountMenu }
                }
            }
            .tabItem { Label("Ledger", systemImage: "list.bullet.rectangle") }
            .tag(AppTab.ledger)

            NavigationStack {
                JournalView(model: model, intent: $pendingIntent)
                    .toolbar {
                        ToolbarItem(placement: .automatic) { assistantToolbarButton }
                        ToolbarItem(placement: .automatic) { accountMenu }
                    }
            }
            .tabItem { Label("Journal", systemImage: "lock.doc") }
            .tag(AppTab.journal)

            NavigationStack {
                BudgetsView(model: model)
                    .toolbar {
                        ToolbarItem(placement: .automatic) { assistantToolbarButton }
                        ToolbarItem(placement: .automatic) { accountMenu }
                    }
            }
            .tabItem { Label("Budgets", systemImage: "chart.pie") }
            .tag(AppTab.budgets)

            NavigationStack {
                AIAssistantView(model: model, vault: vault)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Assistant", systemImage: "sparkles") }
            .tag(AppTab.assistant)

            NavigationStack {
                SettingsView(
                    model: model,
                    vault: vault,
                    biometricGate: biometricGate,
                    onLock: { lockApp() },
                    onLoggedOut: { showLogin = true }
                )
                .toolbar {
                    ToolbarItem(placement: .automatic) { assistantToolbarButton }
                    ToolbarItem(placement: .automatic) { accountMenu }
                }
            }
            .tabItem { Label("Settings", systemImage: "gearshape") }
            .tag(AppTab.settings)
        }
        .tint(theme.accent)
        .id(theme.accentHex)
    }

    private var assistantToolbarButton: some View {
        Button {
            selectedTab = .assistant
        } label: {
            Image(systemName: "sparkles")
        }
        .accessibilityLabel("AI assistant")
    }

    private var accountMenu: some View {
        let displayName = profileName.isEmpty
            ? (model.authenticated ? (model.npub?.prefix(14).description ?? model.owner) : "Guest")
            : profileName
        return Menu {
            Section {
                Button {
                    selectedTab = .settings
                } label: {
                    Label("Profile · \(displayName)", systemImage: "person.crop.circle.fill")
                }
                Button {
                    selectedTab = .settings
                } label: {
                    Label("Settings", systemImage: "gearshape")
                }
                if !profileNip05.isEmpty {
                    Text(profileNip05)
                }
            }
            Divider()
            Button {
                theme.mode = theme.mode == .dark ? .light : .dark
            } label: {
                Label(
                    theme.mode == .dark ? "Light mode" : "Dark mode",
                    systemImage: theme.mode == .dark ? "sun.max.fill" : "moon.fill"
                )
            }
            if model.authenticated && requireUnlock {
                Button {
                    lockApp()
                } label: {
                    Label("Lock", systemImage: "lock")
                }
            }
            Button {
                selectedTab = .assistant
            } label: {
                Label("AI assistant", systemImage: "sparkles")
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
            PocketZapProfileAvatar(
                name: profileName.isEmpty ? (model.authenticated ? model.owner : "Guest") : profileName,
                pictureURL: profilePicture,
                size: 32,
                statusColor: model.authenticated ? PocketZapColors.income : PocketZapColors.accent
            )
        }
        .accessibilityLabel("Profile and settings")
    }

    private func lockApp() {
        isLocked = true
        // Remove the signer from process memory while the UI is locked. Unlock
        // imports the Keychain secret again after authentication.
        Task { _ = await model.logout() }
    }

    private func runUnlockFlow() async {
        await model.bootstrap()
        guard !didRunUnlock else { return }
        didRunUnlock = true

        let nsec = (try? vault.loadNsec()) ?? nil
        let remoteSession = (try? vault.loadRemoteSession()) ?? nil
        guard (!(nsec ?? "").isEmpty) || (!(remoteSession ?? "").isEmpty) else {
            if !model.authenticated {
                showLogin = true
            }
            return
        }

        if requireUnlock {
            // Show the lock screen first. Authentication is explicit, which keeps
            // the signing key out of the Rust signer until the user unlocks.
            isLocked = true
        } else if let nsec, !nsec.isEmpty {
            let signedIn = await model.signIn(secret: nsec)
            if !signedIn {
                showLogin = true
            } else {
                try? vault.wipeRemoteSession()
            }
        } else if let remoteSession, !remoteSession.isEmpty {
            let restored = await model.restoreRemoteSigner(session: remoteSession)
            if !restored {
                showLogin = true
            }
        }
    }
}


#if os(iOS)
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
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: 0.12), value: configuration.isPressed)
    }
}

private struct PocketZapBottomBar: View {
    @Binding var selection: AppTab
    let onAdd: () -> Void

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
            selection = tab
        } label: {
            VStack(spacing: 3) {
                Image(systemName: icon(for: tab))
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(selected ? PocketZapColors.accent : PocketZapColors.muted)
                Text(label(for: tab))
                    .font(.system(size: 9, weight: .semibold))
                    .foregroundStyle(selected ? PocketZapColors.accent : PocketZapColors.muted)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 6)
            .contentShape(Rectangle())
        }
        .buttonStyle(PocketZapBarItemStyle(selected: selected))
        .accessibilityLabel(label(for: tab))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var addButton: some View {
        Button(action: onAdd) {
            VStack(spacing: 3) {
                Image(systemName: "plus")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(PocketZapColors.accent)
                    .frame(width: 34, height: 21)
                    .background(
                        PocketZapColors.accent.opacity(0.14),
                        in: RoundedRectangle(cornerRadius: 8, style: .continuous)
                    )
                Text("Add")
                    .font(.system(size: 9, weight: .semibold))
                    .foregroundStyle(PocketZapColors.accent)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 6)
            .contentShape(Rectangle())
        }
        .buttonStyle(PocketZapBarItemStyle(selected: false))
        .accessibilityLabel("Add transaction")
    }

    private func label(for tab: AppTab) -> String {
        switch tab {
        case .dashboard: return "Home"
        case .ledger: return "Ledger"
        case .journal: return "Journal"
        case .budgets: return "Goals"
        case .assistant: return "Assistant"
        case .settings: return "Profile"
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
