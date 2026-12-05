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
    @Environment(\.pocketZapLayoutMode) private var layoutMode
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    private let model: AppModel
    private let intent: Binding<PocketZapIntent?>
    private let onNewJournal: () -> Void
    private let onManageAccounts: () -> Void
    private let onOpenAssistant: () -> Void
    private let onOpenSettings: () -> Void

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
        onNewJournal: @escaping () -> Void = {},
        onManageAccounts: @escaping () -> Void = {},
        onOpenAssistant: @escaping () -> Void = {},
        onOpenSettings: @escaping () -> Void = {}
    ) {
        self.model = model
        self.intent = intent
        self.onNewJournal = onNewJournal
        self.onManageAccounts = onManageAccounts
        self.onOpenAssistant = onOpenAssistant
        self.onOpenSettings = onOpenSettings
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
                    onNewJournal: {
                        sheet = nil
                        onNewJournal()
                    },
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
            title: i18n.t("nav.ledger"),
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
            #if os(macOS)
            PocketZapHeaderIconButton(
                systemImage: "plus",
                label: "Add transaction",
                accentStyle: true
            ) {
                sheet = .quickAdd
            }
            #endif
            PocketZapHeaderTrailingActions(
                authenticated: model.authenticated,
                owner: model.owner,
                onOpenAssistant: onOpenAssistant,
                onOpenSettings: onOpenSettings
            )
        }
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.top, PocketZapSpacing.sm)
        .padding(.bottom, PocketZapSpacing.sm)
    }

    private var filterBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: PocketZapSpacing.sm) {
                filterChip(title: i18n.t("money.filterAll"), active: filter == nil) { filter = nil }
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
        } else if layoutMode == .twoPane {
            PocketZapTwoPane(spacing: PocketZapSpacing.md) {
                ScrollView {
                    overviewColumn
                        .padding(.bottom, PocketZapSpacing.xl)
                }
                .refreshable { await model.refreshAll() }
            } secondary: {
                ScrollView {
                    listColumn
                        .padding(.bottom, PocketZapSpacing.xl)
                }
                .refreshable { await model.refreshAll() }
            }
        } else {
            ScrollView {
                VStack(spacing: PocketZapSpacing.sm) {
                    overviewColumn
                    listColumn
                }
                .padding(.bottom, PocketZapSpacing.xl)
            }
            .refreshable { await model.refreshAll() }
        }
    }

    @ViewBuilder
    private var overviewColumn: some View {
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
        }
    }

    @ViewBuilder
    private var listColumn: some View {
        VStack(spacing: PocketZapSpacing.sm) {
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
        case .newJournal, .newJournalWithMood, .newBudget:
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
    let onNewJournal: () -> Void
    let onManageAccounts: () -> Void

    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var i18n: PocketZapLocalizationStore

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
                        onNewJournal()
                    } label: {
                        quickAddRow(
                            icon: "book.fill",
                            tint: PocketZapColors.accent,
                            title: i18n.t("quickAdd.journalTitle"),
                            subtitle: i18n.t("quickAdd.journalSub")
                        )
                    }
                    .buttonStyle(.plain)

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
