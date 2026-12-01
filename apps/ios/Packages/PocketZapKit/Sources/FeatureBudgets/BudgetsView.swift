import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

public struct BudgetsView: View {
    private let model: AppModel

    @State private var tab: BudgetTab = .budgets
    @State private var sheet: BudgetSheet?
    @State private var isGenerating = false
    @State private var pendingBudgetDelete: BudgetDTO?
    @State private var pendingRecurringDelete: RecurringRuleDTO?

    public init(model: AppModel) {
        self.model = model
    }

    public var body: some View {
        VStack(spacing: 0) {
            header
            Picker("View", selection: $tab) {
                Text("Budgets").tag(BudgetTab.budgets)
                Text("Recurring").tag(BudgetTab.recurring)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, PocketZapSpacing.base)
            .padding(.bottom, PocketZapSpacing.sm)

            if !model.isAvailable {
                ScrollView {
                    VStack(spacing: PocketZapSpacing.base) {
                        PocketZapUnavailableBanner()
                        PocketZapEmptyState(
                            title: "No budget data",
                            message: "Budgets and recurring rules are served by the shared Rust core.",
                            systemImage: "chart.pie"
                        )
                    }
                    .padding(PocketZapSpacing.base)
                }
            } else {
                switch tab {
                case .budgets: budgetsContent
                case .recurring: recurringContent
                }
            }
        }
        .background(PocketZapColors.bg)
        .task { await model.bootstrap() }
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
            case .recurring(let rule):
                RecurringEditorView(model: model, existing: rule)
            }
        }
    }

    private var header: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(tab == .budgets ? "Budgets" : "Recurring")
                    .font(.largeTitle.bold())
                    .foregroundStyle(PocketZapColors.text)
                Text(tab == .budgets ? "Category spending limits and health" : "Scheduled transactions and upcoming dues")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            if tab == .recurring {
                Button {
                    generateDue()
                } label: {
                    if isGenerating {
                        ProgressView().controlSize(.small)
                    } else {
                        Label("Generate due", systemImage: "bolt.fill")
                            .font(.caption.weight(.semibold))
                    }
                }
                .buttonStyle(.bordered)
                .disabled(isGenerating)
            }
            Button {
                switch tab {
                case .budgets: sheet = .budget(nil)
                case .recurring: sheet = .recurring(nil)
                }
            } label: {
                Image(systemName: "plus.circle.fill")
                    .font(.title2)
                    .foregroundStyle(PocketZapColors.accent)
            }
            .buttonStyle(.plain)
        }
        .padding(PocketZapSpacing.base)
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
                        title: "No budgets",
                        message: "Create a budget to track category spending.",
                        systemImage: "chart.pie"
                    )
                }
                ForEach(model.budgets) { budget in
                    budgetCard(budget)
                        .contextMenu {
                            Button {
                                sheet = .budget(budget)
                            } label: {
                                Label("Edit", systemImage: "pencil")
                            }
                            Button(role: .destructive) {
                                pendingBudgetDelete = budget
                            } label: {
                                Label("Delete", systemImage: "trash")
                            }
                        }
                        .onTapGesture { sheet = .budget(budget) }
                }
            }
            .padding(.horizontal, PocketZapSpacing.base)
            .padding(.bottom, PocketZapSpacing.xl)
        }
        .refreshable { await model.refreshAll() }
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
                    HStack(spacing: PocketZapSpacing.base) {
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
            .padding(.horizontal, PocketZapSpacing.base)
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
    case recurring
}

private enum BudgetSheet: Identifiable {
    case budget(BudgetDTO?)
    case recurring(RecurringRuleDTO?)

    var id: String {
        switch self {
        case .budget(let budget): return "budget-\(budget?.id ?? "new")"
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
            _period = State(initialValue: BudgetPeriod(rawValue: existing.period) ?? .monthly)
            _threshold = State(initialValue: existing.alertThreshold)
            _rollover = State(initialValue: existing.rollover)
            _isActive = State(initialValue: existing.isActive)
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Budget") {
                    TextField("Name", text: $name)
                    Picker("Category", selection: $categoryId) {
                        Text("All categories").tag("")
                        ForEach(model.categories) { category in
                            Text("\(category.icon) \(category.name)").tag(category.id)
                        }
                    }
                    TextField("Amount", text: $amountText)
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
                        Slider(value: $threshold, in: 0.1...1.0, step: 0.05)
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
            .navigationTitle(existing == nil ? "New Budget" : "Edit Budget")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { save() }
                        .disabled(!isValid || isSaving)
                }
            }
        }
    }

    private var isValid: Bool {
        !name.trimmingCharacters(in: .whitespaces).isEmpty && (Double(amountText) ?? 0) > 0
    }

    private func save() {
        var budget = existing ?? BudgetDTO(name: name, categoryId: categoryId, amount: 0)
        budget.name = name.trimmingCharacters(in: .whitespaces)
        budget.categoryId = categoryId
        budget.amount = Double(amountText) ?? budget.amount
        budget.period = period.rawValue
        budget.alertThreshold = threshold
        budget.rollover = rollover
        budget.isActive = isActive
        budget.updatedAt = zapNowMs()
        isSaving = true
        Task {
            let saved = await model.saveBudget(budget)
            isSaving = false
            if saved { dismiss() }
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
            _type = State(initialValue: TxType(rawValue: existing.type) ?? .expense)
            _categoryId = State(initialValue: existing.categoryId ?? "")
            _frequency = State(initialValue: RecurringFrequency(rawValue: existing.frequency) ?? .monthly)
            _interval = State(initialValue: existing.interval)
            _startDate = State(initialValue: Date(timeIntervalSince1970: TimeInterval(existing.startDate) / 1000))
            _isActive = State(initialValue: existing.isActive)
        }
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Rule") {
                    TextField("Name", text: $name)
                    TextField("Description", text: $descriptionText)
                    TextField("Amount", text: $amountText)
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
            .navigationTitle(existing == nil ? "New Recurring Rule" : "Edit Recurring Rule")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { save() }
                        .disabled(!isValid || isSaving)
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
            if saved { dismiss() }
        }
    }
}

private extension Double {
    func formattedAmount(currency: String) -> String {
        PocketZapFormat.amount(self, currency: currency)
    }
}
