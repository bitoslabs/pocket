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



public struct SettingsView: View {
    @EnvironmentObject var theme: PocketZapThemeStore
    @EnvironmentObject var i18n: PocketZapLocalizationStore
    @Environment(\.pocketZapCompact) var compact

    let model: AppModel
    let vault: any SecretKeyVault
    let biometricGate: BiometricGate
    let onLock: () -> Void
    let onLoggedOut: () -> Void

    @AppStorage("pocketzap.requireUnlock") var requireUnlock = true
    @AppStorage("pocketzap.priceCurrency") var priceCurrency = "USD"
    @AppStorage("pocketzap.showFiat") var showFiat = true
    @AppStorage("pocketzap.rateSource") var rateSource = "auto"
    @AppStorage("pocketzap.manualRate") var manualRate = 0.0
    @AppStorage("pocketzap.profileName") var profileName = ""
    @AppStorage("pocketzap.profileAbout") var profileAbout = ""
    @AppStorage("pocketzap.profilePicture") var profilePicture = ""
    @AppStorage("pocketzap.profileNip05") var profileNip05 = ""
    @AppStorage("pocketzap.profileLud16") var profileLud16 = ""
    @State var showProfileEditor = false
    @State var importText = ""
    @State var showingImport = false
    @State var generatedNsec: String?
    @State var newRelay = ""
    @State var satsText = ""
    @State var fiatText = ""
    @State var conversionResult = ""
    @State var isWorking = false
    @State var backupText = ""
    @State var restoreText = ""
    @State var categoriesQuery = ""
    @State var categoryFilter: CategoryFilter = .all
    @State var accountDraft: AccountEditorDraft?
    @State var assetDraft: AssetEditorDraft?
    @State var categoryDraft: CategoryEditorDraft?
    @State var pendingCategoryDelete: CategoryDTO?
    @State var showingAccentPicker = false
    @State var confirmLogout = false
    @State var confirmErase = false
    @State var confirmGenerate = false
    @State var backupPayload: IdentityBackupPayload?
    @State var securityMessage: String?
    @State var aiBalance: String?
    @State var aiBalanceError: String?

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
                            title: i18n.t("profile.appearance"),
                            subtitle: "Theme: \(theme.mode.title) · \(theme.accentHex)"
                        ) {
                            detail(i18n.t("profile.appearance")) { preferencesCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "globe",
                            title: i18n.t("profile.language"),
                            subtitle: "\(i18n.language.flag) \(i18n.language.nativeLabel)"
                        ) {
                            LanguagePickerDetailView { lang in
                                Task { await model.saveSyncedPreferences(appLang: lang.rawValue) }
                            }
                        }
                        rowDivider
                        settingsRow(
                            icon: "person.crop.circle.fill",
                            title: "\(i18n.t("profile.account")) & \(i18n.t("profile.security"))",
                            subtitle: model.authenticated ? i18n.t("profile.signedInNostr") : "Guest workspace"
                        ) {
                            detail("\(i18n.t("profile.account")) & \(i18n.t("profile.security"))") {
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

                    settingsGroup(i18n.t("nav.assistant")) {
                        settingsRow(
                            icon: "sparkles",
                            title: "Credits & privacy",
                            subtitle: aiBalance.map { "\($0) credits" }
                                ?? (vault.hasStoredAISession ? "Tap to load balance" : "Open the Assistant tab to connect")
                        ) {
                            detail(i18n.t("nav.assistant")) { aiCard }
                        }
                    }

                    settingsGroup("Network") {
                        settingsRow(
                            icon: "wifi",
                            title: i18n.t("profile.relays"),
                            subtitle: "\(model.relays.count) relay\(model.relays.count == 1 ? "" : "s")"
                        ) {
                            detail(i18n.t("profile.relays")) { relaysCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "dollarsign.circle.fill",
                            title: i18n.t("profile.moneyRate"),
                            subtitle: "Cached quotes in \(priceCurrency)"
                        ) {
                            detail(i18n.t("profile.moneyRate")) { priceCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "arrow.triangle.2.circlepath",
                            title: i18n.t("profile.sync"),
                            subtitle: model.syncStatus?.status?.capitalized ?? "Not synced"
                        ) {
                            detail(i18n.t("profile.sync")) { syncCard }
                        }
                    }

                    settingsGroup(i18n.t("profile.data")) {
                        settingsRow(
                            icon: "tag.fill",
                            title: i18n.t("profile.categories"),
                            subtitle: "\(model.categories.count) labels"
                        ) {
                            detail(i18n.t("profile.categories")) { categoriesCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "banknote.fill",
                            title: i18n.t("profile.accounts"),
                            subtitle: "\(model.accounts.count) account\(model.accounts.count == 1 ? "" : "s")"
                        ) {
                            detail(i18n.t("profile.accounts")) { accountsCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "chart.line.uptrend.xyaxis",
                            title: i18n.t("profile.assets"),
                            subtitle: "\(model.assets.count) asset\(model.assets.count == 1 ? "" : "s")"
                        ) {
                            detail(i18n.t("profile.assets")) { assetsCard }
                        }
                        rowDivider
                        settingsRow(
                            icon: "externaldrive.badge.icloud",
                            title: i18n.t("profile.export"),
                            subtitle: "NIP-04 export and restore"
                        ) {
                            detail(i18n.t("profile.export")) { backupCard }
                        }
                    }

                    settingsGroup(i18n.t("nav.about")) {
                        settingsRow(
                            icon: "info.circle.fill",
                            title: i18n.t("profile.aboutApp"),
                            subtitle: "v\(appVersion) · bitOS · Source & Donate"
                        ) {
                            detail(i18n.t("nav.about")) {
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
        .navigationTitle(i18n.t("profile.title"))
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

    var rowDivider: some View {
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

    func settingsGroup<Content: View>(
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
        SettingsCard(title: i18n.t("profile.account")) {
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
        SettingsCard(title: i18n.t("profile.security")) {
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
        SettingsCard(title: i18n.t("profile.relays")) {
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
        SettingsCard(title: i18n.t("profile.moneyRate")) {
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

    // MARK: - Sync

    private var syncCard: some View {
        SettingsCard(title: i18n.t("profile.sync")) {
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

}
