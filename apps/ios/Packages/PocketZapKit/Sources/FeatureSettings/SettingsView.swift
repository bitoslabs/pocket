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

private enum CategoryFilter: String, CaseIterable, Identifiable {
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

private struct CategoryEditorDraft: Identifiable {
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

private let categoryIcons = [
    "🍔", "☕", "🛒", "🚗", "⛽", "🏠", "💡", "📱", "🎮", "🎬",
    "🎵", "✈️", "🏥", "💊", "📚", "🎓", "👕", "💄", "🐶", "🎁",
    "💼", "💰", "📈", "💻", "❤️", "🌱", "🔧", "📌", "⚡", "🏦",
]

private let categoryColors = [
    "#FF6B6B", "#F97316", "#F59E0B", "#EAB308", "#22C55E", "#10B981",
    "#14B8A6", "#06B6D4", "#3B82F6", "#6366F1", "#8B5CF6", "#A855F7",
    "#EC4899", "#F43F5E", "#8C8C8C",
]

private let priceCurrencies = [
    "USD", "EUR", "GBP", "JPY", "CNY", "KRW", "INR", "SGD", "MYR",
    "THB", "LAK", "VND", "PHP", "IDR", "AUD", "CAD", "BRL", "NGN", "ZAR",
    "RUB", "TRY", "AED", "CHF", "SEK", "MXN",
]

private let accountCurrencies = ["SATS", "BTC"] + priceCurrencies

private struct AccountEditorDraft: Identifiable {
    let id = UUID()
    let account: LedgerAccountDTO?
}

private struct AccountTotal: Identifiable {
    let currency: String
    let value: Double
    var id: String { currency }
}

private struct AssetEditorDraft: Identifiable {
    let id = UUID()
    let asset: InvestmentAssetDTO?
}

public struct SettingsView: View {
    @EnvironmentObject private var theme: PocketZapThemeStore
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    @Environment(\.pocketZapCompact) private var compact

    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate
    private let onLock: () -> Void
    private let onLoggedOut: () -> Void

    @AppStorage("pocketzap.requireUnlock") private var requireUnlock = true
    @AppStorage("pocketzap.priceCurrency") private var priceCurrency = "USD"
    @AppStorage("pocketzap.showFiat") private var showFiat = true
    @AppStorage("pocketzap.rateSource") private var rateSource = "auto"
    @AppStorage("pocketzap.manualRate") private var manualRate = 0.0
    @AppStorage("pocketzap.profileName") private var profileName = ""
    @AppStorage("pocketzap.profileAbout") private var profileAbout = ""
    @AppStorage("pocketzap.profilePicture") private var profilePicture = ""
    @AppStorage("pocketzap.profileNip05") private var profileNip05 = ""
    @AppStorage("pocketzap.profileLud16") private var profileLud16 = ""
    @State private var showProfileEditor = false
    @State private var importText = ""
    @State private var showingImport = false
    @State private var generatedNsec: String?
    @State private var newRelay = ""
    @State private var satsText = ""
    @State private var fiatText = ""
    @State private var conversionResult = ""
    @State private var isWorking = false
    @State private var backupText = ""
    @State private var restoreText = ""
    @State private var categoriesQuery = ""
    @State private var categoryFilter: CategoryFilter = .all
    @State private var accountDraft: AccountEditorDraft?
    @State private var assetDraft: AssetEditorDraft?
    @State private var categoryDraft: CategoryEditorDraft?
    @State private var pendingCategoryDelete: CategoryDTO?
    @State private var showingAccentPicker = false
    @State private var confirmLogout = false
    @State private var confirmErase = false
    @State private var confirmGenerate = false
    @State private var backupPayload: IdentityBackupPayload?
    @State private var securityMessage: String?
    @State private var aiBalance: String?
    @State private var aiBalanceError: String?

    public init(
        model: AppModel,
        vault: any SecretKeyVault,
        biometricGate: BiometricGate = BiometricGate(),
        onLock: @escaping () -> Void = {},
        onLoggedOut: @escaping () -> Void = {}
    ) {
        self.model = model
        self.vault = vault
        self.biometricGate = biometricGate
        self.onLock = onLock
        self.onLoggedOut = onLoggedOut
    }

