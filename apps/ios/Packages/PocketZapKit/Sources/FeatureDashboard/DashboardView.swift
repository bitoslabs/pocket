import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

public struct DashboardView: View {
    private let model: AppModel

    public init(model: AppModel) {
        self.model = model
    }

    public var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: PocketZapSpacing.base) {
                header

                if !model.isAvailable {
                    PocketZapUnavailableBanner()
                }
                if let error = model.errorMessage {
                    PocketZapErrorBanner(message: error) { model.clearError() }
                }

                balanceCard
                totalsCard

                if !model.spendingByCategory.isEmpty {
                    spendingCard
                }

                if !(model.dashboard?.assetPositions.isEmpty ?? true) {
                    assetPositionsCard
                }
                if !model.budgetAlerts.isEmpty {
                    budgetAlertsCard
                }
                recentTransactionsCard

                if model.isLoading {
                    HStack {
                        Spacer()
                        ProgressView().tint(PocketZapColors.accent)
                        Spacer()
                    }
                    .padding(.vertical, PocketZapSpacing.sm)
                }
            }
            .padding(PocketZapSpacing.base)
            .frame(maxWidth: 900, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
        .background(PocketZapColors.bg)
        .task { await model.bootstrap() }
        .toolbar {
            ToolbarItem(placement: .automatic) {
                Button {
                    Task { await model.refreshAll() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                }
                .disabled(model.isLoading)
            }
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("PocketZap")
                        .font(.largeTitle.bold())
                        .foregroundStyle(PocketZapColors.accent)
                    Text(model.authenticated ? "Signed in as \(shortIdentity)" : "Local guest workspace")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.text2)
                }
                Spacer()
                syncBadge
            }
        }
    }

    private var shortIdentity: String {
        if let npub = model.npub, !npub.isEmpty {
            return npub.count > 16 ? "\(npub.prefix(10))…\(npub.suffix(4))" : npub
        }
        return model.owner
    }

    private var syncBadge: some View {
        let status = model.syncStatus
        let online = status?.online ?? false
        let pending = status?.pending ?? 0
        return HStack(spacing: PocketZapSpacing.xs) {
            Circle()
                .fill(online ? PocketZapColors.income : PocketZapColors.muted)
                .frame(width: 8, height: 8)
            Text(pending > 0 ? "\(pending) pending" : (online ? "Synced" : "Offline"))
                .font(.caption.weight(.medium))
                .foregroundStyle(PocketZapColors.text2)
        }
        .padding(.horizontal, PocketZapSpacing.md)
        .padding(.vertical, PocketZapSpacing.xs)
        .background(PocketZapColors.surface2)
        .clipShape(Capsule())
    }

    private var balanceCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                Text("Primary cash balance")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)

                HStack(alignment: .firstTextBaseline, spacing: PocketZapSpacing.sm) {
                    Text(PocketZapFormat.number(model.primaryBalance, decimals: decimals(for: model.primaryCurrency)))
                        .font(.system(size: 40, weight: .bold, design: .rounded))
                        .foregroundStyle(PocketZapColors.text)
                        .minimumScaleFactor(0.6)
                        .lineLimit(1)
                    Text(model.primaryCurrency)
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text2)
                }

                if model.primaryCurrency.uppercased() == "SATS" {
                    Text("≈ \(PocketZapFormat.btc(fromSats: model.primaryBalance))")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.text2)
                    if let quote = model.primaryPrice {
                        Text("1 BTC = \(PocketZapFormat.fiat(quote.btcRate, code: quote.currency))")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                }

                let others = model.dashboard?.balancesByCurrency
                    .filter { $0.key.uppercased() != model.primaryCurrency.uppercased() && abs($0.value) > 0.0000001 }
                    .sorted { $0.key < $1.key } ?? []
                if !others.isEmpty {
                    Divider().overlay(PocketZapColors.borderSoft)
                    VStack(alignment: .leading, spacing: PocketZapSpacing.xs) {
                        Text("Also held")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.muted)
                        ForEach(others, id: \.key) { entry in
                            HStack {
                                Text(entry.key)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(PocketZapColors.text2)
                                Spacer()
                                Text(PocketZapFormat.amount(entry.value, currency: entry.key))
                                    .font(.caption.monospacedDigit())
                                    .foregroundStyle(PocketZapColors.text)
                            }
                        }
                    }
                }
            }
        }
    }

    private var totalsCard: some View {
        let totals = model.dashboard?.periodTotals
        return PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                PocketZapSectionHeader("This month", subtitle: "Operating totals from the Rust ledger")
                HStack(alignment: .top, spacing: PocketZapSpacing.base) {
                    PocketZapStatTile(
                        title: "Income",
                        value: PocketZapFormat.amount(totals?.income ?? 0, currency: model.primaryCurrency),
                        tint: PocketZapColors.income
                    )
                    PocketZapStatTile(
                        title: "Expenses",
                        value: PocketZapFormat.amount(totals?.expenses ?? 0, currency: model.primaryCurrency),
                        tint: PocketZapColors.expense
                    )
                }
                HStack(alignment: .top, spacing: PocketZapSpacing.base) {
                    PocketZapStatTile(
                        title: "Invested",
                        value: PocketZapFormat.amount(totals?.invested ?? 0, currency: model.primaryCurrency),
                        tint: PocketZapColors.zap
                    )
                    PocketZapStatTile(
                        title: "Net cash flow",
                        value: PocketZapFormat.amount(totals?.netCashFlow ?? 0, currency: model.primaryCurrency),
                        tint: (totals?.netCashFlow ?? 0) >= 0 ? PocketZapColors.income : PocketZapColors.expense
                    )
                }
            }
        }
    }

    private var assetPositionsCard: some View {
        let positions = (model.dashboard?.assetPositions.values).map { Array($0) } ?? []
        let sorted = positions.sorted { $0.assetId < $1.assetId }
        return PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                PocketZapSectionHeader("Asset positions", subtitle: "Quantity and cost basis")
                ForEach(sorted, id: \.assetId) { position in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(assetName(for: position.assetId))
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(PocketZapColors.text)
                            Text(position.assetId)
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 2) {
                            Text(PocketZapFormat.number(position.quantity, decimals: 8))
                                .font(.subheadline.monospacedDigit())
                                .foregroundStyle(PocketZapColors.text)
                            Text("Cost \(PocketZapFormat.number(position.costBasis, decimals: 2))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    }
                    if position.assetId != sorted.last?.assetId {
                        Divider().overlay(PocketZapColors.borderSoft)
                    }
                }
            }
        }
    }

    private var budgetAlertsCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                PocketZapSectionHeader("Budget alerts", subtitle: "Approaching or over limit")
                ForEach(model.budgetAlerts) { progress in
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text(model.budgets.first(where: { $0.id == progress.budgetId })?.name ?? progress.budgetId)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(PocketZapColors.text)
                            Spacer()
                            PocketZapBadge(healthTitle(progress), tint: healthColor(progress))
                        }
                        PocketZapProgressBar(
                            value: max(0, min(1, progress.percentage / 100)),
                            tint: healthColor(progress)
                        )
                        Text("\(PocketZapFormat.number(progress.spent, decimals: 2)) of \(PocketZapFormat.number(progress.limit, decimals: 2)) · \(PocketZapFormat.percent(progress.percentage))")
                            .font(.caption2.monospacedDigit())
                            .foregroundStyle(PocketZapColors.muted)
                    }
                }
            }
        }
    }

    private var recentTransactionsCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                PocketZapSectionHeader("Recent transactions", subtitle: "Newest first")
                if model.recentTransactions.isEmpty {
                    PocketZapEmptyState(
                        title: "No transactions yet",
                        message: "Add income or expenses from the Ledger tab.",
                        systemImage: "list.bullet.rectangle"
                    )
                } else {
                    ForEach(model.recentTransactions) { tx in
                        dashboardTransactionRow(tx)
                        if tx.id != model.recentTransactions.last?.id {
                            Divider().overlay(PocketZapColors.borderSoft)
                        }
                    }
                }
            }
        }
    }

    private func dashboardTransactionRow(_ tx: TransactionDTO) -> some View {
        let type = tx.txType ?? .expense
        return HStack(spacing: PocketZapSpacing.sm) {
            Image(systemName: type.systemImage)
                .foregroundStyle(tint(for: type))
            VStack(alignment: .leading, spacing: 2) {
                Text(tx.description?.isEmpty == false ? tx.description! : type.title)
                    .font(.subheadline)
                    .foregroundStyle(PocketZapColors.text)
                    .lineLimit(1)
                Text(PocketZapFormat.dateTime(ms: tx.createdAt))
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            Text("\(signedPrefix(type))\(PocketZapFormat.number(tx.amount, decimals: decimals(for: tx.unit))) \(tx.unit)")
                .font(.subheadline.monospacedDigit())
                .foregroundStyle(tint(for: type))
        }
    }

    private func assetName(for id: String) -> String {
        model.assets.first(where: { $0.id == id })?.name ?? id
    }

    private func tint(for type: TxType) -> Color {
        switch type {
        case .income, .investmentReturn: return PocketZapColors.income
        case .expense, .investment: return PocketZapColors.expense
        case .transfer, .adjustment: return PocketZapColors.text2
        }
    }

    private func signedPrefix(_ type: TxType) -> String {
        switch type {
        case .income, .investmentReturn: return "+"
        case .expense, .investment: return "−"
        default: return ""
        }
    }

    private func decimals(for currency: String) -> Int {
        ["SATS", "LAK", "JPY", "VND", "KHR"].contains(currency.uppercased()) ? 0 : 2
    }

    private func healthColor(_ progress: BudgetProgressDTO) -> Color {
        switch progress.healthValue {
        case .onTrack: return PocketZapColors.income
        case .warning: return PocketZapColors.zap
        case .danger: return PocketZapColors.expense
        case .overBudget: return PocketZapColors.expense
        case nil: return PocketZapColors.accent
        }
    }

    private func healthTitle(_ progress: BudgetProgressDTO) -> String {
        progress.healthValue?.title ?? progress.health
    }

    // MARK: - Spending by category

    private var spendingCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                PocketZapSectionHeader("Spending by category", subtitle: "Last 30 days")
                ForEach(Array(model.spendingByCategory.prefix(6))) { item in
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: PocketZapSpacing.sm) {
                            Text("\(item.icon) \(item.name)")
                                .foregroundStyle(PocketZapColors.text)
                            Spacer(minLength: 8)
                            Text(PocketZapFormat.number(item.amount, decimals: 0))
                                .font(.callout.weight(.medium))
                                .foregroundStyle(PocketZapColors.text2)
                            Text(String(format: "%.0f%%", item.percentage))
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                                .frame(width: 40, alignment: .trailing)
                        }
                        GeometryReader { geometry in
                            ZStack(alignment: .leading) {
                                Capsule()
                                    .fill(PocketZapColors.surface2)
                                Capsule()
                                    .fill(categoryColor(item.color))
                                    .frame(width: max(4, geometry.size.width * fraction(item.percentage)))
                            }
                        }
                        .frame(height: 8)
                    }
                }
            }
        }
    }

    private func fraction(_ percentage: Double) -> CGFloat {
        CGFloat(min(max(percentage / 100.0, 0), 1))
    }

    private func categoryColor(_ hex: String) -> Color {
        var value = hex.trimmingCharacters(in: .whitespacesAndNewlines)
        if value.hasPrefix("#") {
            value.removeFirst()
        }
        guard value.count == 6, let rgb = UInt64(value, radix: 16) else {
            return PocketZapColors.accent
        }
        return Color(
            red: Double((rgb >> 16) & 0xFF) / 255.0,
            green: Double((rgb >> 8) & 0xFF) / 255.0,
            blue: Double(rgb & 0xFF) / 255.0
        )
    }
}
