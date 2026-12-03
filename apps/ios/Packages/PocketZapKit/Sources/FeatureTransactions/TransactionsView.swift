import Foundation
import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
#if os(iOS)
import UIKit
#endif

public struct TransactionsView: View {
    @Environment(\.pocketZapCompact) private var compact
    private let model: AppModel
    private let intent: Binding<PocketZapIntent?>
    private let onManageAccounts: () -> Void

    @State private var filter: TxType? = nil
    @State private var searchText = ""
    @State private var isSearchExpanded = false
    @State private var isFilterExpanded = false
    @State private var sheet: TxSheet?
    @State private var pendingDelete: TransactionDTO?
    @AppStorage("pocketzap.ledgerUnit") private var ledgerUnit = "sats"
    @AppStorage("pocketzap.priceCurrency") private var priceCurrency = "USD"
    @AppStorage("pocketzap.hideBalances") private var hideBalances = false
    @State private var monthAnchor = Calendar.current.date(
        from: Calendar.current.dateComponents([.year, .month], from: Date())
    ) ?? Date()

    public init(
        model: AppModel,
        intent: Binding<PocketZapIntent?> = .constant(nil),
        onManageAccounts: @escaping () -> Void = {}
    ) {
        self.model = model
        self.intent = intent
        self.onManageAccounts = onManageAccounts
    }