    public var body: some View {
        ScrollView {
                VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.xs : PocketZapSpacing.sm) {
                    if !model.isAvailable {
                        PocketZapUnavailableBanner()
                    }
                    if let error = model.errorMessage {
                        PocketZapErrorBanner(message: error) { model.clearError() }
                    }

                    profileCard

                    settingsGroup("Preferences") {
                        settingsRow(
                            icon: "paintpalette.fill",
                            title: "Appearance",
                            subtitle: "Theme: \(theme.mode.title) · \(theme.accentHex)"
                        ) {
                            detail("Appearance") { preferencesCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "globe",
                            title: i18n.t("settings.language"),
                            subtitle: "\(i18n.language.flag) \(i18n.language.nativeLabel)"
                        ) {
                            detail(i18n.t("settings.language")) { languageQuickSwitcherCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "person.crop.circle.fill",
                            title: "Identity & security",
                            subtitle: model.authenticated ? "Signed in with Nostr" : "Guest workspace"
                        ) {
                            detail("Identity & security") {
                                accountCard
                                securityCard
                            }
                        }
                    }

                    HStack(spacing: 6) {
                        ForEach(PocketZapThemeMode.allCases) { mode in
                            let selected = theme.mode == mode
                            Button {
                                theme.mode = mode
                            } label: {
                                Text(mode.title)
                                    .font(.caption.weight(selected ? .bold : .medium))
                                    .foregroundStyle(selected ? .white : PocketZapColors.text2)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 9)
                                    .background(
                                        selected ? PocketZapColors.accent : PocketZapColors.surface2,
                                        in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(10)
                    .background(
                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .fill(PocketZapColors.surface)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                    )

                    settingsGroup("AI assistant") {
                        settingsRow(
                            icon: "sparkles",
                            title: "Credits & privacy",
                            subtitle: aiBalance.map { "\($0) credits" }
                                ?? (vault.hasStoredAISession ? "Tap to load balance" : "Open the Assistant tab to connect")
                        ) {
                            detail("AI assistant") { aiCard }
                        }
                    }

                    settingsGroup("Network") {
                        settingsRow(
                            icon: "wifi",
                            title: "Relays",
                            subtitle: "\(model.relays.count) relay\(model.relays.count == 1 ? "" : "s")"
                        ) {
                            detail("Relays") { relaysCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "dollarsign.circle.fill",
                            title: "BTC price",
                            subtitle: "Cached quotes in \(priceCurrency)"
                        ) {
                            detail("BTC price") { priceCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "arrow.triangle.2.circlepath",
                            title: "Sync",
                            subtitle: model.syncStatus?.status?.capitalized ?? "Not synced"
                        ) {
                            detail("Sync") { syncCard }
                        }
                    }

                    settingsGroup("Data") {
                        settingsRow(
                            icon: "tag.fill",
                            title: "Categories",
                            subtitle: "\(model.categories.count) labels"
                        ) {
                            detail("Categories") { categoriesCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "banknote.fill",
                            title: "Accounts",
                            subtitle: "\(model.accounts.count) account\(model.accounts.count == 1 ? "" : "s")"
                        ) {
                            detail("Accounts") { accountsCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "chart.line.uptrend.xyaxis",
                            title: "Assets",
                            subtitle: "\(model.assets.count) asset\(model.assets.count == 1 ? "" : "s")"
                        ) {
                            detail("Assets") { assetsCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "externaldrive.badge.icloud",
                            title: "Encrypted backup",
                            subtitle: "NIP-04 export and restore"
                        ) {
                            detail("Encrypted backup") { backupCard }
                        }
                    }

                    settingsGroup("About") {
                        settingsRow(
                            icon: "info.circle.fill",
                            title: "About PocketZap",
                            subtitle: "v\(appVersion) · bitOS · Source & Donate"
                        ) {
                            detail("About") {
                                SettingsAboutView(appVersion: appVersion)
                            }
                        }
                    }
                }
                .padding(PocketZapSpacing.lg)
                .frame(maxWidth: 900, alignment: .leading)
                .frame(maxWidth: .infinity)
            }
        .background(PocketZapColors.bg)
        .navigationTitle(i18n.t("settings.title"))
        .task {
            await model.bootstrap()
            await loadProfileIfNeeded()
            await loadAIBalance()
        }
        .sheet(isPresented: Binding(
            get: { generatedNsec != nil },
            set: { if !$0 { generatedNsec = nil } }
        )) {
            SecretRevealSheet(
                title: "Save your nsec",
                message: "This secret key is stored in the Keychain and shown only once. Anyone with it controls this identity. Reveal or copy it now and keep it offline.",
                secret: generatedNsec ?? ""
            ) {
                generatedNsec = nil
            }
        }
        .confirmationDialog(
            "Log out and remove key?",
            isPresented: $confirmLogout,
            titleVisibility: .visible
        ) {
            Button("Back up key first") { requestBackup() }
            Button("Remove key", role: .destructive) { logout() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This removes the signing key and nsec from this device. Your local ledger stays here, but without a backup you cannot sign in again.")
        }
        .confirmationDialog(
            "Erase all data?",
            isPresented: $confirmErase,
            titleVisibility: .visible
        ) {
            Button("Erase everything", role: .destructive) { eraseAllData() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This permanently deletes every account, transaction, journal entry, budget, recurring rule, category, cached rate, relay override, and the signing key on this device. This cannot be undone.")
        }
        .sheet(item: $backupPayload) { payload in
            IdentityBackupSheet(payload: payload) { backupPayload = nil }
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
        .sheet(isPresented: $showProfileEditor) {
            ProfileEditorSheet(
                initialName: profileName,
                initialAbout: profileAbout,
                initialPicture: profilePicture,
                initialNip05: profileNip05,
                initialLud16: profileLud16,
                onCancel: { showProfileEditor = false },
                onSave: { name, about, picture, nip05, lud16 in
                    showProfileEditor = false
                    saveProfile(
                        name: name,
                        about: about,
                        picture: picture,
                        nip05: nip05,
                        lud16: lud16
                    )
                }
            )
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
        .confirmationDialog(
            "Replace stored key?",
            isPresented: $confirmGenerate,
            titleVisibility: .visible
        ) {
            Button("Generate new key", role: .destructive) { generateAccount() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("The new key overwrites the nsec stored on this device. Without a backup of the current key you will lose access to that identity.")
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

    private var aiCard: some View {
        VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            HStack {
                VStack(alignment: .leading, spacing: 3) {
                    Text("AI credits")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                    Text(aiBalance.map { "\($0) credits" } ?? "Not connected")
                        .font(.title3.monospaced().weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                }
                Spacer()
                Button("Refresh") {
                    Task { await loadAIBalance(force: true) }
                }
                .buttonStyle(.bordered)
            }
            Text("Pay-as-you-go credits are spent only when you chat. Top up from the Assistant tab with Lightning.")
                .font(.caption)
                .foregroundStyle(PocketZapColors.text2)
            Text("Zero-retention by default: only tool aggregates and short journal snippets leave the device. Raw journal text and private keys are never sent.")
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
            if let aiBalanceError {
                Text(aiBalanceError)
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.expense)
            }
            if !model.authenticated {
                Text("Sign in with Nostr to use the assistant.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.zap)
            }
        }
        .padding(PocketZapSpacing.lg)
        .background(PocketZapColors.surface)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    @MainActor
    private func loadAIBalance(force: Bool = false) async {
        guard model.authenticated else {
            aiBalance = nil
            return
        }
        let client = AIClient(model: model, vault: vault)
        guard force || client.hasSession else { return }
        do {
            let balance = try await client.balance()
            aiBalance = balance.balanceUnits
            aiBalanceError = nil
        } catch let error as AIError where error.isPaymentRequired {
            aiBalance = "0"
            aiBalanceError = nil
        } catch {
            aiBalanceError = error.localizedDescription
        }
    }

    private var rowDivider: some View {
        Divider()
            .overlay(PocketZapColors.borderSoft)
            .padding(.leading, 60)
    }

    private var profileCard: some View {
        NavigationLink {
            detail("Identity & security") {
                accountCard
                securityCard
                dangerCard
            }
        } label: {
            HStack(spacing: PocketZapSpacing.md) {
                PocketZapProfileAvatar(
                    name: profileName.isEmpty ? (model.npub ?? model.owner) : profileName,
                    pictureURL: profilePicture,
                    size: 48
                )

                VStack(alignment: .leading, spacing: 3) {
                    Text(profileName.isEmpty
                         ? (model.authenticated ? "Signed in" : "Guest workspace")
                         : profileName)
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    Text(profileNip05.isEmpty ? shortKey(model.npub ?? model.owner) : profileNip05)
                        .font(profileNip05.isEmpty ? .caption.monospaced() : .caption)
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
                Spacer()
                PocketZapBadge(
                    model.authenticated ? "Nostr" : "Local",
                    tint: model.authenticated ? PocketZapColors.income : PocketZapColors.muted
                )
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
            }
            .padding(PocketZapSpacing.lg)
            .background(PocketZapColors.surface)
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }

    private func settingsGroup<Content: View>(
        _ title: String,
        @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(title)
                .font(.system(size: 11, weight: .bold))
                .tracking(0.8)
                .foregroundStyle(PocketZapColors.muted)
                .padding(.leading, PocketZapSpacing.sm)
                .padding(.top, PocketZapSpacing.sm)
                .padding(.bottom, 2)
            VStack(spacing: 0) { content() }
                .background(PocketZapColors.surface)
                .clipShape(RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: PocketZapRadius.card, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )
        }
    }

    private func settingsRow<Destination: View>(
        icon: String,
        title: String,
        subtitle: String,
        @ViewBuilder destination: () -> Destination
    ) -> some View {
        NavigationLink(destination: destination()) {
            HStack(spacing: PocketZapSpacing.md) {
                Image(systemName: icon)
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(theme.accent)
                    .frame(width: 32, height: 32)
                    .background(theme.accent.opacity(0.12))
                    .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(PocketZapColors.text)
                        .lineLimit(1)
                    Text(subtitle)
                        .font(.system(size: 11))
                        .foregroundStyle(PocketZapColors.muted)
                        .lineLimit(1)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(PocketZapColors.muted)
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.vertical, PocketZapSpacing.sm + 2)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func detail<Content: View>(
        _ title: String,
        @ViewBuilder content: () -> Content
    ) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.md : PocketZapSpacing.lg) {
                if !model.isAvailable {
                    PocketZapUnavailableBanner()
                }
                if let error = model.errorMessage {
                    PocketZapErrorBanner(message: error) { model.clearError() }
                }
                content()
            }
            .padding(PocketZapSpacing.lg)
            .frame(maxWidth: 900, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
        .background(PocketZapColors.bg)
        .navigationTitle(title)
        #if os(iOS)
        .navigationBarTitleDisplayMode(.inline)
        #endif
    }

    private func shortKey(_ value: String) -> String {
        guard value.count > 20 else { return value }
        return "\(value.prefix(10))…\(value.suffix(6))"
    }

    // MARK: - Account

    private var accountCard: some View {
        SettingsCard(title: "Account") {
            Button {
                showProfileEditor = true
            } label: {
                HStack(spacing: PocketZapSpacing.md) {
                    Image(systemName: "person.crop.circle.badge.pencil")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(theme.accent)
                        .frame(width: 36, height: 36)
                        .background(theme.accent.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Edit profile")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(PocketZapColors.text)
                        Text("Name, bio, picture, NIP-05 and Lightning address")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.muted)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            rowDivider

            HStack(spacing: PocketZapSpacing.md) {
                Circle()
                    .fill(theme.accent.opacity(0.14))
                    .frame(width: 48, height: 48)
                    .overlay(
                        Text(String((model.npub ?? model.owner).prefix(1)).uppercased())
                            .font(.headline.bold())
                            .foregroundStyle(theme.accent)
                    )
                    .overlay(Circle().strokeBorder(theme.accent.opacity(0.3), lineWidth: 1))

                VStack(alignment: .leading, spacing: 3) {
                    Text(model.authenticated ? "Signed in with Nostr" : "Guest workspace")
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    HStack(spacing: 6) {
                        Text(model.npub ?? (model.owner.isEmpty ? "No identity yet" : model.owner))
                            .font(.caption.monospaced())
                            .foregroundStyle(PocketZapColors.text2)
                            .lineLimit(1)
                            .truncationMode(.middle)
                            .textSelection(.enabled)
                        Button {
                            copyPublicKey()
                        } label: {
                            Image(systemName: "doc.on.doc")
                                .font(.caption)
                        }
                        .buttonStyle(.borderless)
                        .accessibilityLabel("Copy public key")
                        .disabled((model.npub ?? model.owner).isEmpty)
                    }
                }
                Spacer(minLength: 8)
                PocketZapBadge(
                    model.authenticated ? "Nostr" : "Local",
                    tint: model.authenticated ? PocketZapColors.income : PocketZapColors.muted
                )
            }

            rowDivider

            if showingImport {
                VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                    Text("Paste your nsec or hex secret key")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                    TextField("nsec1…", text: $importText)
                        .textFieldStyle(.roundedBorder)
                        .font(.system(.body, design: .monospaced))
                        .autocorrectionDisabled()
                    if vault.hasStoredNsec || vault.hasStoredRemoteSession {
                        Text("This replaces the key stored on this device. Back up the current key first.")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.zap)
                    }
                    HStack {
                        Button("Import") {
                            importAccount()
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(importText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || isWorking)
                        Button("Cancel") {
                            importText = ""
                            showingImport = false
                        }
                        .buttonStyle(.bordered)
                    }
                }
            } else {
                HStack(spacing: PocketZapSpacing.sm) {
                    Button("Import nsec") {
                        showingImport = true
                    }
                    .buttonStyle(.bordered)

                    Button("Generate account") {
                        if vault.hasStoredNsec || vault.hasStoredRemoteSession {
                            confirmGenerate = true
                        } else {
                            generateAccount()
                        }
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(isWorking)
                }
            }
        }
    }

    private func loadProfileIfNeeded() async {
        await model.refreshProfileCacheIfNeeded()
    }

    private func saveProfile(
        name: String,
        about: String,
        picture: String,
        nip05: String,
        lud16: String
    ) {
        profileName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        profileAbout = about.trimmingCharacters(in: .whitespacesAndNewlines)
        profilePicture = picture.trimmingCharacters(in: .whitespacesAndNewlines)
        profileNip05 = nip05.trimmingCharacters(in: .whitespacesAndNewlines)
        profileLud16 = lud16.trimmingCharacters(in: .whitespacesAndNewlines)
        guard model.authenticated else {
            securityMessage = "Profile saved on this device."
            return
        }
        securityMessage = "Publishing profile to Nostr…"
        let profile = ProfileMetadataDTO(
            name: profileName,
            displayName: profileName,
            about: profileAbout,
            picture: profilePicture,
            nip05: profileNip05,
            lud16: profileLud16,
            lud06: "",
            updatedAt: Int64(Date().timeIntervalSince1970 * 1000)
        )
        Task {
            let result = await model.publishProfile(profile)
            if let result, result.published > 0 {
                securityMessage = "Profile published to Nostr."
            } else {
                securityMessage = "Profile saved on this device — relays did not confirm."
            }
        }
    }

    private func copyPublicKey() {
        let value = model.npub ?? model.owner
        guard !value.isEmpty else { return }
        copySecret(value)
        securityMessage = "Public key copied."
    }

    private var dangerCard: some View {
        SettingsCard(title: "Danger zone") {
            Text(
                "Erasing removes every account, transaction, journal entry, budget, " +
                    "recurring rule, category, cached rate, relay override and the signing " +
                    "key from this device. This cannot be undone."
            )
            .font(.caption)
            .foregroundStyle(PocketZapColors.muted)

            if model.authenticated || vault.hasStoredNsec || vault.hasStoredRemoteSession {
                Button(role: .destructive) {
                    confirmLogout = true
                } label: {
                    Label(
                        "Log out and remove key",
                        systemImage: "rectangle.portrait.and.arrow.right"
                    )
                    .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .tint(PocketZapColors.expense)
            }

            Button(role: .destructive) {
                confirmErase = true
            } label: {
                Label("Erase all data", systemImage: "trash")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .tint(PocketZapColors.expense)
        }
    }

    private func importAccount() {
        let secret = importText.trimmingCharacters(in: .whitespacesAndNewlines)
        isWorking = true
        Task {
            let didSignIn = await model.signIn(secret: secret)
            if didSignIn {
                try? vault.wipeRemoteSession()
                try? vault.wipeAISession()
                try? vault.saveNsec(secret)
                importText = ""
                showingImport = false
                securityMessage = nil
            }
            isWorking = false
        }
    }

    private func generateAccount() {
        isWorking = true
        Task {
            if let info = await model.createAccount(), let nsec = info.nsec {
                try? vault.wipeRemoteSession()
                try? vault.wipeAISession()
                try? vault.saveNsec(nsec)
                generatedNsec = nsec
                securityMessage = nil
            }
            isWorking = false
        }
    }

    private func logout() {
        isWorking = true
        securityMessage = nil
        Task {
            _ = await model.logout()
            do {
                try vault.wipeNsec()
                try vault.wipeRemoteSession()
                try vault.wipeAISession()
            } catch {
                securityMessage = "The signer was cleared, but the Keychain item could not be removed: \(error.localizedDescription)"
                isWorking = false
                return
            }
            backupPayload = nil
            generatedNsec = nil
            isWorking = false
            onLoggedOut()
        }
    }

    private func eraseAllData() {
        isWorking = true
        securityMessage = nil
        Task {
            let erased = await model.eraseAllData()
            guard erased else {
                securityMessage = "Local data could not be erased. \(model.errorMessage ?? "")"
                    .trimmingCharacters(in: .whitespaces)
                isWorking = false
                return
            }
            do {
                try vault.wipeNsec()
                try vault.wipeRemoteSession()
                try vault.wipeAISession()
            } catch {
                securityMessage = "The database was erased, but the Keychain item could not be removed: \(error.localizedDescription)"
                isWorking = false
                return
            }
            backupPayload = nil
            generatedNsec = nil
            importText = ""
            backupText = ""
            restoreText = ""
            isWorking = false
            onLoggedOut()
        }
    }

    private func requestBackup() {
        guard vault.hasStoredNsec else {
            securityMessage = "No stored key found on this device."
            return
        }
        guard biometricGate.isAvailable else {
            securityMessage = "Set a device passcode to back up your key."
            return
        }
        isWorking = true
        securityMessage = nil
        Task {
            let allowed = await biometricGate.authenticate(
                reason: "Authenticate to back up your PocketZap secret key"
            )
            guard allowed else {
                securityMessage = "Authentication failed. The key was not revealed."
                isWorking = false
                return
            }
            do {
                if let nsec = try vault.loadNsec(), !nsec.isEmpty {
                    backupPayload = IdentityBackupPayload(nsec: nsec, npub: model.npub ?? model.owner)
                } else {
                    securityMessage = "No stored key found on this device."
                }
            } catch {
                securityMessage = error.localizedDescription
            }
            isWorking = false
        }
    }

    private func copySecret(_ value: String) {
        #if os(iOS)
        UIPasteboard.general.string = value
        #elseif os(macOS)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(value, forType: .string)
        #endif
    }

    // MARK: - Security

    private var securityCard: some View {
        SettingsCard(title: "Security") {
            Toggle(isOn: $requireUnlock) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Require unlock")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(requireUnlock
                         ? "Face ID, Touch ID or device passcode is required at launch."
                         : "PocketZap opens directly while the device is unlocked.")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
            }
            .tint(theme.accent)
            .disabled(!vault.hasStoredNsec && !vault.hasStoredRemoteSession)

            HStack {
                Label(
                    biometricGate.isAvailable ? "Device authentication ready" : "Device authentication unavailable",
                    systemImage: biometricGate.isAvailable ? "faceid" : "lock.slash"
                )
                .font(.caption)
                .foregroundStyle(PocketZapColors.text2)
                Spacer()
                PocketZapBadge(
                    vault.hasStoredRemoteSession ? "Remote signer" : (vault.hasStoredNsec ? "Key stored" : "No key"),
                    tint: (vault.hasStoredNsec || vault.hasStoredRemoteSession) ? PocketZapColors.income : PocketZapColors.muted
                )
            }

            Text(vault.hasStoredRemoteSession
                 ? "This identity is managed by a NIP-46 remote signer. PocketZap never has the nsec; it only receives signatures. Back up the key inside your signer app."
                 : "Your nsec is stored in the iOS Keychain and never leaves this device. PocketZap checks Face ID, Touch ID or your passcode before loading the signing key.")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)

            Button {
                requestBackup()
            } label: {
                Label("Back up secret key", systemImage: "key.viewfinder")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .disabled(!vault.hasStoredNsec || vault.hasStoredRemoteSession || !biometricGate.isAvailable || isWorking)

            if !vault.hasStoredNsec && !vault.hasStoredRemoteSession {
                Text("Import or generate a key to enable app unlock and key backup.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            } else if !biometricGate.isAvailable {
                Text("Set a device passcode to enable key backup.")
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.zap)
            }

            if requireUnlock {
                Button {
                    onLock()
                } label: {
                    Label("Lock now", systemImage: "lock")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
            }

            if let securityMessage {
                Text(securityMessage)
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.expense)
            }
        }
    }

    // MARK: - Relays

    private var relaysCard: some View {
        SettingsCard(title: "Nostr relays") {
            if model.relays.isEmpty {
                Text("No relays configured.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
            ForEach(model.relays, id: \.self) { relay in
                HStack {
                    Circle()
                        .fill(statusColor(relay))
                        .frame(width: 8, height: 8)
                    Text(relay)
                        .font(.caption.monospaced())
                        .foregroundStyle(PocketZapColors.text2)
                        .lineLimit(1)
                    Spacer()
                    if let probe = model.relayProbes.first(where: { $0.url == relay }), !probe.connected, !probe.error.isEmpty {
                        Text(probe.error)
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.expense)
                            .lineLimit(1)
                    }
                    Button {
                        removeRelay(relay)
                    } label: {
                        Image(systemName: "minus.circle")
                            .foregroundStyle(PocketZapColors.expense)
                    }
                    .buttonStyle(.plain)
                }
            }
            HStack(spacing: PocketZapSpacing.sm) {
                TextField("wss://relay.example", text: $newRelay)
                    .textFieldStyle(.roundedBorder)
                Button("Add") {
                    addRelay()
                }
                .buttonStyle(.bordered)
                .disabled(newRelay.trimmingCharacters(in: .whitespaces).isEmpty || isWorking)
                Button("Probe") {
                    Task {
                        _ = await model.probeRelays()
                    }
                }
                .buttonStyle(.bordered)
            }
        }
    }

    private func statusColor(_ relay: String) -> Color {
        guard let probe = model.relayProbes.first(where: { $0.url == relay }) else {
            return PocketZapColors.muted
        }
        return probe.connected ? PocketZapColors.income : PocketZapColors.expense
    }

    private func addRelay() {
        let url = newRelay.trimmingCharacters(in: .whitespaces)
        guard !url.isEmpty else { return }
        Task {
            if await model.addRelay(url: url) {
                newRelay = ""
            }
        }
    }

    private func removeRelay(_ url: String) {
        Task { _ = await model.removeRelay(url: url) }
    }

    // MARK: - Price

    private var priceCard: some View {
        SettingsCard(title: "BTC price") {
            HStack {
                Text("Market rate")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text)
                Spacer()
                PocketZapBadge(
                    rateSource == "manual" ? "Manual" : "Auto",
                    tint: rateSource == "manual" ? PocketZapColors.zap : PocketZapColors.income
                )
            }

            Picker("Currency", selection: $priceCurrency) {
                ForEach(priceCurrencies, id: \.self) { code in
                    Text(code).tag(code)
                }
            }
            .pickerStyle(.menu)

            Toggle(isOn: $showFiat) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Show fiat values")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(showFiat
                         ? "Compare sats with \(priceCurrency) where the app shows money."
                         : "Show sats only.")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
            }
            .tint(theme.accent)

            Picker("Rate source", selection: $rateSource) {
                Text("Auto").tag("auto")
                Text("Manual").tag("manual")
            }
            .pickerStyle(.segmented)

            if rateSource == "manual" {
                TextField("Manual rate — 1 BTC in \(priceCurrency)", value: $manualRate, format: .number)
                    .textFieldStyle(.roundedBorder)
                    #if os(iOS)
                    .keyboardType(.decimalPad)
                    #endif
            }

            HStack {
                Text(rateSource == "manual" ? "Manual rate" : "Cached rate")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                Spacer()
                Text(effectiveRate > 0
                     ? "1 BTC = \(PocketZapFormat.fiat(effectiveRate, code: priceCurrency))"
                     : "Not fetched")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(effectiveRate > 0 ? PocketZapColors.text : PocketZapColors.muted)
            }

            ForEach(model.prices) { quote in
                HStack {
                    Text("BTC/\(quote.currency)")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.text2)
                    Spacer()
                    Text(PocketZapFormat.fiat(quote.btcRate, code: quote.currency))
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(PocketZapColors.text)
                }
            }

            Button("Refresh BTC price") {
                isWorking = true
                Task {
                    _ = await model.refreshRate(currency: priceCurrency)
                    isWorking = false
                }
            }
            .buttonStyle(.bordered)
            .disabled(isWorking)

            Divider().overlay(PocketZapColors.borderSoft)
            Text("Manual conversion")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
            HStack(spacing: PocketZapSpacing.sm) {
                TextField("sats", text: $satsText)
                    .textFieldStyle(.roundedBorder)
                Button("→ fiat") {
                    convertSats()
                }
                .buttonStyle(.bordered)
                TextField("fiat", text: $fiatText)
                    .textFieldStyle(.roundedBorder)
                Button("→ sats") {
                    convertFiat()
                }
                .buttonStyle(.bordered)
            }
            if !conversionResult.isEmpty {
                Text(conversionResult)
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(PocketZapColors.accent)
            }
        }
    }

    private var effectiveRate: Double {
        if rateSource == "manual" && manualRate > 0 { return manualRate }
        return model.prices.first(where: { $0.currency.uppercased() == priceCurrency.uppercased() })?.btcRate
            ?? model.prices.first?.btcRate
            ?? 0
    }

    private func convertSats() {
        guard effectiveRate > 0, let sats = Double(satsText) else { return }
        Task {
            if let value = await model.satsToFiat(sats: Int64(sats), rate: effectiveRate) {
                conversionResult = "\(Int64(sats)) sats = \(PocketZapFormat.fiat(value, code: priceCurrency))"
            }
        }
    }

    private func convertFiat() {
        guard effectiveRate > 0, let fiat = Double(fiatText) else { return }
        Task {
            if let sats = await model.fiatToSats(fiat: fiat, rate: effectiveRate) {
                conversionResult = "\(PocketZapFormat.fiat(fiat, code: priceCurrency)) = \(sats) sats"
            }
        }
    }

    private var appVersion: String {
        (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? "1.0.0"
    }

    private var languageQuickSwitcherCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Label(i18n.t("settings.language"), systemImage: "globe")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.text2)
                Spacer()
                Text(i18n.language.nativeLabel)
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(PocketZapColors.accent)
            }
            HStack(spacing: 6) {
                ForEach(PocketZapLanguage.allCases) { lang in
                    let selected = i18n.language == lang
                    Button {
                        withAnimation(.easeOut(duration: 0.18)) {
                            i18n.language = lang
                        }
                        #if os(iOS)
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        #endif
                    } label: {
                        HStack(spacing: 4) {
                            Text(lang.flag)
                                .font(.caption)
                            Text(lang.nativeLabel)
                                .font(.caption.weight(selected ? .bold : .medium))
                                .lineLimit(1)
                        }
                        .foregroundStyle(selected ? .white : PocketZapColors.text2)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(
                            selected ? PocketZapColors.accent : PocketZapColors.surface2,
                            in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(10)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(PocketZapColors.surface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
        )
    }

    // MARK: - Sync

    private var syncCard: some View {
        SettingsCard(title: "Sync") {
            let status = model.syncStatus
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text((status?.status ?? "unknown").capitalized)
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    Text("Pending \(status?.pending ?? 0) · last sync \(PocketZapFormat.relative(ms: status?.lastSyncedAt ?? 0))")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer()
                PocketZapBadge(status?.online == true ? "Online" : "Offline", tint: status?.online == true ? PocketZapColors.income : PocketZapColors.muted)
            }
            if let error = status?.error, !error.isEmpty {
                Text(error)
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.expense)
            }
            HStack(spacing: PocketZapSpacing.sm) {
                Button("Flush") {
                    runSync { await model.flush() }
                }
                .buttonStyle(.bordered)
                Button("Pull") {
                    runSync { await model.pull() }
                }
                .buttonStyle(.bordered)
                Button("Pull zaps") {
                    runSync { await model.pullZaps() }
                }
                .buttonStyle(.bordered)
                Button("Retry now") {
                    runSync { await model.retrySync() }
                }
                .buttonStyle(.bordered)
            }
            .disabled(isWorking)
        }
    }

    private func runSync(_ operation: @escaping () async -> Bool) {
        isWorking = true
        Task {
            _ = await operation()
            isWorking = false
        }
    }

    // MARK: - Categories

    private var accountsCard: some View {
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

    private var assetsCard: some View {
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

    private func saveAccount(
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

    private func saveAsset(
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

    private var categoriesCard: some View {
        SettingsCard(title: "Categories") {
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

    private var backupCard: some View {
        SettingsCard(title: "Encrypted backup") {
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

    private var preferencesCard: some View {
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

private struct CustomAccentSheet: View {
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

private struct CategoryEditorSheet: View {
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

private struct ProfileEditorSheet: View {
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

private struct AccountEditorSheet: View {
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

private struct AssetEditorSheet: View {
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

private struct SettingsCard<Content: View>: View {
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


private struct IdentityBackupPayload: Identifiable {
    let id = UUID()
    let nsec: String
    let npub: String
}

private struct IdentityBackupSheet: View {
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
