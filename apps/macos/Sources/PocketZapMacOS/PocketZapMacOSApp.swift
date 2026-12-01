import SwiftUI
import FeatureDashboard
import FeatureTransactions
import FeatureJournal
import FeatureBudgets
import FeatureSettings

@main
struct PocketZapMacOSApp: App {
    @State private var selection: SidebarSection? = .dashboard

    var body: some Scene {
        WindowGroup("PocketZap") {
            NavigationSplitView {
                List(SidebarSection.allCases, selection: $selection) { section in
                    Label(section.title, systemImage: section.icon)
                        .tag(section)
                }
                .navigationSplitViewColumnWidth(min: 180, ideal: 220)
            } detail: {
                switch selection ?? .dashboard {
                case .dashboard: DashboardView(ownerLabel: "guest")
                case .transactions: TransactionsView()
                case .journal: JournalView()
                case .budgets: BudgetsView()
                case .settings: SettingsView()
                }
            }
            .frame(minWidth: 900, minHeight: 620)
        }
    }
}

private enum SidebarSection: String, CaseIterable, Identifiable {
    case dashboard, transactions, journal, budgets, settings
    var id: String { rawValue }
    var title: String { rawValue.capitalized }
    var icon: String {
        switch self {
        case .dashboard: "bolt.fill"
        case .transactions: "list.bullet.rectangle"
        case .journal: "lock.doc"
        case .budgets: "chart.pie"
        case .settings: "gearshape"
        }
    }
}
