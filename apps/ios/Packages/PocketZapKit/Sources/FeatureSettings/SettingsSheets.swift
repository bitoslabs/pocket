import SwiftUI
import Foundation
import DesignSystem
import CoreUI
import RustBridge
import AppSecurity
import AICore

#if os(iOS)
import UIKit
#elseif os(macOS)
import AppKit
#endif


enum CategoryFilter: String, CaseIterable, Identifiable {
    case all, expense, income, both

    var id: String { rawValue }

    var title: String {
        switch self {
        case .all: return "All"
        case .expense: return "Expense"
        case .income: return "Income"
        case .both: return "Both"
        }
    }
}

struct CategoryEditorDraft: Identifiable {
    let id: String
    var name: String
    var icon: String
    var color: String
    var type: CategoryType
    let original: CategoryDTO?

    init(category: CategoryDTO? = nil) {
        id = category?.id ?? UUID().uuidString
        name = category?.name ?? ""
        icon = category?.icon ?? "📌"
        color = category?.color ?? "#8C8C8C"
        type = CategoryType(rawValue: category?.type ?? "") ?? .expense
        original = category
    }
}

let categoryIcons = [
    "🍔", "☕", "🛒", "🚗", "⛽", "🏠", "💡", "📱", "🎮", "🎬",
    "🎵", "✈️", "🏥", "💊", "📚", "🎓", "👕", "💄", "🐶", "🎁",
    "💼", "💰", "📈", "💻", "❤️", "🌱", "🔧", "📌", "⚡", "🏦",
]

let categoryColors = [
    "#FF6B6B", "#F97316", "#F59E0B", "#EAB308", "#22C55E", "#10B981",
    "#14B8A6", "#06B6D4", "#3B82F6", "#6366F1", "#8B5CF6", "#A855F7",
    "#EC4899", "#F43F5E", "#8C8C8C",
]

let priceCurrencies = [
    "USD", "EUR", "GBP", "JPY", "CNY", "KRW", "INR", "SGD", "MYR",
    "THB", "LAK", "VND", "PHP", "IDR", "AUD", "CAD", "BRL", "NGN", "ZAR",
    "RUB", "TRY", "AED", "CHF", "SEK", "MXN",
]

let accountCurrencies = ["SATS", "BTC"] + priceCurrencies

struct AccountEditorDraft: Identifiable {
    let id = UUID()
    let account: LedgerAccountDTO?
}

struct AccountTotal: Identifiable {
    let currency: String
    let value: Double
    var id: String { currency }
}

struct AssetEditorDraft: Identifiable {
    let id = UUID()
    let asset: InvestmentAssetDTO?
}

struct CustomAccentSheet: View {
    let onApply: (String) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var hex: String
    @State private var fallbackColor: Color

    init(initialHex: String, onApply: @escaping (String) -> Void) {
        self.onApply = onApply
        let normalized = initialHex.uppercased()
        _hex = State(initialValue: normalized)
        _fallbackColor = State(initialValue: Color(hex: normalized) ?? .cyan)
    }

    private var color: Color { Color(hex: hex) ?? fallbackColor }
    private var onColor: Color { color.pocketZapOnColor }
    private var isValidHex: Bool { Color(hex: hex) != nil }
    private var contrastWithWhite: Double { Self.contrast(whiteOn: color) }

    private var pickerBinding: Binding<Color> {
        Binding(
            get: { color },
            set: { newValue in
                fallbackColor = newValue
                if let value = newValue.pocketZapHex {
                    hex = value.uppercased()
                }
            }
        )
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: PocketZapSpacing.lg) {
                    previewCard

                    VStack(alignment: .leading, spacing: 8) {
                        Text("Pick a color")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PocketZapColors.text)
                        ColorPicker("Accent color", selection: pickerBinding, supportsOpacity: false)
                            .labelsHidden()
                            .accessibilityLabel("Accent color picker")
                    }

                    hexField

