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

@MainActor
public struct PocketZapRootView: View {
    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase
    @State private var showLogin = false
    @State private var showSettings = false
    @State private var showAssistant = false
    @State private var showOnboarding = false
    @State private var onboardingOwner = "guest"
    @State private var isLocked = false
    @State private var isBooting = true
    @State private var didRunUnlock = false
    @State private var selectedTab: AppTab = .dashboard
    @State private var tabDirection: CGFloat = 1
    @State private var pendingIntent: PocketZapIntent?
    @StateObject private var theme = PocketZapThemeStore()
    @StateObject private var i18n = PocketZapLocalizationStore()
    @AppStorage("pocketzap.requireUnlock") private var requireUnlock = false
    @AppStorage("pocketzap.autoLockSeconds") private var autoLockSeconds = 0
    @State private var backgroundedAt: Date?
    @AppStorage("pocketzap.hideBalances") private var hideBalances = false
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
        PocketZapAdaptiveContainer { layoutMode in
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
                    tabs(layoutMode: layoutMode)
                }
            }
            .opacity(isBooting ? 0 : 1)
            .allowsHitTesting(!isBooting)

            if isBooting {
                PocketZapSplashView()
                    .transition(.opacity)
                    .zIndex(1)
            }
        }
        .sheet(
            isPresented: Binding(
                get: { showLogin && !isBooting },
                set: { showLogin = $0 }
            )
        ) {
            LoginView(model: model, vault: vault, biometricGate: biometricGate) {
                showLogin = false
                Task { await evaluateOnboardingIfNeeded() }
            }
            .environmentObject(theme)
            .environmentObject(i18n)
            .tint(theme.accent)
        }
        .sheet(isPresented: $showOnboarding) {
            LedgerOnboardingView(
                model: model,
                owner: onboardingOwner
            ) {
                showOnboarding = false
            }
            .environmentObject(theme)
            .environmentObject(i18n)
            .tint(theme.accent)
        }
        #if os(iOS)
        .sheet(isPresented: $showSettings) {
            NavigationStack {
                SettingsView(
                    model: model,
                    vault: vault,
                    biometricGate: biometricGate,
                    onLock: {
                        showSettings = false
                        lockApp()
                    },
                    onLoggedOut: {
                        showSettings = false
                        showLogin = true
                    }
                )
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(i18n.t("common.done")) { showSettings = false }
                    }
                }
            }
            .environmentObject(theme)
            .environmentObject(i18n)
            .tint(theme.accent)
        }
        .sheet(isPresented: $showAssistant) {
            NavigationStack {
                AIAssistantView(model: model, vault: vault)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button(i18n.t("common.done")) { showAssistant = false }
                        }
                    }
            }
            .environmentObject(theme)
            .environmentObject(i18n)
            .tint(theme.accent)
        }
        #endif
        .preferredColorScheme(theme.colorScheme)
        .tint(theme.accent)
        .fontDesign(theme.fontDesign)
        .environmentObject(theme)
        .environmentObject(i18n)
        .environment(\.locale, i18n.language.locale)
        .environment(\.pocketZapCompact, theme.compact)
        .dynamicTypeSize(theme.textSize.dynamicTypeSize)
        .onChange(of: scenePhase) { _, newPhase in
            if newPhase == .background {
                backgroundedAt = Date()
            } else if newPhase == .active {
                if requireUnlock && model.authenticated,
                   let bg = backgroundedAt,
                   Date().timeIntervalSince(bg) >= TimeInterval(autoLockSeconds) {
                    lockApp()
                }
                backgroundedAt = nil
                if !isLocked {
                    model.syncOnForegroundIfNeeded()
                }
            }
        }
        .onChange(of: model.budgetAlerts) { _, _ in
            Task {
                await LocalNotificationScheduler.syncNotifications(
                    budgets: model.budgets,
                    alerts: model.budgetAlerts,
                    upcomingRecurring: model.upcomingRecurring,
                    hideBalances: hideBalances
                )
            }
        }
        .task { await start() }
        .onChange(of: model.syncedPreferences) { _, next in
            applySyncedPreferences(next)
        }
        }
    }

    private func applySyncedPreferences(_ prefs: SyncedPreferencesDTO?) {
        guard let prefs, prefs.updatedAt > 0 else { return }
        if let code = prefs.appLang, let lang = PocketZapLanguage.fromCode(code), i18n.language != lang {
            i18n.language = lang
        }
        if let hide = prefs.hideBalances, hideBalances != hide {
            hideBalances = hide
        }
    }

    private func start() async {
        async let minSplash: Void = {
            try? await Task.sleep(nanoseconds: 1_600_000_000)
        }()
        await runUnlockFlow()
        await minSplash
        applySyncedPreferences(model.syncedPreferences)
        withAnimation(.easeOut(duration: 0.3)) {
            isBooting = false
        }
        await evaluateOnboardingIfNeeded()
    }

    private func evaluateOnboardingIfNeeded() async {
        guard !isBooting, !isLocked, !showLogin, model.isAvailable else { return }
        let owner = model.owner.isEmpty ? "guest" : model.owner
        guard !LedgerOnboardingPrefs.isCompleted(for: owner) else { return }
        await model.refreshAccounts()
        if model.accounts.isEmpty {
            onboardingOwner = owner
            showOnboarding = true
        } else {
            LedgerOnboardingPrefs.markCompleted(for: owner)
        }
    }

    @ViewBuilder
    private func tabs(layoutMode: PocketZapLayoutMode) -> some View {
        #if os(iOS)
        if layoutMode == .twoPane {
            HStack(spacing: 0) {
                iosSideRail
                Divider()
                iosTabContent
            }
        } else {
            VStack(spacing: 0) {
                iosTabContent
                PocketZapBottomBar(
                    selection: selectedTab,
                    onSelect: { selectTab($0) },
                    onAdd: triggerQuickAdd
                )
            }
        }
        #else
        tabView
        #endif
    }

    #if os(iOS)
    private func triggerQuickAdd() {
        switch selectedTab {
        case .journal:
            pendingIntent = .newJournal
        case .budgets:
            pendingIntent = .newBudget
        default:
            pendingIntent = .quickAdd
            selectTab(.ledger)
        }
    }

    private var iosSideRail: some View {
        VStack(spacing: 14) {
            Button(action: triggerQuickAdd) {
                Image(systemName: "plus")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 44, height: 34)
                    .background(PocketZapColors.accent, in: Capsule())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(i18n.t("common.add"))

            ForEach([AppTab.dashboard, .ledger, .budgets, .journal], id: \.self) { tab in
                let isSelected = selectedTab == tab
                Button {
                    selectTab(tab)
                } label: {
                    VStack(spacing: 4) {
                        Image(systemName: sideRailIcon(for: tab))
                            .font(.system(size: 18, weight: isSelected ? .semibold : .regular))
                        Text(sideRailTitle(for: tab))
                            .font(.caption2.weight(isSelected ? .semibold : .regular))
                            .lineLimit(1)
                    }
                    .foregroundStyle(isSelected ? PocketZapColors.accent : PocketZapColors.text2)
                    .frame(width: 64, height: 48)
                    .background(
                        isSelected ? PocketZapColors.accent.opacity(0.14) : Color.clear,
                        in: RoundedRectangle(cornerRadius: 12)
                    )
                }
                .buttonStyle(.plain)
            }

            Spacer()
        }
        .padding(.vertical, 16)
        .padding(.horizontal, 8)
        .frame(width: 80)
        .background(PocketZapColors.surface)
    }

    private func sideRailIcon(for tab: AppTab) -> String {
        switch tab {
        case .dashboard: return "square.grid.2x2.fill"
        case .ledger: return "wallet.bifold.fill"
        case .budgets: return "banknote.fill"
        case .journal: return "book.closed.fill"
        case .assistant: return "sparkles"
        case .settings: return "gearshape.fill"
        }
    }

    private func sideRailTitle(for tab: AppTab) -> String {
        switch tab {
        case .dashboard: return i18n.t("nav.home")
        case .ledger: return i18n.t("nav.ledger")
        case .budgets: return i18n.t("nav.goals")
        case .journal: return i18n.t("nav.journal")
        case .assistant: return i18n.t("nav.assistant")
        case .settings: return i18n.t("profile.title")
        }
    }
    #endif

    #if os(iOS)
    private var iosTabContent: some View {
        let transition = PocketZapIOSMotion.tabTransition(
            direction: tabDirection,
            reduceMotion: reduceMotion
        )
        return ZStack {
            PocketZapColors.bg.ignoresSafeArea()

            switch selectedTab {
            case .dashboard:
                dashboardTab
                    .transition(transition)
            case .ledger:
                ledgerTab
                    .transition(transition)
            case .budgets:
                budgetsTab
                    .transition(transition)
            case .journal:
                journalTab
                    .transition(transition)
            case .assistant:
                NavigationStack {
                    AIAssistantView(model: model, vault: vault)
                        .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
                }
                .transition(transition)
            case .settings:
                dashboardTab
                    .transition(transition)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .clipped()
        .animation(PocketZapIOSMotion.tabAnimation(reduceMotion: reduceMotion), value: selectedTab)
        .tint(theme.accent)
        .id(theme.accentHex)
    }
    #endif

    private var dashboardTab: some View {
        NavigationStack {
            DashboardView(
                model: model,
                onOpenLedger: { selectTab(.ledger) },
                onOpenSettings: { openProfileSettings() },
                onOpenAssistant: { openAssistant() },
                onOpenBudgets: { selectTab(.budgets) },
                onAddExpense: {
                    pendingIntent = .newExpense
                    selectTab(.ledger)
                },
                onAddIncome: {
                    pendingIntent = .newIncome
                    selectTab(.ledger)
                },
                onWriteJournal: { mood in
                    pendingIntent = mood.map { .newJournalWithMood($0) } ?? .newJournal
                    selectTab(.journal)
                }
            )
            .background(PocketZapColors.bg)
            #if os(iOS)
            .toolbar(.hidden, for: .navigationBar)
            #else
            .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            #endif
        }
    }

    private var ledgerTab: some View {
        NavigationStack {
            TransactionsView(
                model: model,
                intent: $pendingIntent,
                onNewJournal: {
                    pendingIntent = .newJournal
                    selectTab(.journal)
                },
                onManageAccounts: { openProfileSettings() },
                onOpenAssistant: { openAssistant() },
                onOpenSettings: { openProfileSettings() }
            )
            #if os(iOS)
            .toolbar(.hidden, for: .navigationBar)
            #else
            .toolbar {
                ToolbarItem(placement: .automatic) { assistantToolbarButton }
                ToolbarItem(placement: .automatic) { accountMenu }
            }
            #endif
        }
    }

    private var journalTab: some View {
        NavigationStack {
            JournalView(
                model: model,
                intent: $pendingIntent,
                onOpenAssistant: { openAssistant() },
                onOpenSettings: { openProfileSettings() }
            )
            #if os(iOS)
            .toolbar(.hidden, for: .navigationBar)
            #else
            .toolbar {
                ToolbarItem(placement: .automatic) { assistantToolbarButton }
                ToolbarItem(placement: .automatic) { accountMenu }
            }
            #endif
        }
    }

    private var budgetsTab: some View {
        NavigationStack {
            BudgetsView(
                model: model,
                intent: $pendingIntent,
                onOpenAssistant: { openAssistant() },
                onOpenSettings: { openProfileSettings() }
            )
            #if os(iOS)
            .toolbar(.hidden, for: .navigationBar)
            #else
            .toolbar {
                ToolbarItem(placement: .automatic) { assistantToolbarButton }
                ToolbarItem(placement: .automatic) { accountMenu }
            }
            #endif
        }
    }

    private var tabView: some View {
        TabView(selection: $selectedTab) {
            dashboardTab
                .tabItem { Label("Home", systemImage: "bolt.fill") }
                .tag(AppTab.dashboard)

            ledgerTab
                .tabItem { Label("Ledger", systemImage: "list.bullet.rectangle") }
                .tag(AppTab.ledger)

            journalTab
                .tabItem { Label("Journal", systemImage: "lock.doc") }
                .tag(AppTab.journal)

            budgetsTab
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

    private func selectTab(_ next: AppTab) {
        guard next != selectedTab else { return }
        if let from = selectedTab.peerIndex, let to = next.peerIndex {
            tabDirection = to >= from ? 1 : -1
        }
        #if os(iOS)
        withAnimation(PocketZapIOSMotion.tabAnimation(reduceMotion: reduceMotion)) {
            selectedTab = next
        }
        #else
        selectedTab = next
        #endif
    }

    private func openAssistant() {
        #if os(iOS)
        showAssistant = true
        #else
        selectedTab = .assistant
        #endif
    }

    private var assistantToolbarButton: some View {
        Button {
            openAssistant()
        } label: {
            Image(systemName: "sparkles")
        }
        .accessibilityLabel("AI assistant")
    }

    private func openProfileSettings() {
        #if os(iOS)
        showSettings = true
        #else
        selectedTab = .settings
        #endif
    }

    private var accountMenu: some View {
        Button {
            openProfileSettings()
        } label: {
            PocketZapProfileAvatar(
                name: profileName.isEmpty ? (model.authenticated ? model.owner : "Guest") : profileName,
                pictureURL: profilePicture,
                size: 32,
                statusColor: model.authenticated ? PocketZapColors.income : PocketZapColors.accent
            )
        }
        .buttonStyle(.plain)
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