    public var body: some View {
        VStack(spacing: 0) {
            header
            content
        }
        .background(PocketZapColors.bg)
        .task {
            await model.bootstrap()
            var codes = Set([priceCurrency.uppercased()])
            for account in model.accounts { codes.insert(account.currency.uppercased()) }
            for tx in model.transactions { codes.insert(tx.unit.uppercased()) }
            codes.remove("SATS")
            codes.remove("BTC")
            codes.remove("")
            for code in codes {
                let hasRate = model.prices.contains {
                    $0.currency.caseInsensitiveCompare(code) == .orderedSame && $0.btcRate > 0
                }
                if !hasRate {
                    _ = await model.refreshRate(currency: code)
                }
            }
        }
        .onAppear { consumeIntent() }
        .onChange(of: intent.wrappedValue) { _, _ in consumeIntent() }
        .sheet(item: $sheet) { destination in
            switch destination {
            case .create(let type):
                TransactionEditorView(model: model, existing: nil, initialType: type)
            case .edit(let transaction):
                TransactionEditorView(model: model, existing: transaction)
            case .duplicate(let transaction):
                TransactionEditorView(model: model, existing: nil, duplicateFrom: transaction)
            case .quickAdd:
                QuickAddView(
                    onSelect: { type in sheet = .create(type: type) },
                    onManageAccounts: {
                        sheet = nil
                        onManageAccounts()
                    }
                )
            }
        }
        .confirmationDialog(
            "Delete transaction?",
            isPresented: Binding(
                get: { pendingDelete != nil },
                set: { if !$0 { pendingDelete = nil } }
            ),
            titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) {
                if let transaction = pendingDelete {
                    Task { await model.deleteTransaction(transaction) }
                }
                pendingDelete = nil
            }
            Button("Cancel", role: .cancel) { pendingDelete = nil }
        } message: {
            Text("This entry will be removed from your ledger on every synced device.")
        }
    }

    private var header: some View {
        let subtitle: String = {
            if let stats = model.stats {
                let bal = hideBalances ? "••••" : PocketZapFormat.amount(stats.balance, currency: model.primaryCurrency)
                return "\(stats.transactionCount) transactions · \(bal)"
            }
            return "\(model.transactions.count) transactions"
        }()
        return PocketZapPageHeader(
            systemImage: "list.bullet.rectangle",
            title: "Ledger",
            subtitle: subtitle
        ) {
            PocketZapHeaderIconButton(
                systemImage: isSearchExpanded ? "xmark" : "magnifyingglass",
                label: isSearchExpanded ? "Close search" : "Search ledger",
                active: isSearchExpanded || !searchText.isEmpty
            ) {
                withAnimation(.easeInOut(duration: 0.2)) {
                    isSearchExpanded.toggle()
                    if !isSearchExpanded { searchText = "" }
                }
            }
            PocketZapHeaderIconButton(
                systemImage: "slider.horizontal.3",
                label: "Filter transactions",
                active: isFilterExpanded || filter != nil
            ) {
                withAnimation(.easeInOut(duration: 0.2)) {
                    isFilterExpanded.toggle()
                }
            }
        }
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.top, PocketZapSpacing.sm)
        .padding(.bottom, PocketZapSpacing.sm)
    }

    private var filterBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: PocketZapSpacing.sm) {
                filterChip(title: "All", active: filter == nil) { filter = nil }
                ForEach(TxType.allCases) { type in
                    filterChip(title: type.title, active: filter == type) { filter = type }
                }
            }
            .padding(.horizontal, PocketZapSpacing.lg)
        }
        .padding(.bottom, PocketZapSpacing.sm)
    }

    private func filterChip(title: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption.weight(.semibold))
                .padding(.horizontal, PocketZapSpacing.md)
                .padding(.vertical, 6)
                .background(
                    Group {
                        if active {
                            PocketZapTheme.accentGradient
                        } else {
                            PocketZapColors.surface2
                        }
                    }
                )
                .foregroundStyle(active ? Color.white : PocketZapColors.text2)
                .overlay(
                    Capsule().strokeBorder(
                        active ? Color.white.opacity(0.18) : PocketZapColors.borderSoft,
                        lineWidth: 1
                    )
                )
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private var searchField: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(PocketZapColors.muted)
            TextField("Search description, category, account", text: $searchText)
                .textFieldStyle(.plain)
                .foregroundStyle(PocketZapColors.text)
            if !searchText.isEmpty {
                Button {
                    searchText = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(PocketZapColors.muted)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.surface2)
        .overlay(
            RoundedRectangle(cornerRadius: PocketZapTheme.controlRadius, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: PocketZapTheme.controlRadius, style: .continuous))
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.bottom, PocketZapSpacing.sm)
    }

    @ViewBuilder
    private var content: some View {
        if !model.isAvailable {
            ScrollView {
                VStack(spacing: PocketZapSpacing.lg) {
                    PocketZapUnavailableBanner()
                    PocketZapEmptyState(
                        title: "No ledger data",
                        message: "Ledger entries are served by the shared Rust core.",
                        systemImage: "list.bullet.rectangle"
                    )
                }
                .padding(PocketZapSpacing.lg)
            }
        } else {
            ScrollView {
                VStack(spacing: PocketZapSpacing.sm) {
                    monthNav
                        .padding(.horizontal, PocketZapSpacing.lg)

                    if !model.transactions.isEmpty {
                        statGrid
                            .padding(.horizontal, PocketZapSpacing.lg)
                        splitCard
                            .padding(.horizontal, PocketZapSpacing.lg)
                        donutCard
                            .padding(.horizontal, PocketZapSpacing.lg)
                        budgetsCard
                            .padding(.horizontal, PocketZapSpacing.lg)
                    }

                    if let error = model.errorMessage {
                        PocketZapErrorBanner(message: error) { model.clearError() }
                            .padding(.horizontal, PocketZapSpacing.lg)
                    }

                    if isFilterExpanded || filter != nil {
                        filterBar
                            .transition(.move(edge: .top).combined(with: .opacity))
                    }
                    if isSearchExpanded || !searchText.isEmpty {
                        searchField
                            .transition(.move(edge: .top).combined(with: .opacity))
                    }

                    if filteredTransactions.isEmpty {
                        let hasAnyData = !model.transactions.isEmpty
                        let monthIsEmpty = monthTransactions.isEmpty
                        PocketZapEmptyState(
                            title: !hasAnyData
                                ? "No transactions yet"
                                : monthIsEmpty
                                    ? "No transactions in this month"
                                    : "No matching transactions",
                            message: !hasAnyData
                                ? "Record income, spending, transfers or investments to start your ledger."
                                : monthIsEmpty
                                    ? "Move to another month or add a new entry."
                                    : "Try a different search or filter, or add a new entry.",
                            systemImage: "list.bullet.rectangle",
                            actionTitle: !hasAnyData || monthIsEmpty
                                ? "Add transaction"
                                : "Clear filters",
                            action: {
                                if !hasAnyData || monthIsEmpty {
                                    sheet = .create(type: nil)
                                } else {
                                    clearFilters()
                                }
                            }
                        )
                        .padding(.horizontal, PocketZapSpacing.lg)
                    }

                    ledgerSection
                        .padding(.horizontal, PocketZapSpacing.lg)
                }
                .padding(.bottom, PocketZapSpacing.xl)
            }
            .refreshable { await model.refreshAll() }
        }
    }

    private var monthNav: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            Button {
                shiftMonth(-1)
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(PocketZapColors.text2)
                    .frame(width: 36, height: 34)
            }
            .buttonStyle(.plain)

            Spacer(minLength: 0)

            Text(monthAnchor.formatted(.dateTime.month(.wide).year()))
                .font(.headline.weight(.semibold))
                .foregroundStyle(PocketZapColors.text)

            Spacer(minLength: 0)

            Button {
                shiftMonth(1)
            } label: {
                Image(systemName: "chevron.right")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(PocketZapColors.text2)
                    .frame(width: 36, height: 34)
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, PocketZapSpacing.xs)
        .padding(.vertical, 4)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(PocketZapTheme.cardGradient)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    private var statGrid: some View {
        let totals = monthTotals
        return VStack(spacing: PocketZapSpacing.sm) {
            LazyVGrid(
                columns: [
                    GridItem(.flexible(), spacing: PocketZapSpacing.sm),
                    GridItem(.flexible(), spacing: PocketZapSpacing.sm),
                ],
                spacing: PocketZapSpacing.sm
            ) {
                statTile(
                    icon: "arrow.down.left",
                    value: hideBalances ? "••••" : fmtSats(totals.income),
                    label: "in · this month",
                    secondary: hideBalances ? nil : (isSatsLedger ? fiatText(sats: totals.income) : nil),
                    tint: PocketZapColors.income
                )
                statTile(
                    icon: "arrow.up.right",
                    value: hideBalances ? "••••" : fmtSats(totals.spending),
                    label: "out · this month",
                    secondary: hideBalances ? nil : (isSatsLedger ? fiatText(sats: totals.spending) : nil),
                    tint: PocketZapColors.expense
                )
                statTile(
                    icon: "chart.line.uptrend.xyaxis",
                    value: hideBalances ? "••••" : fmtSats(totals.invested),
                    label: "invested · this month",
                    secondary: nil,
                    tint: PocketZapColors.income
                )
                statTile(
                    icon: "arrow.left.arrow.right",
                    value: hideBalances ? "••••" : "\(totals.net >= 0 ? "+" : "−")\(fmtSats(abs(totals.net)))",
                    label: "net cash flow",
                    secondary: hideBalances ? nil : (totals.returned > 0 ? "returned \(fmtSats(totals.returned))" : nil),
                    tint: totals.net >= 0 ? PocketZapColors.income : PocketZapColors.expense
                )
            }

            HStack(spacing: PocketZapSpacing.sm) {
                Text("\(monthTransactions.count)")
                    .font(.title3.weight(.bold).monospacedDigit())
                    .foregroundStyle(PocketZapColors.text)
                Text("transactions")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                Spacer()
            }
            .padding(.horizontal, PocketZapSpacing.md)
            .padding(.vertical, PocketZapSpacing.sm)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(PocketZapTheme.cardGradient)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        }
    }

    private func statTile(
        icon: String,
        value: String,
        label: String,
        secondary: String?,
        tint: Color
    ) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            HStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 11, weight: .bold))
                Text(value)
                    .font(.system(size: 18, weight: .semibold).monospacedDigit())
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
            .foregroundStyle(tint)
            Text(label)
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
            if let secondary {
                Text(secondary)
                    .font(.system(size: 10, weight: .medium).monospacedDigit())
                    .foregroundStyle(PocketZapColors.muted)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(compact ? 10 : 14)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(PocketZapTheme.cardGradient)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    private var splitCard: some View {
        let totals = monthTotals
        let total = totals.income + totals.spending
        let fraction = total > 0 ? totals.income / total : 0.5
        return PocketZapCard {
            Text("Income vs spending")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(PocketZapColors.text)
            GeometryReader { geometry in
                HStack(spacing: 2) {
                    Capsule()
                        .fill(PocketZapColors.income)
                        .frame(width: max(0, geometry.size.width * fraction))
                    Capsule()
                        .fill(PocketZapColors.expense)
                }
            }
            .frame(height: 10)
            .padding(.vertical, PocketZapSpacing.sm)
            HStack {
                HStack(spacing: 4) {
                    Text("in")
                        .foregroundStyle(PocketZapColors.muted)
                    Text("+\(fmtSats(totals.income))")
                        .foregroundStyle(PocketZapColors.income)
                }
                Spacer()
                HStack(spacing: 4) {
                    Text("out")
                        .foregroundStyle(PocketZapColors.muted)
                    Text("−\(fmtSats(totals.spending))")
                        .foregroundStyle(PocketZapColors.expense)
                }
            }
            .font(.caption.weight(.semibold).monospacedDigit())
        }
    }

    private var donutCard: some View {
        let slices = donutSlices
        let total = slices.reduce(0) { $0 + $1.amount }
        return PocketZapCard {
            Text("Where the sats went")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(PocketZapColors.text)
            if total <= 0 {
                Text("No spending this month yet — the donut is hungry.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                    .padding(.vertical, PocketZapSpacing.sm)
            } else {
                HStack(spacing: PocketZapSpacing.lg) {
                    ZStack {
                        Circle()
                            .stroke(PocketZapColors.surface3, lineWidth: 16)
                        ForEach(donutSegments(slices: slices, total: total)) { segment in
                            Circle()
                                .trim(from: segment.start, to: segment.end)
                                .stroke(
                                    segment.color,
                                    style: StrokeStyle(lineWidth: 16, lineCap: .butt)
                                )
                                .rotationEffect(.degrees(-90))
                        }
                        VStack(spacing: 1) {
                            Text(fmtSats(total))
                                .font(.headline.weight(.bold).monospacedDigit())
                                .foregroundStyle(PocketZapColors.text)
                            Text("spent")
                                .font(.system(size: 9, weight: .semibold))
                                .textCase(.uppercase)
                                .tracking(0.4)
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    }
                    .frame(width: 132, height: 132)

                    VStack(alignment: .leading, spacing: 6) {
                        ForEach(slices) { slice in
                            HStack(spacing: 7) {
                                RoundedRectangle(cornerRadius: 2, style: .continuous)
                                    .fill(slice.color)
                                    .frame(width: 9, height: 9)
                                Text(slice.name)
                                    .font(.caption2)
                                    .foregroundStyle(PocketZapColors.text2)
                                    .lineLimit(1)
                                Spacer(minLength: 4)
                                Text(fmtSats(slice.amount))
                                    .font(.caption2.weight(.semibold).monospacedDigit())
                                    .foregroundStyle(PocketZapColors.text)
                                Text(PocketZapFormat.percent((slice.amount / total) * 100))
                                    .font(.system(size: 10, weight: .medium).monospacedDigit())
                                    .foregroundStyle(PocketZapColors.muted)
                                    .frame(width: 34, alignment: .trailing)
                            }
                        }
                    }
                }
                .padding(.top, PocketZapSpacing.sm)
            }
        }
    }

    private var budgetsCard: some View {
        let rows = budgetRows
        return PocketZapCard {
            HStack {
                Text("Budgets")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Spacer()
                Text("\(rows.count)")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(PocketZapColors.muted)
            }
            if rows.isEmpty {
                Text("No budgets yet. Set monthly limits in Budgets.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                    .padding(.vertical, PocketZapSpacing.sm)
            } else {
                ForEach(rows.prefix(4)) { row in
                    VStack(spacing: 5) {
                        HStack {
                            Text(row.name)
                                .font(.caption)
                                .foregroundStyle(PocketZapColors.text2)
                                .lineLimit(1)
                            Spacer()
                            Text("\(fmtSats(row.spent)) / \(fmtSats(row.limit))")
                                .font(.caption2.weight(.semibold).monospacedDigit())
                                .foregroundStyle(row.tint)
                        }
                        PocketZapProgressBar(
                            value: min(max(row.percentage / 100, 0), 1),
                            tint: row.tint,
                            height: 7,
                            label: row.name
                        )
                    }
                    .padding(.top, PocketZapSpacing.xs)
                }
            }
        }
    }

    @ViewBuilder
    private var ledgerSection: some View {
        if !groupedTransactions.isEmpty {
            LazyVStack(spacing: PocketZapSpacing.sm, pinnedViews: [.sectionHeaders]) {
                HStack(alignment: .center, spacing: PocketZapSpacing.sm) {
                    Text(filter == nil && searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                         ? "All transactions"
                         : "Filtered transactions")
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Spacer(minLength: 0)
                    if fiatQuote != nil {
                        unitToggle
                    }
                }
                .padding(.top, PocketZapSpacing.xs)

                ForEach(groupedTransactions) { group in
                    Section {
                        ForEach(group.items) { transaction in
                            transactionRow(transaction)
                                .contentShape(Rectangle())
                                .onTapGesture { sheet = .edit(transaction) }
                                .contextMenu {
                                    Button {
                                        sheet = .edit(transaction)
                                    } label: {
                                        Label("Edit", systemImage: "pencil")
                                    }
                                    Button {
                                        sheet = .duplicate(transaction)
                                    } label: {
                                        Label("Duplicate", systemImage: "doc.on.doc")
                                    }
                                    Button(role: .destructive) {
                                        pendingDelete = transaction
                                    } label: {
                                        Label("Delete", systemImage: "trash")
                                    }
                                }
                        }
                    } header: {
                        HStack {
                            Text(dayLabel(group.day))
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(PocketZapColors.text2)
                            Spacer()
                            Text("\(group.items.count) \(group.items.count == 1 ? "entry" : "entries")")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                        }
                        .padding(.vertical, 6)
                        .background(PocketZapColors.bg)
                    }
                }
            }
        }
    }

    private func shiftMonth(_ delta: Int) {
        if let next = Calendar.current.date(byAdding: .month, value: delta, to: monthAnchor) {
            withAnimation(.easeInOut(duration: 0.18)) {
                monthAnchor = next
            }
        }
    }

    private var isSatsLedger: Bool {
        model.primaryCurrency.uppercased() == "SATS"
    }

    private var monthTransactions: [TransactionDTO] {
        let calendar = Calendar.current
        return model.transactions.filter { transaction in
            let date = Date(timeIntervalSince1970: TimeInterval(transaction.createdAt) / 1000)
            return calendar.isDate(date, equalTo: monthAnchor, toGranularity: .month)
        }
    }

    private var monthTotals: (
        income: Double,
        spending: Double,
        invested: Double,
        returned: Double,
        net: Double
    ) {
        let primary = model.primaryCurrency.uppercased()
        var income = 0.0
        var spending = 0.0
        var invested = 0.0
        var returned = 0.0
        for transaction in monthTransactions where transaction.unit.uppercased() == primary {
            guard let type = transaction.txType else { continue }
            switch type {
            case .income: income += transaction.amount
            case .expense: spending += transaction.amount
            case .investment: invested += transaction.amount
            case .investmentReturn: returned += transaction.amount
            default: break
            }
        }
        return (income, spending, invested, returned, income - spending)
    }

    private var spendingSlices: [CategorySlice] {
        let primary = model.primaryCurrency.uppercased()
        var buckets: [String: Double] = [:]
        for transaction in monthTransactions
            where transaction.txType == .expense && transaction.unit.uppercased() == primary {
            let id = transaction.category.flatMap { $0.isEmpty ? nil : $0 } ?? "uncategorized"
            buckets[id, default: 0] += transaction.amount
        }
        return buckets
            .map { id, amount in
                let category = model.categoryLookup[id]
                return CategorySlice(
                    id: id,
                    name: category?.name ?? (id == "uncategorized" ? "Uncategorized" : displayCategory(id)),
                    color: Color(hex: category?.color ?? "") ?? PocketZapColors.accent,
                    amount: amount
                )
            }
            .sorted { $0.amount > $1.amount }
    }

    private var donutSlices: [CategorySlice] {
        let all = spendingSlices
        let top = Array(all.prefix(5))
        let rest = all.dropFirst(5).reduce(0) { $0 + $1.amount }
        guard rest > 0 else { return top }
        return top + [
            CategorySlice(
                id: "__other",
                name: "Other",
                color: PocketZapColors.text2,
                amount: rest
            )
        ]
    }

    private func donutSegments(slices: [CategorySlice], total: Double) -> [DonutSegment] {
        guard total > 0 else { return [] }
        var accumulated = 0.0
        return slices.map { slice in
            let start = accumulated / total
            accumulated += slice.amount
            let end = accumulated / total
            return DonutSegment(
                id: slice.id,
                color: slice.color,
                start: CGFloat(start),
                end: CGFloat(max(start, end - 0.004))
            )
        }
    }

    private var budgetRows: [BudgetRow] {
        model.budgetProgress.compactMap { progress in
            guard let budget = model.budgets.first(where: { $0.id == progress.budgetId }) else {
                return nil
            }
            let category = model.categoryLookup[budget.categoryId]
            let tint: Color
            if let health = progress.healthValue, health == .danger || health == .overBudget {
                tint = PocketZapColors.expense
            } else if progress.healthValue == .warning {
                tint = PocketZapColors.zap
            } else {
                tint = Color(hex: category?.color ?? "") ?? PocketZapColors.accent
            }
            return BudgetRow(
                id: progress.budgetId,
                name: category?.name ?? budget.name,
                spent: progress.spent,
                limit: progress.limit,
                percentage: progress.percentage,
                tint: tint
            )
        }
        .sorted { $0.percentage > $1.percentage }
    }

    private func fmtSats(_ value: Double) -> String {
        let amount = abs(value)
        if amount >= 1_000_000 {
            return String(format: "%.1fM", amount / 1_000_000).replacingOccurrences(of: ".0M", with: "M")
        }
        if amount >= 10_000 {
            return String(format: "%.1fk", amount / 1_000).replacingOccurrences(of: ".0k", with: "k")
        }
        return PocketZapFormat.number(amount, decimals: 0)
    }

    private func consumeIntent() {
        guard let value = intent.wrappedValue else { return }
        switch value {
        case .quickAdd:
            sheet = .quickAdd
        case .newExpense:
            sheet = .create(type: .expense)
        case .newIncome:
            sheet = .create(type: .income)
        case .newJournal, .newBudget:
            return
        }
        intent.wrappedValue = nil
    }

    private var groupedTransactions: [TransactionDayGroup] {
        let calendar = Calendar.current
        let groups = Dictionary(grouping: filteredTransactions) { transaction in
            calendar.startOfDay(for: Date(timeIntervalSince1970: TimeInterval(transaction.createdAt) / 1000))
        }
        return groups
            .map { TransactionDayGroup(day: $0.key, items: $0.value) }
            .sorted { $0.day > $1.day }
    }

    private func dayLabel(_ day: Date) -> String {
        if Calendar.current.isDateInToday(day) { return "Today" }
        if Calendar.current.isDateInYesterday(day) { return "Yesterday" }
        return day.formatted(.dateTime.weekday(.wide).month(.abbreviated).day())
    }

    private func clearFilters() {
        filter = nil
        searchText = ""
    }

    private var filteredTransactions: [TransactionDTO] {
        monthTransactions
            .filter { transaction in
                if let filter, transaction.txType != filter { return false }
                let needle = searchText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                guard !needle.isEmpty else { return true }
                let haystack = [
                    transaction.description ?? "",
                    transaction.category ?? "",
                    accountName(transaction.accountId) ?? "",
                    accountName(transaction.fromAccountId) ?? "",
                    accountName(transaction.toAccountId) ?? "",
                    assetName(transaction.assetId) ?? "",
                ].joined(separator: " ").lowercased()
                return haystack.contains(needle)
            }
            .sorted { $0.createdAt > $1.createdAt }
    }

    private var fiatQuote: PriceQuoteDTO? {
        guard let quote = model.prices.first(where: {
            $0.currency.caseInsensitiveCompare(priceCurrency) == .orderedSame
        }), quote.btcRate > 0 else { return nil }
        return quote
    }

    private var showsFiatPrimary: Bool {
        ledgerUnit == "fiat" && fiatQuote != nil
    }

    private var unitToggle: some View {
        HStack(spacing: 2) {
            unitToggleButton("Sats", unit: "sats")
            if let quote = fiatQuote {
                unitToggleButton(quote.currency.uppercased(), unit: "fiat")
            }
        }
        .padding(2)
        .background(PocketZapColors.surface2)
        .overlay(Capsule().strokeBorder(PocketZapColors.borderSoft, lineWidth: 1))
        .clipShape(Capsule())
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Ledger display unit")
    }

    private func unitToggleButton(_ label: String, unit: String) -> some View {
        let active = ledgerUnit == unit
        return Button {
            withAnimation(.easeInOut(duration: 0.15)) {
                ledgerUnit = unit
            }
        } label: {
            Text(label)
                .font(.system(size: 10, weight: .bold))
                .tracking(0.2)
                .padding(.horizontal, 9)
                .padding(.vertical, 4)
                .foregroundStyle(active ? Color.white : PocketZapColors.muted)
                .background(active ? PocketZapColors.accent : Color.clear)
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(active ? .isSelected : AccessibilityTraits())
    }

    /// Fiat value for a sats amount at the cached rate, or nil when unavailable.
    private func fiatText(sats: Double) -> String? {
        guard let quote = fiatQuote, sats.isFinite else { return nil }
        let value = (sats / 100_000_000) * quote.btcRate
        guard value.isFinite, value > 0 else { return nil }
        return PocketZapFormat.amount(value, currency: priceCurrency)
    }

    private func satsValue(for transaction: TransactionDTO) -> Double? {
        let unit = transaction.unit.uppercased()
        if unit.isEmpty || unit == "SATS" {
            return abs(transaction.amount)
        }
        if let sats = transaction.satsAmount, sats > 0 {
            return Double(sats)
        }
        if unit == "BTC" {
            return abs(transaction.amount) * 100_000_000
        }
        if unit == priceCurrency.uppercased(), let quote = fiatQuote {
            return (abs(transaction.amount) / quote.btcRate) * 100_000_000
        }
        return nil
    }

    /// Primary/secondary amounts in the selected unit. A sats-denominated entry
    /// converts to fiat; a fiat-denominated entry converts back to sats when a
    /// snapshot or a usable rate is available.
    private func amountText(
        for transaction: TransactionDTO,
        type: TxType
    ) -> (primary: String, secondary: String?) {
        let sign = signPrefix(type)
        let unit = transaction.unit.uppercased()
        let amount = abs(transaction.amount)
        let isSatsUnit = unit.isEmpty || unit == "SATS"
        let sats = satsValue(for: transaction)

        let satsText = sats.map { "⚡ \(PocketZapFormat.number($0, decimals: 0)) sats" }
        let primarySatsText = sats.map { "\(PocketZapFormat.number($0, decimals: 0)) sats" }
        let ownText = isSatsUnit
            ? primarySatsText
            : "\(PocketZapFormat.number(amount, decimals: decimals(for: unit))) \(unit)"
        let fiat = sats.flatMap { fiatText(sats: $0) }

        if showsFiatPrimary {
            if isSatsUnit {
                if let fiat {
                    return ("\(sign)\(fiat)", satsText)
                }
                return ("\(sign)\(primarySatsText ?? ownText ?? "")", nil)
            }
            if let ownText {
                return ("\(sign)\(ownText)", satsText)
            }
            if let fiat {
                return ("\(sign)\(fiat)", satsText)
            }
            return ("\(sign)\(PocketZapFormat.number(amount, decimals: 2)) \(unit)", nil)
        }

        if let primarySatsText {
            return ("\(sign)\(primarySatsText)", isSatsUnit ? fiat.map { "≈ \($0)" } : ownText)
        }
        return ("\(sign)\(ownText ?? PocketZapFormat.number(amount, decimals: 2))", nil)
    }

    private func subtitle(for transaction: TransactionDTO, title: String) -> String {
        let normalizedTitle = title.lowercased()
        var parts: [String] = []
        if let account = accountName(transaction.accountId),
           !account.isEmpty,
           account.lowercased() != normalizedTitle {
            parts.append(account)
        }
        if let category = transaction.category, !category.isEmpty {
            let name = displayCategory(category)
            if name.lowercased() != normalizedTitle, !parts.contains(name) {
                parts.append(name)
            }
        }
        parts.append(PocketZapFormat.time(ms: transaction.createdAt))
        return parts.joined(separator: " · ")
    }

    private func transactionRow(_ transaction: TransactionDTO) -> some View {
        let type = transaction.txType ?? .expense
        let amounts = amountText(for: transaction, type: type)
        let rowTitle = title(for: transaction)
        return HStack(alignment: .center, spacing: PocketZapSpacing.md) {
            PocketZapIconChip(systemImage: type.systemImage, tint: tint(for: type), size: 38)
            VStack(alignment: .leading, spacing: 3) {
                Text(rowTitle)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(PocketZapColors.text)
                    .lineLimit(1)
                HStack(spacing: PocketZapSpacing.xs) {
                    PocketZapBadge(type.title, tint: tint(for: type))
                    Text(subtitle(for: transaction, title: rowTitle))
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(1)
                }
            }
            Spacer(minLength: PocketZapSpacing.xs)
            VStack(alignment: .trailing, spacing: 2) {
                Text(hideBalances ? "••••" : amounts.primary)
                    .font(.subheadline.monospacedDigit())
                    .foregroundStyle(tint(for: type))
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                if let secondary = amounts.secondary {
                    let isSatsSecondary = secondary.localizedCaseInsensitiveContains("sats")
                    Text(hideBalances ? "•••" : secondary)
                        .font(.system(size: 10, weight: isSatsSecondary ? .semibold : .medium).monospacedDigit())
                        .foregroundStyle(isSatsSecondary ? PocketZapColors.zap : PocketZapColors.muted)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
            }
            Menu {
                Button {
                    sheet = .edit(transaction)
                } label: {
                    Label("Edit", systemImage: "pencil")
                }
                Button {
                    sheet = .duplicate(transaction)
                } label: {
                    Label("Duplicate", systemImage: "doc.on.doc")
                }
                Button(role: .destructive) {
                    pendingDelete = transaction
                } label: {
                    Label("Delete", systemImage: "trash")
                }
            } label: {
                Image(systemName: "ellipsis")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
                    .frame(width: 28, height: 32)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        .padding(compact ? 10 : PocketZapSpacing.md)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(PocketZapTheme.cardGradient)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
    }

    private func title(for transaction: TransactionDTO) -> String {
        if let description = transaction.description, !description.isEmpty { return description }
        if let asset = assetName(transaction.assetId), !asset.isEmpty { return asset }
        return transaction.txType?.title ?? "Transaction"
    }

    private func accountName(_ id: String?) -> String? {
        guard let id else { return nil }
        return model.accounts.first(where: { $0.id == id })?.name
    }

    private func assetName(_ id: String?) -> String? {
        guard let id else { return nil }
        return model.assets.first(where: { $0.id == id })?.name
    }

    private func displayCategory(_ id: String) -> String {
        model.categories.first(where: { $0.id == id })?.name ?? id
    }

    private func tint(for type: TxType) -> Color {
        switch type {
        case .income, .investmentReturn: return PocketZapColors.income
        case .expense, .investment: return PocketZapColors.expense
        case .transfer, .adjustment: return PocketZapColors.text2
        }
    }

    private func signPrefix(_ type: TxType) -> String {
        switch type {
        case .income, .investmentReturn: return "+"
        case .expense, .investment: return "−"
        default: return ""
        }
    }

    private func decimals(for currency: String) -> Int {
        ["SATS", "LAK", "JPY", "VND", "KHR"].contains(currency.uppercased()) ? 0 : 2
    }
}

private struct QuickAddOption: Identifiable {
    let id = UUID()
    let type: TxType
    let title: String
    let subtitle: String
    let systemImage: String
    let tint: Color
}

private struct QuickAddView: View {
    let onSelect: (TxType) -> Void
    let onManageAccounts: () -> Void

    @Environment(\.dismiss) private var dismiss

    private let options: [QuickAddOption] = [
        QuickAddOption(type: .expense, title: "Expense", subtitle: "Money going out", systemImage: "arrow.up", tint: PocketZapColors.expense),
        QuickAddOption(type: .income, title: "Income", subtitle: "Money coming in", systemImage: "arrow.down", tint: PocketZapColors.income),
        QuickAddOption(type: .investment, title: "Investment", subtitle: "Buy or add to an asset", systemImage: "chart.line.uptrend.xyaxis", tint: PocketZapColors.zap),
        QuickAddOption(type: .transfer, title: "Transfer", subtitle: "Move money between accounts", systemImage: "arrow.left.arrow.right", tint: PocketZapColors.accent),
        QuickAddOption(type: .adjustment, title: "Adjustment", subtitle: "Correct an account balance", systemImage: "slider.horizontal.3", tint: PocketZapColors.text2),
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: PocketZapSpacing.sm) {
                    ForEach(options) { option in
                        Button {
                            onSelect(option.type)
                        } label: {
                            quickAddRow(
                                icon: option.systemImage,
                                tint: option.tint,
                                title: option.title,
                                subtitle: option.subtitle
                            )
                        }
                        .buttonStyle(.plain)
                    }

                    Divider().overlay(PocketZapColors.borderSoft)

                    Button {
                        onManageAccounts()
                    } label: {
                        quickAddRow(
                            icon: "creditcard",
                            tint: PocketZapColors.accent,
                            title: "Manage accounts & assets",
                            subtitle: "Edit cash accounts, currencies and holdings"
                        )
                    }
                    .buttonStyle(.plain)
                }
                .padding(PocketZapSpacing.lg)
            }
            .background(PocketZapColors.bg)
            .navigationTitle("Add to ledger")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") { dismiss() }
                }
            }
        }
        #if os(iOS)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        #endif
    }

    private func quickAddRow(
        icon: String,
        tint: Color,
        title: String,
        subtitle: String
    ) -> some View {
        HStack(spacing: PocketZapSpacing.md) {
            PocketZapIconChip(systemImage: icon, tint: tint, size: 38)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Text(subtitle)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            Image(systemName: "chevron.right")
                .font(.caption.weight(.semibold))
                .foregroundStyle(PocketZapColors.muted)
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(PocketZapTheme.cardGradient)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
        .contentShape(Rectangle())
    }
}

private struct TransactionDayGroup: Identifiable {
    let day: Date
    let items: [TransactionDTO]
    var id: Date { day }
}

private struct CategorySlice: Identifiable {
    let id: String
    let name: String
    let color: Color
    let amount: Double
}

private struct DonutSegment: Identifiable {
    let id: String
    let color: Color
    let start: CGFloat
    let end: CGFloat
}

private struct BudgetRow: Identifiable {
    let id: String
    let name: String
    let spent: Double
    let limit: Double
    let percentage: Double
    let tint: Color
}

private enum TxSheet: Identifiable {
    case quickAdd
    case create(type: TxType?)
    case edit(TransactionDTO)
    case duplicate(TransactionDTO)

    var id: String {
        switch self {
        case .quickAdd: return "quickAdd"
        case .create(let type): return "create-\(type?.title ?? "any")"
        case .edit(let transaction): return "edit-\(transaction.id)"
        case .duplicate(let transaction): return "duplicate-\(transaction.id)"
        }
    }
}

// MARK: - Transaction editor

struct TransactionEditorView: View {
    let model: AppModel
    let existing: TransactionDTO?

    @Environment(\.dismiss) private var dismiss

    @State private var type: TxType = .expense
    @State private var amountText = ""
    @State private var currency = "SATS"
    @State private var descriptionText = ""
    @State private var categoryId = ""
    @State private var accountId = ""
    @State private var fromAccountId = ""
    @State private var toAccountId = ""
    @State private var assetId = ""
    @State private var quantityText = ""
    @State private var direction: AdjustmentDirection = .in
    @State private var date = Date()
    @State private var isSaving = false
    @State private var sheet: EditorSheet?
    @State private var didEditUnit = false
    @AppStorage("pocketzap.priceCurrency") private var priceCurrency = "USD"
    @FocusState private var amountFocused: Bool

    init(
        model: AppModel,
        existing: TransactionDTO?,
        initialType: TxType? = nil,
        duplicateFrom: TransactionDTO? = nil
    ) {
        self.model = model
        self.existing = existing
        if let initialType, existing == nil, duplicateFrom == nil {
            _type = State(initialValue: initialType)
        }
        if let source = existing ?? duplicateFrom {
            _type = State(initialValue: source.txType ?? .expense)
            _amountText = State(initialValue: String(source.amount))
            _currency = State(initialValue: source.unit)
            _descriptionText = State(initialValue: source.description ?? "")
            _categoryId = State(initialValue: source.category ?? "")
            _accountId = State(initialValue: source.accountId ?? "")
            _fromAccountId = State(initialValue: source.fromAccountId ?? "")
            _toAccountId = State(initialValue: source.toAccountId ?? "")
            _assetId = State(initialValue: source.assetId ?? "")
            _quantityText = State(initialValue: source.assetQuantity.map { String($0) } ?? "")
            _direction = State(initialValue: AdjustmentDirection(rawValue: source.direction ?? "") ?? .in)
            if existing != nil {
                _date = State(initialValue: Date(timeIntervalSince1970: TimeInterval(source.createdAt) / 1000))
            } else {
                _date = State(initialValue: Date())
            }
        }
    }

    var body: some View {
        PocketZapEditorSheet(
            title: existing == nil ? "New Transaction" : "Edit Transaction",
            isSaveDisabled: !isValid || isSaving,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            Section("Transaction") {
                Picker("Type", selection: $type) {
                    ForEach(TxType.allCases) { option in
                        Text(option.title).tag(option)
                    }
                }
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: PocketZapSpacing.sm) {
                        #if os(iOS)
                        TextField("0", text: $amountText)
                            .font(.title2.weight(.bold).monospacedDigit())
                            .keyboardType(.decimalPad)
                            .focused($amountFocused)
                        #else
                        TextField("0", text: $amountText)
                            .font(.title2.weight(.bold).monospacedDigit())
                            .focused($amountFocused)
                        #endif
                        if canToggleEditorUnit {
                            editorUnitToggle
                        }
                    }
                    .onChange(of: amountText) { _, newValue in
                        let formatted = formatGroupedNumericInput(newValue)
                        if formatted != newValue {
                            amountText = formatted
                        }
                    }
                    if let preview = liveConversionPreview {
                        Text(preview.text)
                            .font(.caption.weight(.medium).monospaced())
                            .foregroundStyle(preview.hasValue ? PocketZapColors.zap : PocketZapColors.muted)
                            .frame(maxWidth: .infinity, alignment: .trailing)
                    }
                    quickAmountChipsBar
                }
                if !canToggleEditorUnit {
                    Picker("Currency", selection: $currency) {
                        ForEach(currencyOptions, id: \.self) { code in
                            Text(code).tag(code)
                        }
                    }
                }
                TextField("Description", text: $descriptionText)
                DatePicker("Date", selection: $date, displayedComponents: .date)
            }

            switch type {
            case .income, .expense:
                Section("Classification") {
                    Picker("Account", selection: $accountId) {
                        Text("Unassigned").tag("")
                        ForEach(accountOptions) { account in
                            Text("\(account.name) · \(account.currency)").tag(account.id)
                        }
                    }
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Category")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.muted)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                categoryChip(id: "", label: "None")
                                ForEach(categoryOptions) { category in
                                    let chipLabel = category.icon.isEmpty
                                        ? category.name
                                        : "\(category.icon) \(category.name)"
                                    categoryChip(id: category.id, label: chipLabel)
                                }
                            }
                            .padding(.vertical, 2)
                        }
                    }
                }
            case .transfer:
                Section("Transfer accounts") {
                    Picker("From", selection: $fromAccountId) {
                        Text("Select account").tag("")
                        ForEach(accountOptions) { account in
                            Text("\(account.name) · \(account.currency)").tag(account.id)
                        }
                    }
                    Picker("To", selection: $toAccountId) {
                        Text("Select account").tag("")
                        ForEach(transferTargets) { account in
                            Text("\(account.name) · \(account.currency)").tag(account.id)
                        }
                    }
                    if transferValidationMessage != nil {
                        Text(transferValidationMessage ?? "")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.expense)
                    }
                }
            case .investment, .investmentReturn:
                Section("Investment") {
                    Picker("Account", selection: $accountId) {
                        Text("Unassigned").tag("")
                        ForEach(accountOptions) { account in
                            Text("\(account.name) · \(account.currency)").tag(account.id)
                        }
                    }
                    Picker("Asset", selection: $assetId) {
                        Text("Select asset").tag("")
                        ForEach(model.assets) { asset in
                            Text(asset.symbol.isEmpty ? asset.name : "\(asset.name) · \(asset.symbol)").tag(asset.id)
                        }
                    }
                    TextField("Quantity", text: $quantityText)
                    Button {
                        sheet = .asset
                    } label: {
                        Label("Create asset", systemImage: "plus")
                    }
                }
            case .adjustment:
                Section("Adjustment") {
                    Picker("Direction", selection: $direction) {
                        ForEach(AdjustmentDirection.allCases) { option in
                            Text(option.title).tag(option)
                        }
                    }
                    Picker("Account", selection: $accountId) {
                        Text("Unassigned").tag("")
                        ForEach(accountOptions) { account in
                            Text("\(account.name) · \(account.currency)").tag(account.id)
                        }
                    }
                }
            }

            Section {
                Button {
                    sheet = .account
                } label: {
                    Label("Create account", systemImage: "creditcard")
                }
            }

            if let error = model.errorMessage {
                Section {
                    Text(error)
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.expense)
                }
            }
        }
        .sheet(item: $sheet) { destination in
            switch destination {
            case .account:
                AccountEditorView(model: model)
            case .asset:
                AssetEditorView(model: model)
            }
        }
        .onAppear(perform: applyDefaults)
        .task(id: editorFiatCode) {
            if editorQuote == nil {
                _ = await model.refreshRate(currency: editorFiatCode)
            }
        }
        #if os(iOS)
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        #endif
    }

    private var accountOptions: [LedgerAccountDTO] {
        model.accounts
    }

    private var currencyOptions: [String] {
        let base = ["SATS", "LAK", "THB", "USD", "BTC"]
        return Array(Set(base + model.accounts.map { $0.currency })).sorted()
    }

    private var editorFiatCode: String {
        let code = currency.trimmingCharacters(in: .whitespaces).uppercased()
        if code.isEmpty || code == "SATS" { return priceCurrency.uppercased() }
        return code
    }

    private var editorQuote: PriceQuoteDTO? {
        model.prices.first {
            $0.currency.caseInsensitiveCompare(editorFiatCode) == .orderedSame && $0.btcRate > 0
        }
    }

    private var canToggleEditorUnit: Bool {
        (type == .income || type == .expense) && editorQuote != nil
    }

    private var liveConversionPreview: (text: String, hasValue: Bool)? {
        guard canToggleEditorUnit, let quote = editorQuote else { return nil }
        guard let value = parsedAmount, value > 0 else {
            return ("Tap sats or \(quote.currency.uppercased()) to auto-convert", false)
        }
        let sats = currency.uppercased() == "SATS"
            ? value
            : (value / quote.btcRate) * 100_000_000
        let fiat = currency.uppercased() == "SATS"
            ? (value / 100_000_000) * quote.btcRate
            : value
        return (
            "\(PocketZapFormat.number(sats, decimals: 0)) sats ~ \(formatEditorAmount(fiat, code: quote.currency)) \(quote.currency.uppercased())",
            true
        )
    }

    private var editorUnitToggle: some View {
        HStack(spacing: 2) {
            editorUnitButton("sats", unit: "sats")
            if let quote = editorQuote {
                editorUnitButton(quote.currency.uppercased(), unit: "fiat")
            }
        }
        .padding(3)
        .background(PocketZapColors.surface2)
        .clipShape(Capsule())
        .overlay(Capsule().strokeBorder(PocketZapColors.borderSoft, lineWidth: 1))
    }

    private func editorUnitButton(_ label: String, unit: String) -> some View {
        let fiatCode = editorQuote?.currency.uppercased() ?? ""
        let active = unit == "sats"
            ? currency.uppercased() == "SATS"
            : currency.uppercased() == fiatCode
        let activeFill = PocketZapColors.zap
        return Button {
            setEditorUnit(unit)
        } label: {
            Text(label)
                .font(.system(size: 11, weight: .bold))
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .foregroundStyle(active ? Color.white : PocketZapColors.muted)
                .background(active ? activeFill : Color.clear)
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }

    private var storageUnit: String {
        if type == .income || type == .expense,
           let account = model.accounts.first(where: { $0.id == accountId }) {
            return account.currency
        }
        return currency
    }

    private var storageAmount: Double {
        let amount = parsedAmount ?? 0
        guard didEditUnit,
              currency.uppercased() != storageUnit.uppercased(),
              let quote = editorQuote else {
            return amount
        }
        if currency.uppercased() == "SATS",
           storageUnit.uppercased() == quote.currency.uppercased() {
            return (amount / 100_000_000) * quote.btcRate
        }
        if currency.uppercased() == quote.currency.uppercased(),
           storageUnit.uppercased() == "SATS" {
            return (amount / quote.btcRate) * 100_000_000
        }
        return amount
    }

    private func setEditorUnit(_ unit: String) {
        guard let quote = editorQuote else { return }
        didEditUnit = true
        let value = parsedAmount ?? 0
        if unit == "sats" {
            let sats = currency.uppercased() == quote.currency.uppercased() && value > 0
                ? (value / quote.btcRate) * 100_000_000
                : value
            amountText = value > 0 ? String(Int(sats.rounded())) : ""
            currency = "SATS"
        } else {
            let fiat = currency.uppercased() == "SATS" && value > 0
                ? (value / 100_000_000) * quote.btcRate
                : value
            amountText = value > 0 ? formatEditorAmount(fiat, code: quote.currency) : ""
            currency = quote.currency.uppercased()
        }
    }

    private func formatEditorAmount(_ value: Double, code: String) -> String {
        let decimals = ["LAK", "JPY", "VND", "KHR", "IDR"].contains(code.uppercased()) ? 0 : 2
        return String(format: "%.\(decimals)f", value)
    }

    private var categoryOptions: [CategoryDTO] {
        model.categories.filter { category in
            if category.type == CategoryType.both.rawValue { return true }
            if type == .income { return category.type == CategoryType.income.rawValue }
            return category.type == CategoryType.expense.rawValue
        }
    }

    private var transferTargets: [LedgerAccountDTO] {
        guard let from = model.accounts.first(where: { $0.id == fromAccountId }) else {
            return model.accounts
        }
        return model.accounts.filter { $0.currency == from.currency }
    }

    private var transferValidationMessage: String? {
        guard type == .transfer else { return nil }
        guard let from = model.accounts.first(where: { $0.id == fromAccountId }),
              let to = model.accounts.first(where: { $0.id == toAccountId }) else { return nil }
        if from.id == to.id { return "Source and destination must differ." }
        if from.currency != to.currency { return "Cross-currency transfers are not supported." }
        return nil
    }

    private func categoryChip(id: String, label: String) -> some View {
        let selected = categoryId == id
        return Button {
            categoryId = id
        } label: {
            Text(label)
                .font(.caption.weight(selected ? .semibold : .medium))
                .foregroundStyle(selected ? Color.white : PocketZapColors.text2)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(
                    selected ? PocketZapColors.accent : PocketZapColors.surface2,
                    in: Capsule()
                )
                .overlay(
                    Capsule().strokeBorder(
                        selected ? PocketZapColors.accent : PocketZapColors.borderSoft,
                        lineWidth: 1
                    )
                )
        }
        .buttonStyle(.plain)
    }

    private func formatGroupedNumericInput(_ raw: String) -> String {
        let stripped = raw.replacingOccurrences(of: ",", with: "")
        var cleaned = ""
        var seenDot = false
        for ch in stripped {
            if ch.isNumber {
                cleaned.append(ch)
            } else if ch == "." && !seenDot {
                seenDot = true
                cleaned.append(ch)
            }
        }
        guard !cleaned.isEmpty else { return "" }
        let parts = cleaned.split(separator: ".", maxSplits: 1, omittingEmptySubsequences: false)
        let intPart = String(parts[0])
        let fracPart = parts.count > 1 ? "." + String(parts[1]) : ""
        var grouped = ""
        for (idx, ch) in intPart.enumerated() {
            if idx > 0 && (intPart.count - idx) % 3 == 0 {
                grouped.append(",")
            }
            grouped.append(ch)
        }
        return grouped + fracPart
    }

    private var parsedAmount: Double? {
        Double(amountText.replacingOccurrences(of: ",", with: ""))
    }

    private var quickAmountChipsBar: some View {
        let activeUnit = currency.uppercased()
        let presets: [(label: String, value: Double)] = {
            switch activeUnit {
            case "SATS":
                return [("+1k", 1_000), ("+5k", 5_000), ("+21k", 21_000), ("+100k", 100_000)]
            case "LAK", "VND":
                return [("+10k", 10_000), ("+50k", 50_000), ("+100k", 100_000), ("+500k", 500_000)]
            case "THB", "JPY":
                return [("+50", 50), ("+100", 100), ("+500", 500), ("+1,000", 1_000)]
            case "BTC":
                return [("+0.001", 0.001), ("+0.01", 0.01), ("+0.05", 0.05)]
            default:
                return [("+5", 5), ("+10", 10), ("+25", 25), ("+100", 100)]
            }
        }()

        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(presets, id: \.label) { preset in
                    Button {
                        let current = parsedAmount ?? 0
                        let next = current + preset.value
                        if activeUnit == "BTC" {
                            amountText = String(format: "%.4f", next)
                        } else if next.truncatingRemainder(dividingBy: 1) == 0 {
                            amountText = formatGroupedNumericInput(String(Int(next.rounded())))
                        } else {
                            amountText = formatGroupedNumericInput(String(format: "%.2f", next))
                        }
                    } label: {
                        Text(preset.label)
                            .font(.caption2.weight(.semibold).monospacedDigit())
                            .foregroundStyle(PocketZapColors.accent)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(
                                PocketZapColors.accent.opacity(0.12),
                                in: Capsule(style: .continuous)
                            )
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.top, 2)
        }
    }

    private var parsedQuantity: Double? {
        Double(quantityText.replacingOccurrences(of: ",", with: "."))
    }

    private var isValid: Bool {
        guard let amount = parsedAmount, amount > 0 else { return false }
        switch type {
        case .transfer:
            return !fromAccountId.isEmpty && !toAccountId.isEmpty && transferValidationMessage == nil
        case .investment, .investmentReturn:
            return !assetId.isEmpty && (parsedQuantity ?? 0) > 0
        default:
            return true
        }
    }

    private func applyDefaults() {
        guard existing == nil else { return }
        if accountId.isEmpty, let first = model.accounts.first {
            accountId = first.id
            if !model.accounts.contains(where: { $0.currency == currency }) {
                currency = first.currency
            }
        }
        if fromAccountId.isEmpty, let first = model.accounts.first { fromAccountId = first.id }
        if toAccountId.isEmpty, let second = model.accounts.dropFirst().first { toAccountId = second.id }
        if categoryId.isEmpty, let first = categoryOptions.first { categoryId = first.id }
        date = Date()
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
            amountFocused = true
        }
    }

    private func save() {
        guard parsedAmount != nil else { return }
        let amount = didEditUnit ? storageAmount : (parsedAmount ?? 0)
        let unit = didEditUnit ? storageUnit : currency
        var transaction = existing ?? TransactionDTO(
            type: type.rawValue,
            amount: amount,
            unit: unit
        )
        transaction.type = type.rawValue
        transaction.amount = amount
        transaction.unit = unit
        if let rawValue = parsedAmount, rawValue > 0 {
            if currency.uppercased() == "SATS" {
                transaction.satsAmount = Int64(rawValue.rounded())
                if let quote = editorQuote, quote.btcRate > 0 {
                    transaction.fiatAmount = (rawValue / 100_000_000) * quote.btcRate
                    transaction.fiatCurrency = quote.currency.uppercased()
                }
            } else if let quote = editorQuote, quote.btcRate > 0 {
                transaction.fiatAmount = rawValue
                transaction.fiatCurrency = quote.currency.uppercased()
                transaction.satsAmount = Int64(((rawValue / quote.btcRate) * 100_000_000).rounded())
            }
        }
        transaction.description = descriptionText.isEmpty ? nil : descriptionText
        transaction.createdAt = Int64(date.timeIntervalSince1970 * 1000)
        transaction.updatedAt = zapNowMs()

        transaction.category = nil
        transaction.accountId = nil
        transaction.fromAccountId = nil
        transaction.toAccountId = nil
        transaction.assetId = nil
        transaction.assetQuantity = nil
        transaction.direction = nil

        switch type {
        case .income, .expense:
            transaction.accountId = accountId.isEmpty ? nil : accountId
            transaction.category = categoryId.isEmpty ? nil : categoryId
        case .transfer:
            transaction.fromAccountId = fromAccountId
            transaction.toAccountId = toAccountId
        case .investment, .investmentReturn:
            transaction.accountId = accountId.isEmpty ? nil : accountId
            transaction.assetId = assetId
            transaction.assetQuantity = parsedQuantity
        case .adjustment:
            transaction.accountId = accountId.isEmpty ? nil : accountId
            transaction.direction = direction.rawValue
        }

        isSaving = true
        Task {
            let saved = await model.saveTransaction(transaction)
            isSaving = false
            if saved {
                #if os(iOS)
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                #endif
                dismiss()
            }
        }
    }
}

