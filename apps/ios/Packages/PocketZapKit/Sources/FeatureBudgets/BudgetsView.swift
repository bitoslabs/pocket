import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
#if os(iOS)
import UIKit
#endif

public struct BudgetsView: View {
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    @AppStorage("pocketzap.hideBalances") private var hideBalances = false
    private let model: AppModel
    private let intent: Binding<PocketZapIntent?>
    private let onOpenAssistant: () -> Void
    private let onOpenSettings: () -> Void

    @State private var tab: BudgetTab = .budgets
    @State private var sheet: BudgetSheet?
    @State private var isGenerating = false
    @State private var pendingBudgetDelete: BudgetDTO?
    @State private var pendingRecurringDelete: RecurringRuleDTO?

    public init(
        model: AppModel,
        intent: Binding<PocketZapIntent?> = .constant(nil),
        onOpenAssistant: @escaping () -> Void = {},
        onOpenSettings: @escaping () -> Void = {}
    ) {
        self.model = model
        self.intent = intent
        self.onOpenAssistant = onOpenAssistant
        self.onOpenSettings = onOpenSettings
    }

    public var body: some View {
        VStack(spacing: 0) {
            header
            Picker("View", selection: $tab) {
                Text("Budgets").tag(BudgetTab.budgets)
                Text("Savings").tag(BudgetTab.goals)
                Text("Recurring").tag(BudgetTab.recurring)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.bottom, PocketZapSpacing.sm)

            if !model.isAvailable {
                ScrollView {
                    VStack(spacing: PocketZapSpacing.lg) {
                        PocketZapUnavailableBanner()
                        PocketZapEmptyState(
                            title: "No budget data",
                            message: "Budgets and recurring rules are served by the shared Rust core.",
                            systemImage: "chart.pie"
                        )
                    }
                    .padding(PocketZapSpacing.lg)
                }
            } else {
                switch tab {
                case .budgets: budgetsContent
                case .goals:
                    SavingsGoalsContentView(
                        model: model,
                        hideBalances: hideBalances,
                        onAdd: { sheet = .goal(nil) },
                        onEdit: { sheet = .goal($0) },
                        onDelete: { goal in Task { await model.deleteGoal(goal) } }
                    )
                case .recurring: recurringContent
                }
            }
        }
        .background(PocketZapColors.bg)
        .task { await model.bootstrap() }
        .onAppear { consumeIntent() }
        .onChange(of: intent.wrappedValue) { _, _ in consumeIntent() }
        .confirmationDialog(
            "Delete budget?",
            isPresented: Binding(
                get: { pendingBudgetDelete != nil },
                set: { if !$0 { pendingBudgetDelete = nil } }
            ),
            titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) {
                if let budget = pendingBudgetDelete {
                    Task { await model.deleteBudget(budget) }
                }
                pendingBudgetDelete = nil
            }
            Button("Cancel", role: .cancel) { pendingBudgetDelete = nil }
        } message: {
            Text("Spending history stays in your ledger; the budget target is removed.")
        }
        .confirmationDialog(
            "Delete recurring rule?",
            isPresented: Binding(
                get: { pendingRecurringDelete != nil },
                set: { if !$0 { pendingRecurringDelete = nil } }
            ),
            titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) {
                if let rule = pendingRecurringDelete {
                    Task { await model.deleteRecurring(rule) }
                }
                pendingRecurringDelete = nil
            }
            Button("Cancel", role: .cancel) { pendingRecurringDelete = nil }
        } message: {
            Text("Future scheduled transactions will no longer be generated.")
        }
        .sheet(item: $sheet) { destination in
            switch destination {
            case .budget(let budget):
                BudgetEditorView(model: model, existing: budget)
            case .goal(let goal):
                SavingsGoalEditorView(model: model, existing: goal)
            case .recurring(let rule):
                RecurringEditorView(model: model, existing: rule)
            }
        }
    }

    private func consumeIntent() {
        guard intent.wrappedValue == .newBudget else { return }
        switch tab {
        case .budgets: sheet = .budget(nil)
        case .goals: sheet = .goal(nil)
        case .recurring: sheet = .recurring(nil)
        }
        intent.wrappedValue = nil
    }

    private var header: some View {
        PocketZapPageHeader(
            systemImage: "target",
            title: "Goals",
            subtitle: tab == .budgets ? "Category spending limits" : "Scheduled recurring rules"
        ) {
            if tab == .recurring {
                Button {
                    generateDue()
                } label: {
                    if isGenerating {
                        ProgressView().controlSize(.small)
                    } else {
                        Label("Due", systemImage: "bolt.fill")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.accent)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(PocketZapColors.accent.opacity(0.14), in: Capsule())
                    }
                }
                .buttonStyle(.plain)
                .disabled(isGenerating)
            }
            #if os(macOS)
            PocketZapHeaderIconButton(
                systemImage: "plus",
                label: tab == .budgets ? "Add budget" : "Add recurring rule",
                accentStyle: true
            ) {
                switch tab {
                case .budgets: sheet = .budget(nil)
                case .goals: sheet = .goal(nil)
                case .recurring: sheet = .recurring(nil)
                }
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

    @ViewBuilder
    private var budgetsContent: some View {
        ScrollView {
            LazyVStack(spacing: PocketZapSpacing.sm) {
                if let error = model.errorMessage {
                    PocketZapErrorBanner(message: error) { model.clearError() }
                }
                if model.budgets.isEmpty {
                    PocketZapEmptyState(
                        title: i18n.t("money.budgets"),
                        message: i18n.t("money.noBudgets"),
                        systemImage: "chart.pie"
                    )
                } else {
                    budgetsOverviewCard
                }
                ForEach(model.budgets) { budget in
                    budgetCard(budget)
                        .contextMenu {
                            Button {
                                sheet = .budget(budget)
                            } label: {
                                Label(i18n.t("common.edit"), systemImage: "pencil")
                            }
                            Button(role: .destructive) {
                                pendingBudgetDelete = budget
                            } label: {
                                Label(i18n.t("common.delete"), systemImage: "trash")
                            }
                        }
                        .onTapGesture { sheet = .budget(budget) }
                }
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.bottom, PocketZapSpacing.xl)
        }
        .refreshable { await model.refreshAll() }
    }

    @ViewBuilder
    private var budgetsOverviewCard: some View {
        let items = model.budgets.compactMap { model.progress(for: $0.id) }
        if !items.isEmpty {
            let budgeted = items.reduce(0.0) { $0 + $1.limit }
            let spent = items.reduce(0.0) { $0 + $1.spent }
            let remaining = max(0.0, budgeted - spent)
            let used = budgeted > 0 ? min(1.0, max(0.0, spent / budgeted)) : 0.0
            let tint: Color = used >= 1.0
                ? PocketZapColors.expense
                : (used >= 0.8 ? PocketZapColors.zap : PocketZapColors.income)

            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Overview")
                            .font(.headline.weight(.bold))
                            .foregroundStyle(PocketZapColors.text)
                        Text("Across \(items.count) \(items.count == 1 ? "budget" : "budgets")")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                    Spacer()
                    Text("\(Int((used * 100).rounded()))% used")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(tint)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(tint.opacity(0.14), in: Capsule())
                }

                HStack(spacing: PocketZapSpacing.sm) {
                    overviewMetric(title: "Budgeted", value: hideBalances ? "••••" : PocketZapFormat.amount(budgeted, currency: model.primaryCurrency), tint: PocketZapColors.accent)
                    overviewMetric(title: "Spent", value: hideBalances ? "••••" : PocketZapFormat.amount(spent, currency: model.primaryCurrency), tint: PocketZapColors.expense)
                    overviewMetric(title: "Left", value: hideBalances ? "••••" : PocketZapFormat.amount(remaining, currency: model.primaryCurrency), tint: tint)
                }

                GeometryReader { proxy in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(PocketZapColors.surface2)
                        Capsule()
                            .fill(tint)
                            .frame(width: proxy.size.width * used)
                    }
                }
                .frame(height: 8)

                let daysLeft = daysRemainingInCurrentMonth
                let dailySafe = remaining / Double(max(1, daysLeft))
                HStack(spacing: 6) {
                    Image(systemName: "calendar.badge.clock")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(tint)
                    Text(i18n.t("privacy.safeToSpend", ["amount": hideBalances ? "••••" : PocketZapFormat.amount(dailySafe, currency: model.primaryCurrency)]))
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Spacer()
                    Text(i18n.t("privacy.daysLeft", ["n": "\(daysLeft)"]))
                        .font(.caption2.weight(.medium))
                        .foregroundStyle(PocketZapColors.muted)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 7)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(PocketZapColors.surface2)
                )
            }
            .padding(PocketZapSpacing.md)
            .background(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .fill(PocketZapColors.surface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        }
    }

    private var daysRemainingInCurrentMonth: Int {
        let cal = Calendar.current
        let now = Date()
        let day = cal.component(.day, from: now)
        let totalDays = cal.range(of: .day, in: .month, for: now)?.count ?? 30
        return max(1, totalDays - day + 1)
    }

    private func overviewMetric(title: String, value: String, tint: Color) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
            Text(value)
                .font(.caption.weight(.bold))
                .foregroundStyle(tint)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(PocketZapColors.surface2.opacity(0.7), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private func budgetCard(_ budget: BudgetDTO) -> some View {
        let progress = model.progress(for: budget.id)
        let health = progress?.healthValue
        let tint = healthColor(health)
        return VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(budget.name)
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    Text(categoryName(budget.categoryId))
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                PocketZapBadge(health?.title ?? "No spend", tint: tint)
                if !budget.isActive {
                    PocketZapBadge("Inactive", tint: PocketZapColors.muted)
                }
            }

            PocketZapProgressBar(value: max(0, min(1, (progress?.percentage ?? 0) / 100)), tint: tint)

            HStack(alignment: .firstTextBaseline) {
                Text((progress?.spent ?? 0).formattedAmount(currency: model.primaryCurrency))
                    .font(.subheadline.monospacedDigit())
                    .foregroundStyle(PocketZapColors.text)
                Text("of \(PocketZapFormat.amount(budget.amount, currency: model.primaryCurrency))")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                Spacer()
                Text(PocketZapFormat.percent(progress?.percentage ?? 0))
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(tint)
            }

            HStack(spacing: PocketZapSpacing.md) {
                Label(budget.period.capitalized, systemImage: "calendar")
                Label("Alert at \(PocketZapFormat.percent((budget.alertThreshold * 100)))", systemImage: "bell")
                if budget.rollover { Label("Rollover", systemImage: "arrow.triangle.2.circlepath") }
            }
            .font(.caption2)
            .foregroundStyle(PocketZapColors.muted)
        }
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous))
    }

    @ViewBuilder
    private var recurringContent: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                if let error = model.errorMessage {
                    PocketZapErrorBanner(message: error) { model.clearError() }
                }
                if let stats = model.recurringStats {
                    HStack(spacing: PocketZapSpacing.lg) {
                        PocketZapStatTile(title: "Active", value: "\(stats.active)")
                        PocketZapStatTile(title: "Monthly", value: PocketZapFormat.amount(stats.monthlyTotal, currency: model.primaryCurrency))
                        PocketZapStatTile(title: "Generated", value: "\(stats.totalGenerated)")
                    }
                    .padding(PocketZapSpacing.md)
                    .background(PocketZapColors.surface)
                    .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous))
                }

                if !model.upcomingRecurring.isEmpty {
                    PocketZapSectionHeader("Upcoming (30 days)")
                        .padding(.top, PocketZapSpacing.sm)
                    ForEach(model.upcomingRecurring) { rule in
                        upcomingRow(rule)
                    }
                }

                PocketZapSectionHeader("All rules")
                    .padding(.top, PocketZapSpacing.sm)

                if model.recurring.isEmpty {
                    PocketZapEmptyState(
                        title: "No recurring rules",
                        message: "Create a rule to automate scheduled transactions.",
                        systemImage: "arrow.clockwise"
                    )
                }
                ForEach(model.recurring) { rule in
                    recurringCard(rule)
                        .contextMenu {
                            Button {
                                sheet = .recurring(rule)
                            } label: {
                                Label("Edit", systemImage: "pencil")
                            }
                            Button(role: .destructive) {
                                pendingRecurringDelete = rule
                            } label: {
                                Label("Delete", systemImage: "trash")
                            }
                        }
                        .onTapGesture { sheet = .recurring(rule) }
                }
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.bottom, PocketZapSpacing.xl)
        }
        .refreshable { await model.refreshAll() }
    }

    private func upcomingRow(_ rule: RecurringRuleDTO) -> some View {
        HStack {
            Image(systemName: "clock.arrow.circlepath")
                .foregroundStyle(PocketZapColors.zap)
            VStack(alignment: .leading, spacing: 2) {
                Text(rule.name)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(PocketZapColors.text)
                Text(PocketZapFormat.dateOnly(ms: rule.nextDue))
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            Text(PocketZapFormat.amount(rule.amount, currency: model.primaryCurrency))
                .font(.subheadline.monospacedDigit())
                .foregroundStyle(PocketZapColors.text2)
        }
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.surface2)
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.md, style: .continuous))
    }

    private func recurringCard(_ rule: RecurringRuleDTO) -> some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(rule.name)
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    Text(rule.description.isEmpty ? "\(rule.frequency.capitalized) every \(rule.interval)" : rule.description)
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                PocketZapBadge(rule.isActive ? "Active" : "Paused", tint: rule.isActive ? PocketZapColors.income : PocketZapColors.muted)
            }
            HStack {
                Label(PocketZapFormat.amount(rule.amount, currency: model.primaryCurrency), systemImage: "creditcard")
                Spacer()
                Label("Next \(PocketZapFormat.dateOnly(ms: rule.nextDue))", systemImage: "calendar")
            }
            .font(.caption2)
            .foregroundStyle(PocketZapColors.text2)
        }
        .padding(PocketZapSpacing.md)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous))
    }

    private func generateDue() {
        isGenerating = true
        Task {
            _ = await model.generateDueRecurring()
            isGenerating = false
        }
    }

    private func categoryName(_ id: String) -> String {
        model.categories.first(where: { $0.id == id })?.name ?? (id.isEmpty ? "All categories" : id)
    }

    private func healthColor(_ health: BudgetHealth?) -> Color {
        switch health {
        case .onTrack: return PocketZapColors.income
        case .warning: return PocketZapColors.zap
        case .danger, .overBudget: return PocketZapColors.expense
        case nil: return PocketZapColors.accent
        }
    }
}

