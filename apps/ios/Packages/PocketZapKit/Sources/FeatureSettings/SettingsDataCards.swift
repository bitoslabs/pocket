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


extension SettingsView {
    // MARK: - Categories

    var accountsCard: some View {
        SettingsCard(
            title: "Accounts",
            actionTitle: "Add",
            action: { accountDraft = AccountEditorDraft(account: nil) }
        ) {
            if model.accounts.isEmpty {
                PocketZapEmptyState(
                    title: "No accounts yet",
                    message: "Add a cash account to separate balances, currencies and transfers.",
                    systemImage: "banknote",
                    actionTitle: "Add first account"
                ) {
                    accountDraft = AccountEditorDraft(account: nil)
                }
            } else {
                accountTotalsRow
                ForEach(model.accounts) { account in
                    accountRow(account)
                    if account.id != model.accounts.last?.id {
                        Divider().overlay(PocketZapColors.borderSoft)
                    }
                }
                Text("Tap an account to edit. Transfers require matching currencies.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            quickAddAccountPresetsRow
        }
        .sheet(item: $accountDraft) { draft in
            AccountEditorSheet(
                account: draft.account,
                balance: draft.account.flatMap { model.accountBalance(for: $0.id) },
                isFirstAccount: model.accounts.isEmpty,
                onCancel: { accountDraft = nil },
                onSave: { name, currency, opening, makeDefault in
                    saveAccount(
                        draft.account,
                        name: name,
                        currency: currency,
                        opening: opening,
                        makeDefault: makeDefault
                    )
                },
                onDelete: draft.account.map { account in
                    {
                        Task {
                            _ = await model.deleteAccount(account)
                            accountDraft = nil
                        }
                    }
                }
            )
        }
    }

    private var quickAddAccountPresetsRow: some View {
        let presets: [(label: String, name: String, currency: String)] = [
            ("+ ⚡ Sats", "Lightning Sats", "SATS"),
            ("+ 🇱🇦 Kip", "Kip Cash", "LAK"),
            ("+ 🇹🇭 Baht", "Baht Cash", "THB"),
            ("+ 🇺🇸 USD", "USD Cash", "USD"),
        ]
        return VStack(alignment: .leading, spacing: 6) {
            Text("QUICK ADD")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(PocketZapColors.muted)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(presets, id: \.currency) { preset in
                        Button {
                            Task {
                                let now = Int64(Date().timeIntervalSince1970 * 1000)
                                let dto = LedgerAccountDTO(
                                    owner: model.owner.isEmpty ? "guest" : model.owner,
                                    name: preset.name,
                                    currency: preset.currency,
                                    openingBalance: 0,
                                    isDefault: model.accounts.isEmpty,
                                    createdAt: now,
                                    updatedAt: now
                                )
                                _ = await model.saveAccount(dto)
                            }
                        } label: {
                            Text(preset.label)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(PocketZapColors.accent)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(
                                    PocketZapColors.accent.opacity(0.12),
                                    in: Capsule(style: .continuous)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(.top, 4)
    }

    private var accountTotalsRow: some View {
        let totals = Dictionary(grouping: model.accounts, by: \.currency)
            .map { currency, accounts in
                AccountTotal(
                    currency: currency,
                    value: accounts.reduce(0) {
                        $0 + (model.accountBalance(for: $1.id) ?? $1.openingBalance)
                    }
                )
            }
            .sorted { $0.currency < $1.currency }
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: PocketZapSpacing.xs) {
                ForEach(totals) { total in
                    Text(PocketZapFormat.amount(total.value, currency: total.currency))
                        .font(.caption.weight(.semibold).monospacedDigit())
                        .foregroundStyle(PocketZapColors.text)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(PocketZapColors.surface2)
                        .clipShape(Capsule())
                        .overlay(Capsule().strokeBorder(PocketZapColors.borderSoft, lineWidth: 1))
                }
            }
        }
    }

    private func accountRow(_ account: LedgerAccountDTO) -> some View {
        Button {
            accountDraft = AccountEditorDraft(account: account)
        } label: {
            HStack(spacing: PocketZapSpacing.sm) {
                PocketZapIconChip(systemImage: "banknote.fill", tint: PocketZapColors.accent, size: 38)
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(account.name)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PocketZapColors.text)
                            .lineLimit(1)
                        if account.isDefault {
                            PocketZapBadge("Default")
                        }
                    }
                    Text("\(account.currency) · opening \(PocketZapFormat.amount(account.openingBalance, currency: account.currency))")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 1) {
                    Text(PocketZapFormat.amount(
                        model.accountBalance(for: account.id) ?? account.openingBalance,
                        currency: account.currency
                    ))
                    .font(.subheadline.weight(.bold).monospacedDigit())
                    .foregroundStyle(PocketZapColors.income)
                    Text("balance")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
            }
            .padding(.vertical, 8)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    var assetsCard: some View {
        SettingsCard(
            title: "Assets",
            actionTitle: "Add",
            action: { assetDraft = AssetEditorDraft(asset: nil) }
        ) {
            if model.assets.isEmpty {
                PocketZapEmptyState(
                    title: "No assets yet",
                    message: "Add an asset before recording an investment or return.",
                    systemImage: "chart.line.uptrend.xyaxis",
                    actionTitle: "Add first asset"
                ) {
                    assetDraft = AssetEditorDraft(asset: nil)
                }
            } else {
                assetSummaryRow
                ForEach(model.assets) { asset in
                    assetRow(asset)
                    if asset.id != model.assets.last?.id {
                        Divider().overlay(PocketZapColors.borderSoft)
                    }
                }
                Text("Tap an asset to edit. Investment entries update quantity and cost basis.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
        }
        .sheet(item: $assetDraft) { draft in
            AssetEditorSheet(
                asset: draft.asset,
                position: draft.asset.flatMap { model.assetPosition(for: $0.id) },
                onCancel: { assetDraft = nil },
                onSave: { name, subtype, symbol in
                    saveAsset(draft.asset, name: name, subtype: subtype, symbol: symbol)
                },
                onDelete: draft.asset.map { asset in
                    {
                        Task {
                            _ = await model.deleteAsset(asset)
                            assetDraft = nil
                        }
                    }
                }
            )
        }
    }

    private var assetSummaryRow: some View {
        HStack(spacing: PocketZapSpacing.xs) {
            PocketZapBadge(
                "\(model.assets.count) holding\(model.assets.count == 1 ? "" : "s")",
                tint: PocketZapColors.zap
            )
            if let totalCost = model.assetPositionRows.isEmpty ? nil : model.assetPositionRows.reduce(0, { $0 + $1.costBasis }) {
                Text("Cost basis \(PocketZapFormat.sats(totalCost))")
                    .font(.caption.weight(.semibold).monospacedDigit())
                    .foregroundStyle(PocketZapColors.text)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(PocketZapColors.surface2)
                    .clipShape(Capsule())
                    .overlay(Capsule().strokeBorder(PocketZapColors.borderSoft, lineWidth: 1))
            }
        }
    }

    private func assetRow(_ asset: InvestmentAssetDTO) -> some View {
        let position = model.assetPosition(for: asset.id)
        return Button {
            assetDraft = AssetEditorDraft(asset: asset)
        } label: {
            HStack(spacing: PocketZapSpacing.sm) {
                PocketZapIconChip(systemImage: "chart.line.uptrend.xyaxis", tint: PocketZapColors.zap, size: 38)
                VStack(alignment: .leading, spacing: 2) {
                    Text(asset.name)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                        .lineLimit(1)
                    Text(assetSubtitle(asset, position: position))
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                if let position, position.costBasis != 0 {
                    VStack(alignment: .trailing, spacing: 1) {
                        Text(PocketZapFormat.sats(position.costBasis))
                            .font(.subheadline.weight(.bold).monospacedDigit())
                            .foregroundStyle(PocketZapColors.zap)
                        Text("cost basis")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                }
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
            }
            .padding(.vertical, 8)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func assetSubtitle(_ asset: InvestmentAssetDTO, position: AssetPositionDTO?) -> String {
        var parts = [asset.subtype.capitalized]
        if !asset.symbol.isEmpty { parts.append(asset.symbol) }
        if let position, position.quantity != 0 {
            parts.append("\(PocketZapFormat.number(position.quantity)) units")
        }
        return parts.joined(separator: " · ")
    }

    func saveAccount(
        _ base: LedgerAccountDTO?,
        name: String,
        currency: String,
        opening: String,
        makeDefault: Bool
    ) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        let account = LedgerAccountDTO(
            id: base?.id ?? PocketZapID.make("acc"),
            owner: base?.owner ?? "guest",
            name: trimmed,
            currency: currency.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(),
            openingBalance: Double(opening.replacingOccurrences(of: ",", with: "")) ?? 0,
            isDefault: base?.isDefault ?? (makeDefault || model.accounts.isEmpty),
            createdAt: base?.createdAt ?? now,
            updatedAt: now
        )
        isWorking = true
        Task {
            let saved = await model.saveAccount(account)
            if saved && makeDefault {
                _ = await model.setDefaultAccount(account)
            }
            isWorking = false
            accountDraft = nil
        }
    }

    func saveAsset(
        _ base: InvestmentAssetDTO?,
        name: String,
        subtype: String,
        symbol: String
    ) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        let asset = InvestmentAssetDTO(
            id: base?.id ?? PocketZapID.make("ast"),
            owner: base?.owner ?? "guest",
            name: trimmed,
            subtype: subtype,
            symbol: symbol.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(),
            createdAt: base?.createdAt ?? now,
            updatedAt: now
        )
        isWorking = true
        Task {
            _ = await model.saveAsset(asset)
            isWorking = false
            assetDraft = nil
        }
    }

    var categoriesCard: some View {
        SettingsCard(title: i18n.t("profile.categories")) {
            HStack(alignment: .top, spacing: PocketZapSpacing.sm) {
                Text("Built-in categories are read-only. Custom categories sync with your account.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                Spacer(minLength: 8)
                Button {
                    categoryDraft = CategoryEditorDraft()
                } label: {
                    Label("Add", systemImage: "plus")
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.small)
                .disabled(!model.authenticated)
            }

            HStack(spacing: PocketZapSpacing.sm) {
                Image(systemName: "magnifyingglass")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
                TextField("Search categories", text: $categoriesQuery)
                    .textFieldStyle(.plain)
                    .font(.subheadline)
                if !categoriesQuery.isEmpty {
                    Button {
                        categoriesQuery = ""
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(PocketZapColors.muted)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, PocketZapSpacing.md)
            .padding(.vertical, 10)
            .background(PocketZapColors.surface2)
            .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.input, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: PocketZapRadius.input, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: PocketZapSpacing.sm) {
                    ForEach(CategoryFilter.allCases) { filter in
                        Button {
                            categoryFilter = filter
                        } label: {
                            Text(filter.title)
                                .font(.caption.weight(.semibold))
                                .padding(.horizontal, 13)
                                .padding(.vertical, 7)
                                .foregroundStyle(
                                    categoryFilter == filter ? Color.white : PocketZapColors.text2
                                )
                                .background(
                                    categoryFilter == filter ? theme.accent : PocketZapColors.surface2
                                )
                                .clipShape(Capsule())
                                .overlay(
                                    Capsule().strokeBorder(
                                        categoryFilter == filter
                                            ? Color.clear
                                            : PocketZapColors.borderSoft,
                                        lineWidth: 1
                                    )
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }

            let usage = categoryUsage
            let visible = filteredCategories
            if visible.isEmpty {
                VStack(spacing: PocketZapSpacing.xs) {
                    Text("No categories match")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text("Try another word or filter.")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 18)
            } else {
                ForEach([CategoryFilter.expense, .income, .both]) { group in
                    let items = visible.filter { $0.type == group.rawValue }
                    if !items.isEmpty {
                        VStack(alignment: .leading, spacing: PocketZapSpacing.xs) {
                            HStack {
                                Text(group.title.uppercased())
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(PocketZapColors.muted)
                                Spacer()
                                Text("\(items.count)")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(PocketZapColors.text2)
                                    .padding(.horizontal, 7)
                                    .padding(.vertical, 2)
                                    .background(PocketZapColors.surface2)
                                    .clipShape(Capsule())
                            }
                            .padding(.horizontal, PocketZapSpacing.xs)
                            .padding(.top, PocketZapSpacing.xs)

                            VStack(spacing: 0) {
                                ForEach(items) { category in
                                    categoryRow(category, uses: usage[category.id] ?? 0)
                                    if category.id != items.last?.id {
                                        rowDivider
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if !model.authenticated {
                Text("Sign in to create custom categories.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
        }
        .sheet(item: $categoryDraft) { draft in
            CategoryEditorSheet(model: model, draft: draft) {
                categoryDraft = nil
            }
        }
        .confirmationDialog(
            "Delete category?",
            isPresented: Binding(
                get: { pendingCategoryDelete != nil },
                set: { if !$0 { pendingCategoryDelete = nil } }
            ),
            titleVisibility: .visible
        ) {
            Button("Delete", role: .destructive) {
                if let category = pendingCategoryDelete {
                    Task { _ = await model.deleteCategory(category) }
                }
                pendingCategoryDelete = nil
            }
            Button("Cancel", role: .cancel) { pendingCategoryDelete = nil }
        } message: {
            Text("Transactions that used this category keep their history but become uncategorized.")
        }
    }

    private var categoryUsage: [String: Int] {
        Dictionary(grouping: model.transactions, by: { $0.category ?? "" })
            .mapValues(\.count)
    }

    private var filteredCategories: [CategoryDTO] {
        let query = categoriesQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return model.categories
            .filter { categoryFilter == .all || $0.type == categoryFilter.rawValue }
            .filter { query.isEmpty || $0.name.lowercased().contains(query) }
            .sorted { $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending }
    }

    @ViewBuilder
    private func categoryRow(_ category: CategoryDTO, uses: Int) -> some View {
        let iconView = Text(category.icon)
            .font(.system(size: 19))
            .frame(width: 38, height: 38)
            .background((Color(hex: category.color) ?? PocketZapColors.muted).opacity(0.14))
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        let copyView = VStack(alignment: .leading, spacing: 2) {
            Text(category.name)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(PocketZapColors.text)
            Text(categoryMeta(category, uses: uses))
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
                .lineLimit(1)
        }

        HStack(spacing: PocketZapSpacing.sm) {
            if category.isCustom {
                Button {
                    categoryDraft = CategoryEditorDraft(category: category)
                } label: {
                    HStack(spacing: PocketZapSpacing.md) {
                        iconView
                        copyView
                        Spacer(minLength: 8)
                        Image(systemName: "chevron.right")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(PocketZapColors.muted)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)

                Button(role: .destructive) {
                    pendingCategoryDelete = category
                } label: {
                    Image(systemName: "trash")
                }
                .buttonStyle(.borderless)
            } else {
                HStack(spacing: PocketZapSpacing.md) {
                    iconView
                    copyView
                    Spacer(minLength: 8)
                    Text("Built-in")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
            }
        }
        .padding(.vertical, 7)
    }

    private func categoryMeta(_ category: CategoryDTO, uses: Int) -> String {
        let type = CategoryType(rawValue: category.type)?.title ?? category.type.capitalized
        let usage = uses == 1 ? "1 transaction" : "\(uses) transactions"
        return category.isCustom
            ? "\(type) · Custom · \(usage)"
            : "\(type) · \(usage)"
    }

    // MARK: - Encrypted backup

    var backupCard: some View {
        SettingsCard(title: i18n.t("profile.export")) {
            Text("Exports every owned record as a NIP-04 document encrypted to your Nostr key.")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
            Button("Export encrypted backup") {
                isWorking = true
                Task {
                    if let text = await model.exportBackupCiphertext() {
                        backupText = text
                    }
                    isWorking = false
                }
            }
            .buttonStyle(.bordered)
            .disabled(isWorking || !model.authenticated)

            if !backupText.isEmpty {
                TextEditor(text: $backupText)
                    .font(.system(.caption, design: .monospaced))
                    .frame(minHeight: 90)
                    .padding(6)
                    .background(PocketZapColors.surface2)
                    .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.input, style: .continuous))
            }

            Text("Restore a backup")
                .font(.caption)
                .foregroundStyle(PocketZapColors.text2)
            TextEditor(text: $restoreText)
                .font(.system(.caption, design: .monospaced))
                .frame(minHeight: 70)
                .padding(6)
                .background(PocketZapColors.surface2)
                .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.input, style: .continuous))
            Button("Restore backup") {
                isWorking = true
                Task {
                    _ = await model.importBackup(restoreText)
                    isWorking = false
                }
            }
            .buttonStyle(.borderedProminent)
            .disabled(
                isWorking
                    || !model.authenticated
                    || restoreText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            )
        }
    }

    // MARK: - Preferences

    var preferencesCard: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.lg) {
            settingsGroup("Theme Mode") {
                ForEach(Array(PocketZapThemeMode.allCases.enumerated()), id: \.offset) { index, mode in
                    themeModeRow(mode)
                    if index < PocketZapThemeMode.allCases.count - 1 {
                        rowDivider
                    }
                }
            }

            settingsGroup("Theme Color") {
                themeColorSection
            }

            settingsGroup("Display") {
                fontSizeRow
                rowDivider
                compactRow
                rowDivider
                typefaceRow
            }
        }
    }

    private func themeModeRow(_ mode: PocketZapThemeMode) -> some View {
        Button {
            withAnimation(.easeInOut(duration: 0.2)) { theme.mode = mode }
        } label: {
            HStack(spacing: PocketZapSpacing.md) {
                appearanceIcon(mode.systemImage)
                VStack(alignment: .leading, spacing: 2) {
                    Text(mode.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(modeDescription(mode))
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                Image(systemName: theme.mode == mode ? "largecircle.fill.circle" : "circle")
                    .font(.system(size: 20))
                    .foregroundStyle(theme.mode == mode ? theme.accent : PocketZapColors.muted)
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.vertical, PocketZapSpacing.md)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(theme.mode == mode ? .isSelected : [])
    }

    private var accentPresetName: String {
        PocketZapAccents.presets.first {
            $0.hex.caseInsensitiveCompare(theme.accentHex) == .orderedSame
        }?.name ?? "Custom"
    }

    private var themeColorSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .firstTextBaseline, spacing: PocketZapSpacing.sm) {
                Text("Accent color")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Spacer(minLength: 0)
                Text("\(accentPresetName) · \(theme.accentHex.uppercased())")
                    .font(.caption2.monospaced())
                    .foregroundStyle(theme.accent)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }

            Text("Used for buttons, selected tabs, switches, and highlights.")
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)

            LazyVGrid(
                columns: [GridItem(.adaptive(minimum: 46, maximum: 54), spacing: 8)],
                alignment: .leading,
                spacing: 8
            ) {
                ForEach(PocketZapAccents.presets) { preset in
                    accentSwatch(preset)
                }
            }

            Button {
                showingAccentPicker = true
            } label: {
                HStack(spacing: PocketZapSpacing.sm) {
                    Circle()
                        .fill(Color(hex: theme.accentHex) ?? theme.accent)
                        .frame(width: 26, height: 26)
                        .overlay(Circle().strokeBorder(Color.black.opacity(0.12), lineWidth: 0.5))

                    VStack(alignment: .leading, spacing: 1) {
                        Text("Custom color")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.text)
                        Text(theme.accentHex.uppercased())
                            .font(.caption2.monospaced())
                            .foregroundStyle(PocketZapColors.muted)
                    }

                    Spacer(minLength: 0)

                    Image(systemName: "eyedropper")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(theme.accent)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(PocketZapColors.surface2)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Custom color")
            .accessibilityValue(theme.accentHex.uppercased())
            .sheet(isPresented: $showingAccentPicker) {
                CustomAccentSheet(initialHex: theme.accentHex) { hex in
                    withAnimation(.easeInOut(duration: 0.2)) { theme.accentHex = hex }
                }
            }

            Button {
                withAnimation(.easeInOut(duration: 0.2)) {
                    theme.mode = .light
                    theme.accentHex = PocketZapAccents.defaultHex
                    theme.font = .system
                    theme.textSize = .regular
                    theme.compact = false
                }
            } label: {
                Label("Reset to reference", systemImage: "arrow.counterclockwise")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(theme.accent)
            }
            .buttonStyle(.plain)
        }
        .padding(PocketZapSpacing.lg)
    }

    private func accentSwatch(_ preset: PocketZapAccentPreset) -> some View {
        let color = Color(hex: preset.hex) ?? theme.accent
        let selected = theme.accentHex.caseInsensitiveCompare(preset.hex) == .orderedSame
        return Button {
            withAnimation(.easeInOut(duration: 0.2)) { theme.accentHex = preset.hex }
        } label: {
            ZStack {
                Circle()
                    .fill(color)
                    .frame(width: 34, height: 34)
                    .overlay(Circle().strokeBorder(Color.black.opacity(0.10), lineWidth: 0.5))
                if selected {
                    Image(systemName: "checkmark")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundStyle(color.pocketZapOnColor)
                }
            }
            .frame(width: 46, height: 46)
            .overlay {
                Circle()
                    .strokeBorder(selected ? PocketZapColors.text : Color.clear, lineWidth: 2)
                    .frame(width: 44, height: 44)
            }
            .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(preset.name) accent")
        .accessibilityValue(selected ? "Selected" : "")
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var fontSizeRow: some View {
        HStack(spacing: PocketZapSpacing.md) {
            appearanceIcon("textformat")
            VStack(alignment: .leading, spacing: 2) {
                Text("Font Size")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Text("Adjust text size across the app")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            HStack(spacing: 0) {
                ForEach(PocketZapTextSize.allCases) { size in
                    let selected = theme.textSize == size
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) { theme.textSize = size }
                    } label: {
                        Text(size.title)
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(selected ? theme.accent : PocketZapColors.text2)
                            .frame(width: 34, height: 34)
                            .background(selected ? theme.accent.opacity(0.16) : Color.clear)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Font size \(size.title)")
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
            .background(PocketZapColors.surface2)
            .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 9, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        }
        .padding(PocketZapSpacing.lg)
    }

    private var compactRow: some View {
        HStack(spacing: PocketZapSpacing.md) {
            appearanceIcon("rectangle.compress.vertical")
            VStack(alignment: .leading, spacing: 2) {
                Text("Compact Mode")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Text("Reduce spacing for denser screens.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer()
            Toggle(
                isOn: Binding(
                    get: { theme.compact },
                    set: { theme.compact = $0 }
                )
            ) {
                EmptyView()
            }
            .labelsHidden()
            .tint(theme.accent)
        }
        .padding(PocketZapSpacing.lg)
    }

    private var typefaceRow: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: PocketZapSpacing.md) {
                appearanceIcon("character")
                VStack(alignment: .leading, spacing: 2) {
                    Text("Typeface")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text("System, Serif, Mono or Playful")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
            }
            HStack(spacing: 6) {
                ForEach(PocketZapFontStyle.allCases) { style in
                    let selected = theme.font == style
                    Button {
                        theme.font = style
                    } label: {
                        Text(style.title)
                            .font(.caption2.weight(.semibold))
                            .fontDesign(style.design)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .foregroundStyle(selected ? theme.accent : PocketZapColors.text2)
                            .background(
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .fill(selected ? theme.accent.opacity(0.14) : PocketZapColors.surface2)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .strokeBorder(
                                        selected ? theme.accent.opacity(0.45) : PocketZapColors.borderSoft,
                                        lineWidth: 1
                                    )
                            )
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
        }
        .padding(PocketZapSpacing.lg)
    }

    private func appearanceIcon(_ name: String) -> some View {
        Image(systemName: name)
            .font(.system(size: 16, weight: .semibold))
            .foregroundStyle(theme.accent)
            .frame(width: 36, height: 36)
            .background(theme.accent.opacity(0.12))
            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
    }

    private func modeDescription(_ mode: PocketZapThemeMode) -> String {
        switch mode {
        case .system: return "Follow system setting"
        case .light: return "Always light theme"
        case .dark: return "Always dark theme"
        }
    }
}
