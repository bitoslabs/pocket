import SwiftUI
import DesignSystem
import CoreUI
import RustBridge
import AppSecurity

public struct SettingsView: View {
    @EnvironmentObject private var theme: PocketZapThemeStore
    @Environment(\.pocketZapCompact) private var compact

    private let model: AppModel
    private let vault: any SecretKeyVault
    private let biometricGate: BiometricGate
    private let onLock: () -> Void

    @State private var importText = ""
    @State private var showingImport = false
    @State private var generatedNsec: String?
    @State private var newRelay = ""
    @State private var priceCurrency = "USD"
    @State private var satsText = ""
    @State private var fiatText = ""
    @State private var conversionResult = ""
    @State private var isWorking = false
    @State private var backupText = ""
    @State private var restoreText = ""
    @State private var newCategoryName = ""
    @State private var newCategoryIcon = "🏷️"
    @State private var newCategoryColor = "#8C8C8C"
    @State private var newCategoryType = CategoryType.expense
    @State private var pendingCategoryDelete: CategoryDTO?
    @State private var accentDraft = ""

    public init(
        model: AppModel,
        vault: any SecretKeyVault,
        biometricGate: BiometricGate = BiometricGate(),
        onLock: @escaping () -> Void = {}
    ) {
        self.model = model
        self.vault = vault
        self.biometricGate = biometricGate
        self.onLock = onLock
    }