private enum BudgetTab: Hashable {
    case budgets
    case goals
    case recurring
}

private enum BudgetSheet: Identifiable {
    case budget(BudgetDTO?)
    case goal(SavingsGoalDTO?)
    case recurring(RecurringRuleDTO?)

    var id: String {
        switch self {
        case .budget(let budget): return "budget-\(budget?.id ?? "new")"
        case .goal(let goal): return "goal-\(goal?.id ?? "new")"
        case .recurring(let rule): return "recurring-\(rule?.id ?? "new")"
        }
    }
}

// MARK: - Budget editor

struct BudgetEditorView: View {
    let model: AppModel
    let existing: BudgetDTO?

    @Environment(\.dismiss) private var dismiss

    @State private var name = ""
    @State private var categoryId = ""
    @State private var amountText = ""
    @State private var currency = ""
    @State private var period: BudgetPeriod = .monthly
    @State private var threshold: Double = 0.7
    @State private var rollover = false
    @State private var isActive = true
    @State private var isSaving = false

    init(model: AppModel, existing: BudgetDTO?) {
        self.model = model
        self.existing = existing
        if let existing {
            _name = State(initialValue: existing.name)
            _categoryId = State(initialValue: existing.categoryId)
            _amountText = State(initialValue: String(existing.amount))
            _currency = State(initialValue: existing.currency ?? "")
            _period = State(initialValue: BudgetPeriod(rawValue: existing.period) ?? .monthly)
            _threshold = State(initialValue: existing.alertThreshold)
            _rollover = State(initialValue: existing.rollover)
            _isActive = State(initialValue: existing.isActive)
        }
    }