// MARK: - Account editor

struct AccountEditorView: View {
    let model: AppModel
    @Environment(\.dismiss) private var dismiss

    @State private var name = ""
    @State private var currency = "SATS"
    @State private var openingBalanceText = ""
    @State private var isDefault = false
    @State private var isSaving = false

    var body: some View {
        PocketZapEditorSheet(
            title: "New Account",
            isSaveDisabled: name.trimmingCharacters(in: .whitespaces).isEmpty || isSaving,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            Section("Account") {
                TextField("Name", text: $name)
                Picker("Currency", selection: $currency) {
                    ForEach(["SATS", "LAK", "THB", "USD", "EUR", "JPY", "BTC"], id: \.self) { code in
                        Text(code).tag(code)
                    }
                }
                TextField("Opening balance", text: $openingBalanceText)
                Toggle("Make default account", isOn: $isDefault)
            }
        }
    }

    private func save() {
        let account = LedgerAccountDTO(
            name: name.trimmingCharacters(in: .whitespaces),
            currency: currency,
            openingBalance: Double(openingBalanceText) ?? 0,
            isDefault: isDefault
        )
        isSaving = true
        Task {
            let saved = await model.saveAccount(account)
            if saved && isDefault {
                _ = await model.setDefaultAccount(account)
            }
            isSaving = false
            if saved {
                #if os(iOS)
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                #endif
                dismiss()
            }
        }
    }
}