    public var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.md : PocketZapSpacing.base) {
                Text("Settings")
                    .font(.largeTitle.bold())
                    .foregroundStyle(PocketZapColors.text)

                if !model.isAvailable {
                    PocketZapUnavailableBanner()
                }
                if let error = model.errorMessage {
                    PocketZapErrorBanner(message: error) { model.clearError() }
                }

                accountCard
                securityCard
                relaysCard
                categoriesCard
                priceCard
                syncCard
                backupCard
                preferencesCard
            }
            .padding(PocketZapSpacing.base)
            .frame(maxWidth: 900, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
        .background(PocketZapColors.bg)
        .task { await model.bootstrap() }
        .onAppear { accentDraft = theme.accentHex }
        .alert("Save your nsec", isPresented: Binding(
            get: { generatedNsec != nil },
            set: { if !$0 { generatedNsec = nil } }
        )) {
            Button("I saved it") {
                generatedNsec = nil
            }
        } message: {
            Text("This secret key is shown once and is stored in the Keychain. \(generatedNsec ?? "")")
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

    // MARK: - Account

    private var accountCard: some View {
        SettingsCard(title: "Account") {
            HStack {
                VStack(alignment: .leading, spacing: 3) {
                    Text(model.authenticated ? "Signed in" : "Guest workspace")
                        .font(.headline)
                        .foregroundStyle(PocketZapColors.text)
                    Text(model.npub ?? model.owner)
                        .font(.caption.monospaced())
                        .foregroundStyle(PocketZapColors.text2)
                        .textSelection(.enabled)
                }
                Spacer()
                PocketZapBadge(model.authenticated ? "Nostr" : "Local", tint: model.authenticated ? PocketZapColors.income : PocketZapColors.muted)
            }

            if showingImport {
                VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                    Text("Paste your nsec or hex secret key")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                    TextField("nsec1…", text: $importText)
                        .textFieldStyle(.roundedBorder)
                        .font(.system(.body, design: .monospaced))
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
                        generateAccount()
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(isWorking)

                    if model.authenticated {
                        Button("Log out", role: .destructive) {
                            logout()
                        }
                        .buttonStyle(.bordered)
                    }
                }
            }
        }
    }

    private func importAccount() {
        let secret = importText.trimmingCharacters(in: .whitespacesAndNewlines)
        isWorking = true
        Task {
            let didSignIn = await model.signIn(secret: secret)
            if didSignIn {
                try? vault.saveNsec(secret)
                importText = ""
                showingImport = false
            }
            isWorking = false
        }
    }

    private func generateAccount() {
        isWorking = true
        Task {
            if let info = await model.createAccount(), let nsec = info.nsec {
                try? vault.saveNsec(nsec)
                generatedNsec = nsec
            }
            isWorking = false
        }
    }

    private func logout() {
        isWorking = true
        Task {
            _ = await model.logout()
            try? vault.wipeNsec()
            isWorking = false
        }
    }

    // MARK: - Security

    private var securityCard: some View {
        SettingsCard(title: "Security") {
            HStack {
                Label(biometricGate.isAvailable ? biometricGate.biometryLabel : "Biometrics unavailable", systemImage: biometricGate.isAvailable ? "faceid" : "lock.slash")
                    .foregroundStyle(PocketZapColors.text2)
                Spacer()
                PocketZapBadge(vault.hasStoredNsec ? "Key stored" : "No key", tint: vault.hasStoredNsec ? PocketZapColors.income : PocketZapColors.muted)
            }
            Text("The signing key lives in the Keychain (`kSecAttrAccessibleWhenUnlockedThisDeviceOnly`, service `space.bitos.pocketzap`) and is gated by Face ID / Touch ID before use.")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
            Button {
                onLock()
            } label: {
                Label("Lock now", systemImage: "lock")
            }
            .buttonStyle(.bordered)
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
            HStack(spacing: PocketZapSpacing.sm) {
                Picker("Currency", selection: $priceCurrency) {
                    ForEach(["USD", "THB", "LAK", "EUR", "JPY"], id: \.self) { code in
                        Text(code).tag(code)
                    }
                }
                .fixedSize()
                Button("Refresh") {
                    isWorking = true
                    Task {
                        _ = await model.refreshRate(currency: priceCurrency)
                        isWorking = false
                    }
                }
                .buttonStyle(.bordered)
                .disabled(isWorking)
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

    private var currentRate: Double? {
        model.prices.first(where: { $0.currency.uppercased() == priceCurrency.uppercased() })?.btcRate
            ?? model.prices.first?.btcRate
    }

    private func convertSats() {
        guard let rate = currentRate, let sats = Double(satsText) else { return }
        Task {
            if let value = await model.satsToFiat(sats: Int64(sats), rate: rate) {
                conversionResult = "\(Int64(sats)) sats = \(PocketZapFormat.fiat(value, code: priceCurrency))"
            }
        }
    }

    private func convertFiat() {
        guard let rate = currentRate, let fiat = Double(fiatText) else { return }
        Task {
            if let sats = await model.fiatToSats(fiat: fiat, rate: rate) {
                conversionResult = "\(PocketZapFormat.fiat(fiat, code: priceCurrency)) = \(sats) sats"
            }
        }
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

    private var categoriesCard: some View {
        SettingsCard(title: "Categories") {
            Text("Built-in categories are read-only. Custom categories sync with your account.")
                .font(.caption)
                .foregroundStyle(PocketZapColors.muted)
            ForEach(model.categories.sorted { $0.name < $1.name }) { category in
                HStack(spacing: PocketZapSpacing.sm) {
                    Text(category.icon)
                    Text(category.name)
                        .foregroundStyle(PocketZapColors.text)
                    Text(category.type.uppercased())
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                    Spacer()
                    if category.isCustom {
                        Button(role: .destructive) {
                            pendingCategoryDelete = category
                        } label: {
                            Image(systemName: "trash")
                        }
                        .buttonStyle(.borderless)
                    } else {
                        Text("built-in")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                }
            }
            Divider()
            HStack(spacing: PocketZapSpacing.sm) {
                TextField("🏷️", text: $newCategoryIcon)
                    .frame(width: 44)
                TextField("Name", text: $newCategoryName)
                Picker("Type", selection: $newCategoryType) {
                    ForEach(CategoryType.allCases) { type in
                        Text(type.title).tag(type)
                    }
                }
                .labelsHidden()
                .frame(width: 110)
                TextField("#8C8C8C", text: $newCategoryColor)
                    .frame(width: 96)
                Button("Add") {
                    let trimmed = newCategoryName.trimmingCharacters(in: .whitespacesAndNewlines)
                    let entry = CategoryDTO(
                        name: trimmed,
                        icon: newCategoryIcon,
                        color: newCategoryColor,
                        type: newCategoryType.rawValue,
                        isCustom: true
                    )
                    Task {
                        if await model.saveCategory(entry) {
                            newCategoryName = ""
                        }
                    }
                }
                .buttonStyle(.bordered)
                .disabled(
                    newCategoryName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                        || !model.authenticated
                )
            }
            if !model.authenticated {
                Text("Sign in to create custom categories.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            }
        }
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
        SettingsCard(title: "Appearance") {
            Text("Theme")
                .font(.caption.weight(.semibold))
                .foregroundStyle(PocketZapColors.muted)

            HStack(spacing: PocketZapSpacing.xs) {
                ForEach(PocketZapThemeMode.allCases) { mode in
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) { theme.mode = mode }
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: mode.systemImage)
                                .font(.system(size: 12, weight: .semibold))
                            Text(mode.title)
                                .font(.caption.weight(.semibold))
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .foregroundStyle(theme.mode == mode ? theme.accent : PocketZapColors.text2)
                        .background(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(theme.mode == mode ? theme.accent.opacity(0.14) : PocketZapColors.surface2)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .strokeBorder(
                                    theme.mode == mode ? theme.accent.opacity(0.45) : PocketZapColors.borderSoft,
                                    lineWidth: 1
                                )
                        )
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(theme.mode == mode ? .isSelected : [])
                }
            }

            HStack {
                Text("Accent")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
                Spacer()
                Text(theme.accentHex)
                    .font(.caption2.monospaced())
                    .foregroundStyle(theme.accent)
            }
            .padding(.top, PocketZapSpacing.xs)

            LazyVGrid(
                columns: [GridItem(.adaptive(minimum: 30, maximum: 34), spacing: PocketZapSpacing.sm)],
                alignment: .leading,
                spacing: PocketZapSpacing.sm
            ) {
                ForEach(PocketZapAccents.presets) { preset in
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) { theme.accentHex = preset.hex }
                    } label: {
                        Circle()
                            .fill(Color(hex: preset.hex) ?? theme.accent)
                            .frame(width: 28, height: 28)
                            .overlay(
                                Circle().strokeBorder(
                                    theme.accentHex.caseInsensitiveCompare(preset.hex) == .orderedSame
                                        ? PocketZapColors.text
                                        : Color.white.opacity(0.22),
                                    lineWidth: 2
                                )
                            )
                            .scaleEffect(
                                theme.accentHex.caseInsensitiveCompare(preset.hex) == .orderedSame ? 1.12 : 1
                            )
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(preset.name)
                    .accessibilityAddTraits(
                        theme.accentHex.caseInsensitiveCompare(preset.hex) == .orderedSame ? .isSelected : []
                    )
                }
            }

            HStack(spacing: PocketZapSpacing.sm) {
                TextField("#RRGGBB", text: $accentDraft)
                    .textFieldStyle(.plain)
                    .font(.caption.monospaced())
                    .autocorrectionDisabled()
                    #if os(iOS)
                    .textInputAutocapitalization(.characters)
                    #endif
                    .padding(.horizontal, PocketZapSpacing.sm)
                    .padding(.vertical, 7)
                    .background(
                        RoundedRectangle(cornerRadius: 9, style: .continuous)
                            .fill(PocketZapColors.surface2)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 9, style: .continuous)
                            .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                    )
                Button("Apply") {
                    if let color = Color(hex: accentDraft) {
                        theme.accentHex = color.pocketZapHex ?? accentDraft.uppercased()
                    }
                }
                .font(.caption.weight(.semibold))
                .buttonStyle(.bordered)
                .tint(theme.accent)
            }

            HStack {
                Text("Font")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.muted)
                Spacer()
                Text(theme.font.title)
                    .font(.caption2)
                    .foregroundStyle(theme.accent)
            }
            .padding(.top, PocketZapSpacing.xs)

            HStack(spacing: PocketZapSpacing.xs) {
                ForEach(PocketZapFontStyle.allCases) { style in
                    Button {
                        theme.font = style
                    } label: {
                        Text(style.title)
                            .font(.caption2.weight(.semibold))
                            .fontDesign(style.design)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 9)
                            .foregroundStyle(theme.font == style ? theme.accent : PocketZapColors.text2)
                            .background(
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .fill(theme.font == style ? theme.accent.opacity(0.14) : PocketZapColors.surface2)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .strokeBorder(
                                        theme.font == style ? theme.accent.opacity(0.45) : PocketZapColors.borderSoft,
                                        lineWidth: 1
                                    )
                            )
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(theme.font == style ? .isSelected : [])
                }
            }

            Toggle(
                isOn: Binding(
                    get: { theme.compact },
                    set: { theme.compact = $0 }
                )
            ) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Compact mode")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.text)
                    Text("Tighter cards, rows, and spacing")
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.muted)
                }
            }
            .tint(theme.accent)
            .padding(.top, PocketZapSpacing.xs)

            Text("Locale: \(Locale.current.identifier)")
                .font(.caption2)
                .foregroundStyle(PocketZapColors.muted)
        }
    }
}

private struct SettingsCard<Content: View>: View {
    let title: String
    @ViewBuilder let content: Content
    @Environment(\.pocketZapCompact) private var compact

    init(title: String, @ViewBuilder content: () -> Content) {
        self.title = title
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.xs : PocketZapSpacing.sm) {
            Text(title)
                .font(.headline)
                .foregroundStyle(PocketZapColors.text)
            content
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pocketZapCard(padding: compact ? 14 : 18)
    }
}
