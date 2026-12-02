import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

public struct TransactionsView: View {
    @Environment(\.pocketZapCompact) private var compact
    private let model: AppModel
    private let intent: Binding<PocketZapIntent?>
    private let onManageAccounts: () -> Void

    @State private var filter: TxType? = nil
    @State private var searchText = ""
    @State private var sheet: TxSheet?
    @State private var pendingDelete: TransactionDTO?
    @AppStorage("pocketzap.ledgerUnit") private var ledgerUnit = "sats"
    @AppStorage("pocketzap.priceCurrency") private var priceCurrency = "USD"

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
            filterBar
            searchField
            content
        }
        .background(PocketZapColors.bg)
        .task {
            await model.bootstrap()
            if fiatQuote == nil {
                _ = await model.refreshRate(currency: priceCurrency)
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
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Ledger")
                    .font(.largeTitle.bold())
                    .foregroundStyle(PocketZapColors.text)
                if let stats = model.stats {
                    Text("\(stats.transactionCount) transactions · balance \(PocketZapFormat.amount(stats.balance, currency: model.primaryCurrency))")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
            }
            Spacer()
            HStack(spacing: PocketZapSpacing.xs) {
                Menu {
                    Button {
                        onManageAccounts()
                    } label: {
                        Label("Manage accounts & assets", systemImage: "creditcard")
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(PocketZapColors.text2)
                        .frame(width: 38, height: 38)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()

                Button {
                    sheet = .quickAdd
                } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 38, height: 38)
                        .background(PocketZapTheme.accentGradient)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Quick add")
            }
        }
        .padding(PocketZapSpacing.base)
    }

    private var filterBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: PocketZapSpacing.sm) {
                filterChip(title: "All", active: filter == nil) { filter = nil }
                ForEach(TxType.allCases) { type in
                    filterChip(title: type.title, active: filter == type) { filter = type }
                }
            }
            .padding(.horizontal, PocketZapSpacing.base)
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
        .padding(.horizontal, PocketZapSpacing.base)
        .padding(.bottom, PocketZapSpacing.sm)
    }

    @ViewBuilder
    private var content: some View {
        if !model.isAvailable {
            ScrollView {
                VStack(spacing: PocketZapSpacing.base) {
                    PocketZapUnavailableBanner()
                    PocketZapEmptyState(
                        title: "No ledger data",
                        message: "Ledger entries are served by the shared Rust core.",
                        systemImage: "list.bullet.rectangle"
                    )
                }
                .padding(PocketZapSpacing.base)
            }
        } else {
            ScrollView {
                LazyVStack(spacing: PocketZapSpacing.sm) {
                    if !model.transactions.isEmpty {
                        monthSummaryCard
                    }
                    if let error = model.errorMessage {
                        PocketZapErrorBanner(message: error) { model.clearError() }
                    }
                    if filteredTransactions.isEmpty {
                        PocketZapEmptyState(
                            title: model.transactions.isEmpty
                                ? "No transactions yet"
                                : "No matching transactions",
                            message: model.transactions.isEmpty
                                ? "Record income, spending, transfers or investments to start your ledger."
                                : "Try a different search or filter, or add a new entry.",
                            systemImage: "list.bullet.rectangle",
                            actionTitle: model.transactions.isEmpty ? "Add transaction" : "Clear filters",
                            action: {
                                if model.transactions.isEmpty {
                                    sheet = .create(type: nil)
                                } else {
                                    clearFilters()
                                }
                            }
                        )
                    }
                    if !groupedTransactions.isEmpty {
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
                    }
                    ForEach(groupedTransactions) { group in
                        HStack {
                            Text(dayLabel(group.day))
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(PocketZapColors.text2)
                            Spacer()
                            Text("\(group.items.count) \(group.items.count == 1 ? "entry" : "entries")")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                        }
                        .padding(.top, PocketZapSpacing.xs)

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
                                    Button(role: .destructive) {
                                        pendingDelete = transaction
                                    } label: {
                                        Label("Delete", systemImage: "trash")
                                    }
                                }
                        }
                    }
                }
                .padding(.horizontal, PocketZapSpacing.base)
                .padding(.bottom, PocketZapSpacing.xl)
            }
            .refreshable { await model.refreshAll() }
        }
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
        case .newJournal:
            break
        }
        intent.wrappedValue = nil
    }

    private var monthSummaryCard: some View {
        let calendar = Calendar.current
        let now = Date()
        let monthTransactions = model.transactions.filter { transaction in
            transaction.unit == model.primaryCurrency &&
                calendar.isDate(
                    Date(timeIntervalSince1970: TimeInterval(transaction.createdAt) / 1000),
                    equalTo: now,
                    toGranularity: .month
                )
        }
        let income = monthTransactions
            .filter { $0.txType == .income }
            .reduce(0) { $0 + $1.amount }
        let spending = monthTransactions
            .filter { $0.txType == .expense }
            .reduce(0) { $0 + $1.amount }
        let net = income - spending
        let isSatsLedger = model.primaryCurrency.uppercased() == "SATS"

        return PocketZapCard {
            HStack {
                Text("This month")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Spacer()
                Text("\(model.primaryCurrency) · \(monthTransactions.count) entries")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            HStack(spacing: PocketZapSpacing.sm) {
                summaryMetric(
                    "Income",
                    value: "+\(PocketZapFormat.amount(income, currency: model.primaryCurrency))",
                    secondary: isSatsLedger ? fiatText(sats: income) : nil,
                    tint: PocketZapColors.income
                )
                summaryMetric(
                    "Spending",
                    value: "−\(PocketZapFormat.amount(spending, currency: model.primaryCurrency))",
                    secondary: isSatsLedger ? fiatText(sats: spending) : nil,
                    tint: PocketZapColors.expense
                )
                summaryMetric(
                    "Net",
                    value: "\(net >= 0 ? "+" : "−")\(PocketZapFormat.amount(abs(net), currency: model.primaryCurrency))",
                    secondary: isSatsLedger ? fiatText(sats: abs(net)) : nil,
                    tint: net >= 0 ? PocketZapColors.income : PocketZapColors.expense
                )
            }
        }
    }

    private func summaryMetric(_ label: String, value: String, secondary: String?, tint: Color) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
            Text(value)
                .font(.caption.weight(.bold).monospacedDigit())
                .foregroundStyle(tint)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            if let secondary {
                Text(secondary)
                    .font(.system(size: 10, weight: .medium).monospacedDigit())
                    .foregroundStyle(PocketZapColors.muted)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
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
        model.transactions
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

    private func amountText(
        for transaction: TransactionDTO,
        type: TxType
    ) -> (primary: String, secondary: String?) {
        let sign = signPrefix(type)
        let unit = transaction.unit.uppercased()
        let amount = abs(transaction.amount)

        if unit.isEmpty || unit == "SATS" {
            let satsText = "\(PocketZapFormat.number(amount, decimals: 0)) SATS"
            let fiat = fiatText(sats: amount)
            if showsFiatPrimary, let fiat {
                return ("\(sign)\(fiat)", satsText)
            }
            return ("\(sign)\(satsText)", fiat)
        }

        let own = "\(PocketZapFormat.number(amount, decimals: decimals(for: unit))) \(unit)"
        var secondary: String?
        if let sats = transaction.satsAmount, sats > 0 {
            secondary = PocketZapFormat.sats(Double(sats))
        }
        return ("\(sign)\(own)", secondary)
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
                Text(amounts.primary)
                    .font(.subheadline.monospacedDigit())
                    .foregroundStyle(tint(for: type))
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                if let secondary = amounts.secondary {
                    Text(secondary)
                        .font(.system(size: 10, weight: .medium).monospacedDigit())
                        .foregroundStyle(PocketZapColors.muted)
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
                .padding(PocketZapSpacing.base)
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

private enum TxSheet: Identifiable {
    case quickAdd
    case create(type: TxType?)
    case edit(TransactionDTO)

    var id: String {
        switch self {
        case .quickAdd: return "quickAdd"
        case .create(let type): return "create-\(type?.title ?? "any")"
        case .edit(let transaction): return "edit-\(transaction.id)"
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

    init(model: AppModel, existing: TransactionDTO?, initialType: TxType? = nil) {
        self.model = model
        self.existing = existing
        if let initialType, existing == nil {
            _type = State(initialValue: initialType)
        }
        if let existing {
            _type = State(initialValue: existing.txType ?? .expense)
            _amountText = State(initialValue: String(existing.amount))
            _currency = State(initialValue: existing.unit)
            _descriptionText = State(initialValue: existing.description ?? "")
            _categoryId = State(initialValue: existing.category ?? "")
            _accountId = State(initialValue: existing.accountId ?? "")
            _fromAccountId = State(initialValue: existing.fromAccountId ?? "")
            _toAccountId = State(initialValue: existing.toAccountId ?? "")
            _assetId = State(initialValue: existing.assetId ?? "")
            _quantityText = State(initialValue: existing.assetQuantity.map { String($0) } ?? "")
            _direction = State(initialValue: AdjustmentDirection(rawValue: existing.direction ?? "") ?? .in)
            _date = State(initialValue: Date(timeIntervalSince1970: TimeInterval(existing.createdAt) / 1000))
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
                #if os(iOS)
                TextField("Amount", text: $amountText)
                    .keyboardType(.decimalPad)
                #else
                TextField("Amount", text: $amountText)
                #endif
                Picker("Currency", selection: $currency) {
                    ForEach(currencyOptions, id: \.self) { code in
                        Text(code).tag(code)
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
                    Picker("Category", selection: $categoryId) {
                        Text("Uncategorized").tag("")
                        ForEach(categoryOptions) { category in
                            Text("\(category.icon) \(category.name)").tag(category.id)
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

    private var parsedAmount: Double? {
        Double(amountText.replacingOccurrences(of: ",", with: "."))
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
    }

    private func save() {
        guard let amount = parsedAmount else { return }
        var transaction = existing ?? TransactionDTO(
            type: type.rawValue,
            amount: amount,
            unit: currency
        )
        transaction.type = type.rawValue
        transaction.amount = amount
        transaction.unit = currency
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
            if saved { dismiss() }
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
            if saved { dismiss() }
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
            if saved { dismiss() }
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