    var body: some View {
        PocketZapEditorSheet(
            title: existing == nil ? "New Budget" : "Edit Budget",
            isSaveDisabled: !isValid || isSaving,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            Section("Budget") {
                TextField("Name", text: $name)
                Picker("Category", selection: $categoryId) {
                    Text("All categories").tag("")
                    ForEach(model.categories) { category in
                        Text("\(category.icon) \(category.name)").tag(category.id)
                    }
                }
                TextField("Amount", text: $amountText)
                Picker("Currency", selection: $currency) {
                    Text("Any currency").tag("")
                    ForEach(["SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY"], id: \.self) { code in
                        Text(code).tag(code)
                    }
                }
                Picker("Period", selection: $period) {
                    ForEach(BudgetPeriod.allCases) { option in
                        Text(option.title).tag(option)
                    }
                }
            }
            Section("Behavior") {
                VStack(alignment: .leading, spacing: PocketZapSpacing.xs) {
                    HStack {
                        Text("Alert threshold")
                        Spacer()
                        Text(PocketZapFormat.percent(threshold * 100))
                            .foregroundStyle(PocketZapColors.text2)
                    }
                    thresholdSlider
                }
                Toggle("Roll over unused amount", isOn: $rollover)
                Toggle("Active", isOn: $isActive)
            }
            if let error = model.errorMessage {
                Section {
                    Text(error)
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.expense)
                }
            }
        }
    }

    @ViewBuilder
    private var thresholdSlider: some View {
        #if os(macOS)
        Slider(value: $threshold, in: 0.1...1.0)
            .onChange(of: threshold) { _, newValue in
                let snapped = (newValue * 20).rounded() / 20
                if snapped != newValue {
                    threshold = snapped
                }
            }
        #else
        Slider(value: $threshold, in: 0.1...1.0, step: 0.05)
        #endif
    }

    private var isValid: Bool {
        !name.trimmingCharacters(in: .whitespaces).isEmpty && (Double(amountText) ?? 0) > 0
    }

    private func save() {
        var budget = existing ?? BudgetDTO(name: name, categoryId: categoryId, amount: 0)
        budget.name = name.trimmingCharacters(in: .whitespaces)
        budget.categoryId = categoryId
        budget.amount = Double(amountText) ?? budget.amount
        budget.currency = currency.isEmpty ? nil : currency
        budget.period = period.rawValue
        budget.alertThreshold = threshold
        budget.rollover = rollover
        budget.isActive = isActive
        budget.updatedAt = zapNowMs()
        isSaving = true
        Task {
            let saved = await model.saveBudget(budget)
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

// MARK: - Recurring editor

struct RecurringEditorView: View {
    let model: AppModel
    let existing: RecurringRuleDTO?

    @Environment(\.dismiss) private var dismiss

    @State private var name = ""
    @State private var descriptionText = ""
    @State private var amountText = ""
    @State private var unit = "SATS"
    @State private var accountId = ""
    @State private var type: TxType = .expense
    @State private var categoryId = ""
    @State private var frequency: RecurringFrequency = .monthly
    @State private var interval = 1
    @State private var startDate = Date()
    @State private var isActive = true
    @State private var isSaving = false

    init(model: AppModel, existing: RecurringRuleDTO?) {
        self.model = model
        self.existing = existing
        if let existing {
            _name = State(initialValue: existing.name)
            _descriptionText = State(initialValue: existing.description)
            _amountText = State(initialValue: String(existing.amount))
            _unit = State(initialValue: existing.unit)
            _accountId = State(initialValue: existing.accountId ?? "")
            _type = State(initialValue: TxType(rawValue: existing.type) ?? .expense)
            _categoryId = State(initialValue: existing.categoryId ?? "")
            _frequency = State(initialValue: RecurringFrequency(rawValue: existing.frequency) ?? .monthly)
            _interval = State(initialValue: existing.interval)
            _startDate = State(initialValue: Date(timeIntervalSince1970: TimeInterval(existing.startDate) / 1000))
            _isActive = State(initialValue: existing.isActive)
        }
    }

    var body: some View {
        PocketZapEditorSheet(
            title: existing == nil ? "New Recurring Rule" : "Edit Recurring Rule",
            isSaveDisabled: !isValid || isSaving,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            Section("Rule") {
                TextField("Name", text: $name)
                TextField("Description", text: $descriptionText)
                TextField("Amount", text: $amountText)
                Picker("Currency", selection: $unit) {
                    ForEach(["SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY"], id: \.self) { code in
                        Text(code).tag(code)
                    }
                }
                if !model.accounts.isEmpty {
                    Picker("Account", selection: $accountId) {
                        Text("Default account").tag("")
                        ForEach(model.accounts) { account in
                            Text("\(account.name) · \(account.currency)").tag(account.id)
                        }
                    }
                }
                Picker("Type", selection: $type) {
                    Text(TxType.income.title).tag(TxType.income)
                    Text(TxType.expense.title).tag(TxType.expense)
                }
                Picker("Category", selection: $categoryId) {
                    Text("Uncategorized").tag("")
                    ForEach(model.categories) { category in
                        Text("\(category.icon) \(category.name)").tag(category.id)
                    }
                }
            }
            Section("Schedule") {
                Picker("Frequency", selection: $frequency) {
                    ForEach(RecurringFrequency.allCases) { option in
                        Text(option.title).tag(option)
                    }
                }
                Stepper("Every \(interval) \(frequency.rawValue)\(interval == 1 ? "" : "s")", value: $interval, in: 1...12)
                DatePicker("Start date", selection: $startDate, displayedComponents: .date)
                Toggle("Active", isOn: $isActive)
            }
            if let error = model.errorMessage {
                Section {
                    Text(error)
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.expense)
                }
            }
        }
    }

    private var isValid: Bool {
        !name.trimmingCharacters(in: .whitespaces).isEmpty && (Double(amountText) ?? 0) > 0
    }

    private func save() {
        var rule = existing ?? RecurringRuleDTO(name: name, amount: 0)
        rule.name = name.trimmingCharacters(in: .whitespaces)
        rule.description = descriptionText
        rule.amount = Double(amountText) ?? rule.amount
        rule.unit = unit
        rule.accountId = accountId.isEmpty ? nil : accountId
        rule.type = type.rawValue
        rule.categoryId = categoryId.isEmpty ? nil : categoryId
        rule.frequency = frequency.rawValue
        rule.interval = interval
        rule.startDate = Int64(startDate.timeIntervalSince1970 * 1000)
        rule.isActive = isActive
        rule.updatedAt = zapNowMs()
        if existing == nil {
            rule.nextDue = rule.startDate
        }
        isSaving = true
        Task {
            let saved = await model.saveRecurring(rule)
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

private extension Double {
    func formattedAmount(currency: String) -> String {
        PocketZapFormat.amount(self, currency: currency)
    }
}