// MARK: - Asset editor

struct AssetEditorView: View {
    let model: AppModel
    @Environment(\.dismiss) private var dismiss

    @State private var name = ""
    @State private var subtype: AssetSubtype = .bitcoin
    @State private var symbol = ""
    @State private var isSaving = false

    var body: some View {
        PocketZapEditorSheet(
            title: "New Asset",
            isSaveDisabled: name.trimmingCharacters(in: .whitespaces).isEmpty || isSaving,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            Section("Asset") {
                TextField("Name", text: $name)
                Picker("Subtype", selection: $subtype) {
                    ForEach(AssetSubtype.allCases) { option in
                        Text(option.title).tag(option)
                    }
                }
                TextField("Symbol", text: $symbol)
            }
        }
    }

    private func save() {
        let asset = InvestmentAssetDTO(
            name: name.trimmingCharacters(in: .whitespaces),
            subtype: subtype.rawValue,
            symbol: symbol.trimmingCharacters(in: .whitespaces).uppercased()
        )
        isSaving = true
        Task {
            let saved = await model.saveAsset(asset)
            isSaving = false
            if saved {
                #if os(iOS)
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                #endif
                dismiss()
            }
        }
    }
}

private enum EditorSheet: Identifiable {
    case account
    case asset
    var id: String {
        switch self {
        case .account: return "account"
        case .asset: return "asset"
        }
    }
}