                    if contrastWithWhite < 3 {
                        contrastHint
                    }
                }
                .padding(PocketZapSpacing.lg)
            }
            .background(PocketZapColors.bg)
            .navigationTitle("Custom accent")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Apply") {
                        onApply(color.pocketZapHex ?? hex.uppercased())
                        dismiss()
                    }
                    .disabled(!isValidHex)
                }
            }
        }
        #if os(iOS)
        .presentationDetents([.medium, .large])
        #endif
    }

    private var previewCard: some View {
        HStack(spacing: PocketZapSpacing.md) {
            ZStack {
                Circle()
                    .fill(color)
                    .frame(width: 64, height: 64)
                    .overlay(Circle().strokeBorder(Color.black.opacity(0.10), lineWidth: 1))
                Image(systemName: "checkmark")
                    .font(.system(size: 22, weight: .bold))
                    .foregroundStyle(onColor)
            }

            VStack(alignment: .leading, spacing: 6) {
                Text(hex.uppercased())
                    .font(.subheadline.monospaced().weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Text("Accent preview")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
                HStack(spacing: 6) {
                    Text("Zap")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(onColor)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(color)
                        .clipShape(Capsule())
                    Text("Selected")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(color)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(color.opacity(0.14))
                        .clipShape(Capsule())
                }
            }

            Spacer(minLength: 0)
        }
        .padding(PocketZapSpacing.lg)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    private var hexField: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Hex")
                .font(.caption.weight(.semibold))
                .foregroundStyle(PocketZapColors.muted)
            HStack(spacing: PocketZapSpacing.sm) {
                TextField("#RRGGBB", text: $hex)
                    .textFieldStyle(.roundedBorder)
                    .font(.body.monospaced())
                    .autocorrectionDisabled()
                    #if os(iOS)
                    .textInputAutocapitalization(.characters)
                    #endif
                if !isValidHex {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .foregroundStyle(PocketZapColors.expense)
                }
            }
            if !isValidHex {
                Text("Enter a hex color like #22D3EE.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.expense)
            }
        }
    }

    private var contrastHint: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label(
                "White text on this accent is low contrast (\(String(format: "%.1f", contrastWithWhite)):1).",
                systemImage: "exclamationmark.triangle.fill"
            )
            .font(.caption2)
            .foregroundStyle(PocketZapColors.expense)

            Button {
                if let deeper = Self.darkened(hex) {
                    hex = deeper
                }
            } label: {
                Text("Use a deeper shade")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.accent)
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(PocketZapColors.expense.opacity(0.08))
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private static func relativeLuminance(of color: Color) -> Double? {
        guard let hex = color.pocketZapHex,
              let rgb = UInt64(hex.dropFirst(), radix: 16) else {
            return nil
        }
        func linear(_ value: UInt64) -> Double {
            let channel = Double(value & 0xFF) / 255
            return channel <= 0.04045 ? channel / 12.92 : pow((channel + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(rgb >> 16)
            + 0.7152 * linear(rgb >> 8)
            + 0.0722 * linear(rgb)
    }

    private static func contrast(whiteOn color: Color) -> Double {
        guard let luminance = relativeLuminance(of: color) else { return 1 }
        return 1.05 / (luminance + 0.05)
    }

    private static func darkened(_ hex: String) -> String? {
        var value = hex.trimmingCharacters(in: .whitespacesAndNewlines)
        if value.hasPrefix("#") { value.removeFirst() }
        guard value.count == 6, let rgb = UInt64(value, radix: 16) else { return nil }

        var red = Double((rgb >> 16) & 0xFF)
        var green = Double((rgb >> 8) & 0xFF)
        var blue = Double(rgb & 0xFF)

        func luminance() -> Double {
            func linear(_ channel: Double) -> Double {
                let value = channel / 255
                return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue)
        }

        var steps = 0
        while luminance() > 0.30 && steps < 12 {
            red *= 0.85
            green *= 0.85
            blue *= 0.85
            steps += 1
        }

        return String(
            format: "#%02X%02X%02X",
            Int(red.rounded()),
            Int(green.rounded()),
            Int(blue.rounded())
        )
    }
}

struct CategoryEditorSheet: View {
    let model: AppModel
    let draft: CategoryEditorDraft
    let onClose: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name: String
    @State private var icon: String
    @State private var color: String
    @State private var type: CategoryType
    @State private var isSaving = false

    init(model: AppModel, draft: CategoryEditorDraft, onClose: @escaping () -> Void) {
        self.model = model
        self.draft = draft
        self.onClose = onClose
        _name = State(initialValue: draft.name)
        _icon = State(initialValue: draft.icon)
        _color = State(initialValue: draft.color)
        _type = State(initialValue: draft.type)
    }

    private var canSave: Bool {
        !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && model.authenticated
            && !isSaving
    }

    var body: some View {
        PocketZapEditorSheet(
            title: draft.original == nil ? "New category" : "Edit category",
            saveTitle: isSaving ? "Saving…" : "Save",
            isSaveDisabled: !canSave,
            onCancel: { dismiss() },
            onSave: { save() }
        ) {
            Section {
                HStack(spacing: PocketZapSpacing.md) {
                    Text(icon)
                        .font(.system(size: 24))
                        .frame(width: 46, height: 46)
                        .background(
                            (Color(hex: color) ?? PocketZapColors.muted).opacity(0.14)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(name.isEmpty ? "Category name" : name)
                            .font(.headline)
                            .foregroundStyle(PocketZapColors.text)
                        Text("\(type.title) · Preview")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                }
                .padding(.vertical, 4)
            }

            Section("Name") {
                TextField("e.g. Coffee", text: $name)
            }

            Section("Type") {
                Picker("Type", selection: $type) {
                    ForEach(CategoryType.allCases) { option in
                        Text(option.title).tag(option)
                    }
                }
                .pickerStyle(.segmented)
            }

            Section("Icon") {
                LazyVGrid(
                    columns: [GridItem(.adaptive(minimum: 40), spacing: PocketZapSpacing.sm)],
                    spacing: 8
                ) {
                    ForEach(categoryIcons, id: \.self) { emoji in
                        Button {
                            icon = emoji
                        } label: {
                            Text(emoji)
                                .font(.system(size: 20))
                                .frame(maxWidth: .infinity, minHeight: 40)
                                .background(
                                    icon == emoji
                                        ? PocketZapColors.accent.opacity(0.16)
                                        : PocketZapColors.surface2
                                )
                                .clipShape(
                                    RoundedRectangle(cornerRadius: 11, style: .continuous)
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: 11, style: .continuous)
                                        .strokeBorder(
                                            icon == emoji
                                                ? PocketZapColors.accent
                                                : PocketZapColors.borderSoft,
                                            lineWidth: 1
                                        )
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            Section("Color") {
                LazyVGrid(
                    columns: [GridItem(.adaptive(minimum: 36), spacing: PocketZapSpacing.md)],
                    spacing: 12
                ) {
                    ForEach(categoryColors, id: \.self) { hex in
                        Button {
                            color = hex
                        } label: {
                            Circle()
                                .fill(Color(hex: hex) ?? PocketZapColors.muted)
                                .frame(width: 30, height: 30)
                                .overlay(
                                    Circle().strokeBorder(
                                        Color.primary,
                                        lineWidth: color == hex ? 2 : 0
                                    )
                                )
                                .overlay(
                                    Image(systemName: "checkmark")
                                        .font(.caption2.weight(.bold))
                                        .foregroundStyle(.white)
                                        .opacity(color == hex ? 1 : 0)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            if !model.authenticated {
                Section {
                    Text("Sign in to create custom categories.")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
            }
        }
        #if os(iOS)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        #endif
    }

    private func save() {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let entry: CategoryDTO
        if let original = draft.original {
            entry = CategoryDTO(
                id: original.id,
                owner: original.owner,
                name: trimmed,
                icon: icon,
                color: color,
                type: type.rawValue,
                isCustom: true,
                createdAt: original.createdAt,
                updatedAt: original.updatedAt
            )
        } else {
            entry = CategoryDTO(
                name: trimmed,
                icon: icon,
                color: color,
                type: type.rawValue,
                isCustom: true
            )
        }
        isSaving = true
        Task {
            let saved = await model.saveCategory(entry)
            isSaving = false
            if saved {
                onClose()
                dismiss()
            }
        }
    }
}

struct ProfileEditorSheet: View {
    let onCancel: () -> Void
    let onSave: (String, String, String, String, String) -> Void

    @State private var name: String
    @State private var about: String
    @State private var picture: String
    @State private var nip05: String
    @State private var lud16: String

    init(
        initialName: String,
        initialAbout: String,
        initialPicture: String,
        initialNip05: String,
        initialLud16: String,
        onCancel: @escaping () -> Void,
        onSave: @escaping (String, String, String, String, String) -> Void
    ) {
        self.onCancel = onCancel
        self.onSave = onSave
        _name = State(initialValue: initialName)
        _about = State(initialValue: initialAbout)
        _picture = State(initialValue: initialPicture)
        _nip05 = State(initialValue: initialNip05)
        _lud16 = State(initialValue: initialLud16)
    }

    var body: some View {
        PocketZapEditorSheet(
            title: "Edit profile",
            saveTitle: "Save profile",
            isSaveDisabled: false,
            onCancel: onCancel,
            onSave: { onSave(name, about, picture, nip05, lud16) }
        ) {
            Section("Public profile") {
                TextField("Display name", text: $name)
                TextField("Bio", text: $about, axis: .vertical)
                    .lineLimit(2...4)
                TextField("Picture URL", text: $picture)
                    #if os(iOS)
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    #endif
                TextField("NIP-05 — you@domain.com", text: $nip05)
                    #if os(iOS)
                    .keyboardType(.emailAddress)
                    .textInputAutocapitalization(.never)
                    #endif
                TextField("Lightning address — you@getalby.com", text: $lud16)
                    #if os(iOS)
                    .textInputAutocapitalization(.never)
                    #endif
            }

            Section {
                Text("Saved on this device first. When signed in, PocketZap signs and publishes this as kind 0 metadata to your relays.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
        }
    }
}

struct AccountEditorSheet: View {
    let account: LedgerAccountDTO?
    let balance: Double?
    let isFirstAccount: Bool
    let onCancel: () -> Void
    let onSave: (String, String, String, Bool) -> Void
    let onDelete: (() -> Void)?

    @State private var name: String
    @State private var currency: String
    @State private var opening: String
    @State private var makeDefault: Bool
    @State private var confirmDelete = false

    init(
        account: LedgerAccountDTO?,
        balance: Double?,
        isFirstAccount: Bool,
        onCancel: @escaping () -> Void,
        onSave: @escaping (String, String, String, Bool) -> Void,
        onDelete: (() -> Void)?
    ) {
        self.account = account
        self.balance = balance
        self.isFirstAccount = isFirstAccount
        self.onCancel = onCancel
        self.onSave = onSave
        self.onDelete = onDelete
        _name = State(initialValue: account?.name ?? "")
        _currency = State(initialValue: account?.currency ?? "SATS")
        _opening = State(initialValue: account.map { String($0.openingBalance) } ?? "0")
        _makeDefault = State(
            initialValue: account?.isDefault == true || (account == nil && isFirstAccount)
        )
    }

    var body: some View {
        PocketZapEditorSheet(
            title: account == nil ? "New account" : "Edit account",
            saveTitle: account == nil ? "Add account" : "Save changes",
            isSaveDisabled: name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
            onCancel: onCancel,
            onSave: { onSave(name, currency, opening, makeDefault) }
        ) {
            Section("Account") {
                TextField("Account name", text: $name)
                Picker("Currency", selection: $currency) {
                    ForEach(accountCurrencies, id: \.self) { code in
                        Text(code).tag(code)
                    }
                }
                TextField("Opening balance", text: $opening)
                    #if os(iOS)
                    .keyboardType(.decimalPad)
                    #endif
            }

            Section("Default") {
                Toggle("Default account", isOn: $makeDefault)
                    .disabled(account?.isDefault == true || (account == nil && isFirstAccount))
                Text("Unassigned entries and new transactions use this account.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }

            Section("Details") {
                if let balance {
                    LabeledContent("Current balance") {
                        Text(PocketZapFormat.amount(balance, currency: currency))
                            .monospacedDigit()
                            .foregroundStyle(PocketZapColors.income)
                    }
                }
                Text("Opening balance is the starting amount before transactions. The first account becomes the default.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }

            if onDelete != nil {
                Section {
                    Button("Delete account", role: .destructive) {
                        confirmDelete = true
                    }
                }
            }
        }
        .confirmationDialog(
            "Delete account?",
            isPresented: $confirmDelete,
            titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) { onDelete?() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Transactions keep their history but this account will no longer be available for new entries.")
        }
    }
}

struct AssetEditorSheet: View {
    let asset: InvestmentAssetDTO?
    let position: AssetPositionDTO?
    let onCancel: () -> Void
    let onSave: (String, String, String) -> Void
    let onDelete: (() -> Void)?

    @State private var name: String
    @State private var subtype: AssetSubtype
    @State private var symbol: String
    @State private var confirmDelete = false

    init(
        asset: InvestmentAssetDTO?,
        position: AssetPositionDTO?,
        onCancel: @escaping () -> Void,
        onSave: @escaping (String, String, String) -> Void,
        onDelete: (() -> Void)?
    ) {
        self.asset = asset
        self.position = position
        self.onCancel = onCancel
        self.onSave = onSave
        self.onDelete = onDelete
        _name = State(initialValue: asset?.name ?? "")
        _subtype = State(initialValue: AssetSubtype(rawValue: asset?.subtype ?? "") ?? .crypto)
        _symbol = State(initialValue: asset?.symbol ?? "")
    }

    var body: some View {
        PocketZapEditorSheet(
            title: asset == nil ? "New asset" : "Edit asset",
            saveTitle: asset == nil ? "Add asset" : "Save changes",
            isSaveDisabled: name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
            onCancel: onCancel,
            onSave: { onSave(name, subtype.rawValue, symbol) }
        ) {
            Section("Asset") {
                TextField("Asset name", text: $name)
                Picker("Subtype", selection: $subtype) {
                    ForEach(AssetSubtype.allCases) { subtype in
                        Text(subtype.title).tag(subtype)
                    }
                }
                TextField("Symbol", text: $symbol)
                    #if os(iOS)
                    .textInputAutocapitalization(.characters)
                    #endif
            }

            Section("Position") {
                if let position {
                    LabeledContent("Quantity") {
                        Text(PocketZapFormat.number(position.quantity))
                            .monospacedDigit()
                    }
                    LabeledContent("Cost basis") {
                        Text(PocketZapFormat.sats(position.costBasis))
                            .monospacedDigit()
                            .foregroundStyle(PocketZapColors.zap)
                    }
                } else {
                    Text("No investment entries yet. Quantity and cost basis appear after the first investment.")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
            }

            if onDelete != nil {
                Section {
                    Button("Delete asset", role: .destructive) {
                        confirmDelete = true
                    }
                }
            }
        }
        .confirmationDialog(
            "Delete asset?",
            isPresented: $confirmDelete,
            titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) { onDelete?() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Investment entries keep their history but this asset will be removed.")
        }
    }
}

struct SettingsCard<Content: View>: View {
    let title: String
    let actionTitle: String?
    let action: (() -> Void)?
    @ViewBuilder let content: Content
    @Environment(\.pocketZapCompact) private var compact

    init(
        title: String,
        actionTitle: String? = nil,
        action: (() -> Void)? = nil,
        @ViewBuilder content: () -> Content
    ) {
        self.title = title
        self.actionTitle = actionTitle
        self.action = action
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.xs : PocketZapSpacing.sm) {
            HStack {
                Text(title)
                    .font(.headline)
                    .foregroundStyle(PocketZapColors.text)
                Spacer()
                if let actionTitle, let action {
                    Button(actionTitle, action: action)
                        .font(.caption.weight(.semibold))
                        .buttonStyle(.bordered)
                        .tint(PocketZapColors.accent)
                }
            }
            content
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pocketZapCard(padding: compact ? PocketZapSpacing.md : PocketZapSpacing.lg)
    }
}


struct IdentityBackupPayload: Identifiable {
    let id = UUID()
    let nsec: String
    let npub: String
}

struct IdentityBackupSheet: View {
    let payload: IdentityBackupPayload
    let onDone: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var revealed = false

    private var document: String {
        """
        {
          "app": "PocketZap",
          "type": "nostr-identity-backup",
          "npub": "\(payload.npub)",
          "nsec": "\(payload.nsec)"
        }
        """
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: PocketZapSpacing.lg) {
                    Text("Anyone with this key controls your identity. Store the backup offline and never share it.")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.zap)

                    VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                        Text("Secret key")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.muted)
                        Text(revealed ? payload.nsec : "••••••••••••••••••••••••")
                            .font(.system(.body, design: .monospaced))
                            .foregroundStyle(PocketZapColors.text)
                            .textSelection(.enabled)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(PocketZapSpacing.md)
                            .background(PocketZapColors.surface2)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }

                    HStack(spacing: PocketZapSpacing.sm) {
                        Button {
                            revealed.toggle()
                        } label: {
                            Label(revealed ? "Hide" : "Reveal", systemImage: revealed ? "eye.slash" : "eye")
                        }
                        .buttonStyle(.bordered)

                        Button {
                            copyToClipboard(payload.nsec)
                        } label: {
                            Label("Copy", systemImage: "doc.on.doc")
                        }
                        .buttonStyle(.bordered)

                        ShareLink(item: document) {
                            Label("Share backup", systemImage: "square.and.arrow.up")
                        }
                        .buttonStyle(.bordered)
                    }

                    Text("The shared backup is a JSON document containing your npub and nsec. Delete it from messaging apps and cloud storage when you are done.")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
                .padding(PocketZapSpacing.lg)
                .frame(maxWidth: 640, alignment: .leading)
                .frame(maxWidth: .infinity)
            }
            .background(PocketZapColors.bg)
            .navigationTitle("Secret key backup")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Done") {
                        dismiss()
                        onDone()
                    }
                }
            }
        }
    }

    private func copyToClipboard(_ value: String) {
        #if os(iOS)
        UIPasteboard.general.string = value
        #elseif os(macOS)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(value, forType: .string)
        #endif
    }
}
