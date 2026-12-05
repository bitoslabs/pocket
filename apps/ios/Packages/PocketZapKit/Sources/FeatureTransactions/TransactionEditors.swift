import Foundation
import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
#if os(iOS)
import UIKit
#endif

// MARK: - Transaction editor

struct TransactionEditorView: View {
    let model: AppModel
    let existing: TransactionDTO?

    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var i18n: PocketZapLocalizationStore

    @State private var type: TxType = .expense
    @State private var amountText = ""
    @State private var currency = "SATS"
    @State private var descriptionText = ""
    @State private var categoryId = ""
    @State private var accountId = ""
    @State private var fromAccountId = ""
    @State private var toAccountId = ""
    @State private var targetAmountText = ""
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
            _accountId = State(initialValue: source.accountId ?? source.fromAccountId ?? source.toAccountId ?? "")
            _fromAccountId = State(initialValue: source.fromAccountId ?? "")
            _toAccountId = State(initialValue: source.toAccountId ?? "")
            _targetAmountText = State(initialValue: source.targetAmount.map { String($0) } ?? "")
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
            title: existing == nil ? i18n.t("tx.logTitle") : i18n.t("tx.editTitle"),
            isSaveDisabled: !isValid || isSaving,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            if existing == nil, (type == .expense || type == .income), !recentPresets.isEmpty {
                Section("Repeat recent") {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(recentPresets) { preset in
                                Button {
                                    applyPreset(preset)
                                } label: {
                                    HStack(spacing: 5) {
                                        Text(preset.description?.isEmpty == false ? (preset.description ?? "") : (categoryName(for: preset.category) ?? preset.type.capitalized))
                                            .font(.caption.weight(.semibold))
                                            .foregroundStyle(PocketZapColors.text)
                                            .lineLimit(1)
                                        Text("·")
                                            .foregroundStyle(PocketZapColors.muted)
                                        Text(PocketZapFormat.amount(preset.amount, currency: preset.unit))
                                            .font(.caption.weight(.bold).monospacedDigit())
                                            .foregroundStyle(PocketZapColors.accent)
                                    }
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .background(PocketZapColors.surface2, in: Capsule())
                                    .overlay(
                                        Capsule().strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                                    )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }
            }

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
                    if let to = crossCurrencyTargetAccount {
                        TextField("Amount received (\(to.currency))", text: $targetAmountText)
                        #if os(iOS)
                            .keyboardType(.decimalPad)
                        #endif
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

    private var recentPresets: [TransactionDTO] {
        var seen = Set<String>()
        var result: [TransactionDTO] = []
        for tx in model.transactions where tx.type == type.rawValue && tx.amount > 0 {
            let desc = (tx.description ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let cat = tx.category ?? ""
            guard !desc.isEmpty || !cat.isEmpty else { continue }
            let key = "\(desc.lowercased())|\(cat)|\(Int(tx.amount))|\(tx.unit.uppercased())"
            if seen.insert(key).inserted {
                result.append(tx)
                if result.count == 4 { break }
            }
        }
        return result
    }

    private func categoryName(for id: String?) -> String? {
        guard let id, !id.isEmpty else { return nil }
        return model.categories.first { $0.id == id }?.name
    }

    private func applyPreset(_ tx: TransactionDTO) {
        if let acc = tx.accountId, !acc.isEmpty {
            accountId = acc
        }
        currency = tx.unit
        amountText = formatGroupedNumericInput(
            tx.amount.truncatingRemainder(dividingBy: 1) == 0
                ? String(Int64(tx.amount))
                : String(tx.amount)
        )
        descriptionText = tx.description ?? ""
        categoryId = tx.category ?? ""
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
        model.accounts.filter { $0.id != fromAccountId }
    }

    private var crossCurrencyTargetAccount: LedgerAccountDTO? {
        guard type == .transfer,
              let from = model.accounts.first(where: { $0.id == fromAccountId }),
              let to = model.accounts.first(where: { $0.id == toAccountId }),
              from.currency != to.currency else { return nil }
        return to
    }

    private var parsedTargetAmount: Double? {
        Double(targetAmountText.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: ",", with: ""))
    }

    private var transferValidationMessage: String? {
        guard type == .transfer else { return nil }
        guard let from = model.accounts.first(where: { $0.id == fromAccountId }),
              let to = model.accounts.first(where: { $0.id == toAccountId }) else { return nil }
        if from.id == to.id { return "Source and destination must differ." }
        if from.currency != to.currency, (parsedTargetAmount ?? 0) <= 0 {
            return "Enter the amount received in \(to.currency)."
        }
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
            return !accountId.isEmpty && !assetId.isEmpty && (parsedQuantity ?? 0) > 0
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
            transaction.targetAmount = crossCurrencyTargetAccount != nil ? parsedTargetAmount : nil
        case .investment:
            let resolvedAccountId = accountId.isEmpty ? model.accounts.first?.id : accountId
            transaction.fromAccountId = resolvedAccountId
            transaction.accountId = resolvedAccountId
            if let account = model.accounts.first(where: { $0.id == resolvedAccountId }) {
                transaction.unit = account.currency
            }
            transaction.assetId = assetId
            transaction.assetQuantity = parsedQuantity
        case .investmentReturn:
            let resolvedAccountId = accountId.isEmpty ? model.accounts.first?.id : accountId
            transaction.toAccountId = resolvedAccountId
            transaction.accountId = resolvedAccountId
            if let account = model.accounts.first(where: { $0.id == resolvedAccountId }) {
                transaction.unit = account.currency
            }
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
    @EnvironmentObject private var i18n: PocketZapLocalizationStore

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
    @EnvironmentObject private var i18n: PocketZapLocalizationStore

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
