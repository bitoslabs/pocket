import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

/// Savings goals list & progress cards shown under the Goals tab.
struct SavingsGoalsContentView: View {
    let model: AppModel
    let hideBalances: Bool
    let onAdd: () -> Void
    let onEdit: (SavingsGoalDTO) -> Void
    let onDelete: (SavingsGoalDTO) -> Void

    var body: some View {
        ScrollView {
            LazyVStack(spacing: PocketZapSpacing.md) {
                if model.goals.isEmpty {
                    PocketZapEmptyState(
                        title: "No savings goals yet",
                        message: "Set a target like stacking 1,000,000 sats or an emergency fund.",
                        systemImage: "target"
                    )
                    Button {
                        onAdd()
                    } label: {
                        Label("Add goal", systemImage: "plus")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(PocketZapColors.accent)
                } else {
                    HStack {
                        Spacer()
                        Button {
                            onAdd()
                        } label: {
                            Label("Add goal", systemImage: "plus")
                        }
                        .buttonStyle(.bordered)
                    }

                    ForEach(model.goals) { goal in
                        let progress = model.goalProgress(for: goal.id)
                        let pct = min(max(progress?.percentage ?? 0, 0), 100)
                        let completed = progress?.completed ?? goal.isCompleted

                        PocketZapCard {
                            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                                HStack {
                                    Text(goal.icon.isEmpty ? "🎯" : goal.icon)
                                        .font(.title3)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(goal.name)
                                            .font(.headline)
                                            .foregroundStyle(PocketZapColors.text)
                                        Text(
                                            hideBalances
                                                ? "•••• / •••• \(goal.currency)"
                                                : "\(PocketZapFormat.amount(goal.currentAmount, currency: goal.currency)) / \(PocketZapFormat.amount(goal.targetAmount, currency: goal.currency))"
                                        )
                                        .font(.caption)
                                        .foregroundStyle(PocketZapColors.muted)
                                    }
                                    Spacer()
                                    PocketZapBadge(
                                        completed ? "Completed" : "\(Int(pct.rounded()))%",
                                        tint: completed ? PocketZapColors.income : PocketZapColors.accent
                                    )
                                }

                                ProgressView(value: pct, total: 100)
                                    .tint(completed ? PocketZapColors.income : PocketZapColors.accent)

                                HStack {
                                    if !completed, let remaining = progress?.remaining, remaining > 0 {
                                        Text(
                                            hideBalances
                                                ? "Remaining ••••"
                                                : "Remaining \(PocketZapFormat.amount(remaining, currency: goal.currency))"
                                        )
                                        .font(.caption2)
                                        .foregroundStyle(PocketZapColors.muted)
                                    }
                                    Spacer()
                                    Button("Edit") { onEdit(goal) }
                                        .font(.caption.weight(.semibold))
                                    Button("Delete", role: .destructive) { onDelete(goal) }
                                        .font(.caption)
                                }
                            }
                        }
                    }
                }
            }
            .padding(PocketZapSpacing.lg)
        }
        .refreshable { await model.refreshGoals() }
        .task { await model.refreshGoals() }
    }
}

struct SavingsGoalEditorView: View {
    let model: AppModel
    let existing: SavingsGoalDTO?

    @Environment(\.dismiss) private var dismiss

    @State private var name = ""
    @State private var targetText = ""
    @State private var currentText = "0"
    @State private var currency = "SATS"
    @State private var icon = "🎯"
    @State private var isSaving = false

    private let currencies = ["SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY"]

    init(model: AppModel, existing: SavingsGoalDTO?) {
        self.model = model
        self.existing = existing
        if let existing {
            _name = State(initialValue: existing.name)
            _targetText = State(initialValue: String(existing.targetAmount))
            _currentText = State(initialValue: String(existing.currentAmount))
            _currency = State(initialValue: existing.currency)
            _icon = State(initialValue: existing.icon)
        }
    }

    var body: some View {
        PocketZapEditorSheet(
            title: existing == nil ? "New savings goal" : "Edit savings goal",
            isSaveDisabled: !isValid || isSaving,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            Section("Goal") {
                TextField("Goal name (e.g. Stack 1M sats)", text: $name)
                TextField("Target amount", text: $targetText)
                #if os(iOS)
                    .keyboardType(.decimalPad)
                #endif
                TextField("Saved so far", text: $currentText)
                #if os(iOS)
                    .keyboardType(.decimalPad)
                #endif
                Picker("Currency", selection: $currency) {
                    ForEach(currencies, id: \.self) { code in
                        Text(code).tag(code)
                    }
                }
                TextField("Icon", text: $icon)
            }
        }
    }

    private var isValid: Bool {
        !name.trimmingCharacters(in: .whitespaces).isEmpty && (Double(targetText) ?? 0) > 0
    }

    private func save() {
        let target = Double(targetText) ?? 0
        let current = max(0, Double(currentText) ?? 0)
        var goal = existing ?? SavingsGoalDTO(name: name, targetAmount: target)
        goal.name = name.trimmingCharacters(in: .whitespaces)
        goal.targetAmount = target
        goal.currentAmount = current
        goal.currency = currency
        goal.icon = icon.trimmingCharacters(in: .whitespaces).isEmpty ? "🎯" : icon
        goal.isCompleted = current >= target
        goal.updatedAt = Int64(Date().timeIntervalSince1970 * 1000)

        isSaving = true
        Task {
            let saved = await model.saveGoal(goal)
            isSaving = false
            if saved { dismiss() }
        }
    }
}
