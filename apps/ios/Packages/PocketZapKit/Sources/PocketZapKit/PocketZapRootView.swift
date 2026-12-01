import SwiftUI
import FeatureDashboard
import FeatureTransactions
import FeatureJournal
import FeatureBudgets
import FeatureSettings

public struct PocketZapRootView: View {
    private let ownerLabel: String

    public init(ownerLabel: String) {
        self.ownerLabel = ownerLabel
    }

    public var body: some View {
        TabView {
            DashboardView(ownerLabel: ownerLabel)
                .tabItem { Label("Home", systemImage: "bolt.fill") }
            TransactionsView()
                .tabItem { Label("Ledger", systemImage: "list.bullet.rectangle") }
            JournalView()
                .tabItem { Label("Journal", systemImage: "lock.doc") }
            BudgetsView()
                .tabItem { Label("Budgets", systemImage: "chart.pie") }
            SettingsView()
                .tabItem { Label("Settings", systemImage: "gearshape") }
        }
    }
}
