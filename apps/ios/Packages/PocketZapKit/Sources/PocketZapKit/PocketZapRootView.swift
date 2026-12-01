import SwiftUI
import DesignSystem
import RustBridge
import AppSecurity
import FeatureDashboard
import FeatureTransactions
import FeatureJournal
import FeatureBudgets
import FeatureSettings

public struct PocketZapRootView: View {
    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate

    @State private var showLogin = false
    @State private var isLocked = false
    @State private var didRunUnlock = false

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
        .preferredColorScheme(.dark)
        .tint(PocketZapColors.accent)
        .sheet(isPresented: $showLogin) {
            LoginView(model: model, vault: vault, biometricGate: biometricGate) {
                showLogin = false
            }
        }
        .task { await runUnlockFlow() }
    }

    private var tabs: some View {
        TabView {
            NavigationStack {
                DashboardView(model: model)
                    .background(PocketZapColors.bg)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Home", systemImage: "bolt.fill") }

            NavigationStack {
                TransactionsView(model: model)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Ledger", systemImage: "list.bullet.rectangle") }

            NavigationStack {
                JournalView(model: model)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Journal", systemImage: "lock.doc") }

            NavigationStack {
                BudgetsView(model: model)
                    .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Budgets", systemImage: "chart.pie") }

            NavigationStack {
                SettingsView(model: model, vault: vault, biometricGate: biometricGate) {
                    isLocked = true
                }
                .toolbar { ToolbarItem(placement: .automatic) { accountMenu } }
            }
            .tabItem { Label("Settings", systemImage: "gearshape") }
        }
        .tint(PocketZapColors.accent)
    }

    private var accountMenu: some View {
        Menu {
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
