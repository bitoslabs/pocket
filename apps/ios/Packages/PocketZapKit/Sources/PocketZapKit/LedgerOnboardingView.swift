import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

internal enum LedgerOnboardingPrefs {
    private static func key(for owner: String) -> String {
        let clean = owner.trimmingCharacters(in: .whitespacesAndNewlines)
        return "pocketzap.onboardingDone.\(clean.isEmpty ? "guest" : clean)"
    }

    static func isCompleted(for owner: String) -> Bool {
        UserDefaults.standard.bool(forKey: key(for: owner))
    }

    static func markCompleted(for owner: String) {
        UserDefaults.standard.set(true, forKey: key(for: owner))
    }
}

private struct CurrencyTemplate: Identifiable, Hashable {
    let code: String
    let badge: String
    let label: String
    let defaultName: String
    let isCrypto: Bool

    var id: String { code }
}

private struct QuickBundle: Identifiable {
    let id: String
    let label: String
    let codes: [String]
}

private struct AccountDraft: Identifiable {
    let code: String
    let badge: String
    var name: String
    var openingBalance: String = ""

    var id: String { code }
}

private let currencyTemplates: [CurrencyTemplate] = [
    CurrencyTemplate(code: "SATS", badge: "⚡", label: "Sats", defaultName: "Lightning Sats", isCrypto: true),
    CurrencyTemplate(code: "LAK", badge: "🇱🇦", label: "Lao Kip", defaultName: "Kip Cash", isCrypto: false),
    CurrencyTemplate(code: "THB", badge: "🇹🇭", label: "Thai Baht", defaultName: "Baht Cash", isCrypto: false),
    CurrencyTemplate(code: "USD", badge: "🇺🇸", label: "US Dollar", defaultName: "USD Cash", isCrypto: false),
    CurrencyTemplate(code: "BTC", badge: "₿", label: "Bitcoin", defaultName: "Bitcoin Vault", isCrypto: true),
    CurrencyTemplate(code: "EUR", badge: "🇪🇺", label: "Euro", defaultName: "Euro Cash", isCrypto: false),
    CurrencyTemplate(code: "VND", badge: "🇻🇳", label: "VN Dong", defaultName: "VND Cash", isCrypto: false),
    CurrencyTemplate(code: "JPY", badge: "🇯🇵", label: "JP Yen", defaultName: "Yen Cash", isCrypto: false),
    CurrencyTemplate(code: "SGD", badge: "🇸🇬", label: "SG Dollar", defaultName: "SGD Cash", isCrypto: false),
]

private let quickBundles: [QuickBundle] = [
    QuickBundle(id: "sats_lak", label: "⚡ Sats + 🇱🇦 Kip", codes: ["SATS", "LAK"]),
    QuickBundle(id: "sats_thb", label: "⚡ Sats + 🇹🇭 Baht", codes: ["SATS", "THB"]),
    QuickBundle(id: "sats_usd", label: "⚡ Sats + 🇺🇸 USD", codes: ["SATS", "USD"]),
    QuickBundle(id: "sats_only", label: "⚡ Sats only", codes: ["SATS"]),
]

@MainActor
internal struct LedgerOnboardingView: View {
    let model: AppModel
    let owner: String
    let onFinish: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @AppStorage("pocketzap.priceCurrency") private var priceCurrency = "USD"

    @State private var step = 0
    @State private var stepDirection: CGFloat = 1
    @State private var selectedCodes: [String] = ["SATS", "LAK"]
    @State private var drafts: [AccountDraft] = [
        AccountDraft(code: "SATS", badge: "⚡", name: "Lightning Sats"),
        AccountDraft(code: "LAK", badge: "🇱🇦", name: "Kip Cash"),
    ]
    @State private var defaultCode = "SATS"
    @State private var saving = false
    @State private var localError: String?
    @State private var createdAccounts: [LedgerAccountDTO] = []

    private var primaryFiat: String? {
        selectedCodes.first { code in
            currencyTemplates.first(where: { $0.code == code })?.isCrypto == false
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar

            if let localError {
                PocketZapErrorBanner(message: localError) { self.localError = nil }
                    .padding(.horizontal, PocketZapSpacing.lg)
                    .padding(.bottom, 8)
            }

            ZStack {
                switch step {
                case 0:
                    stepPickCurrencies
                        .transition(stepTransition)
                case 1:
                    stepPersonalizeAccounts
                        .transition(stepTransition)
                default:
                    stepReadySummary
                        .transition(stepTransition)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .clipped()

            footerBar
        }
        .background(PocketZapColors.bg.ignoresSafeArea())
        #if os(macOS)
        .frame(minWidth: 480, minHeight: 580)
        #endif
    }

    private var stepTransition: AnyTransition {
        if reduceMotion { return .opacity }
        return .asymmetric(
            insertion: .offset(x: stepDirection * 28).combined(with: .opacity),
            removal: .offset(x: -stepDirection * 18).combined(with: .opacity)
        )
    }

    private func goToStep(_ next: Int) {
        stepDirection = next >= step ? 1 : -1
        withAnimation(reduceMotion ? .easeOut(duration: 0.16) : .spring(response: 0.30, dampingFraction: 0.88)) {
            step = next
        }
    }

    private var topBar: some View {
        HStack(spacing: 12) {
            HStack(spacing: 6) {
                ForEach(0..<3, id: \.self) { idx in
                    Capsule(style: .continuous)
                        .fill(idx <= step ? PocketZapColors.accent : PocketZapColors.surface2)
                        .frame(height: 5)
                        .animation(.easeOut(duration: 0.2), value: step)
                }
            }

            if step < 2 {
                Button("Skip") {
                    LedgerOnboardingPrefs.markCompleted(for: owner)
                    onFinish()
                }
                .font(.subheadline.weight(.medium))
                .foregroundStyle(PocketZapColors.muted)
                .buttonStyle(.plain)
                .disabled(saving)
            }
        }
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.vertical, 14)
    }

    // MARK: - Step 1

    private var stepPickCurrencies: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                VStack(alignment: .leading, spacing: 6) {
                    Image(systemName: "bolt.fill")
                        .font(.system(size: 22, weight: .bold))
                        .foregroundStyle(PocketZapColors.accent)
                        .frame(width: 46, height: 46)
                        .background(
                            PocketZapColors.accent.opacity(0.14),
                            in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                        )
                    Text("Set up your ledger")
                        .font(.title2.weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                    Text("Pick the currencies you spend and stack. PocketZap will auto-create your Sats and fiat accounts.")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.text2)
                }

                VStack(alignment: .leading, spacing: 8) {
                    Text("QUICK START")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(PocketZapColors.muted)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(quickBundles) { bundle in
                                let active = Set(selectedCodes) == Set(bundle.codes)
                                Button {
                                    applyBundle(bundle)
                                } label: {
                                    Text(bundle.label)
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(active ? Color.white : PocketZapColors.text)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .background(
                                            active ? PocketZapColors.accent : PocketZapColors.surface2,
                                            in: Capsule(style: .continuous)
                                        )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("CURRENCIES")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(PocketZapColors.muted)

                    LazyVGrid(
                        columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)],
                        spacing: 10
                    ) {
                        ForEach(currencyTemplates) { item in
                            currencyTile(item)
                        }
                    }
                }
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.vertical, 8)
        }
    }

    private func currencyTile(_ item: CurrencyTemplate) -> some View {
        let selected = selectedCodes.contains(item.code)
        return Button {
            toggleCode(item.code)
        } label: {
            HStack(spacing: 10) {
                Text(item.badge)
                    .font(.title3)
                VStack(alignment: .leading, spacing: 1) {
                    Text(item.code)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                    Text(item.label)
                        .font(.caption2)
                        .foregroundStyle(PocketZapColors.text2)
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                ZStack {
                    Circle()
                        .fill(selected ? PocketZapColors.accent : PocketZapColors.surface2)
                        .frame(width: 20, height: 20)
                    if selected {
                        Image(systemName: "checkmark")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundStyle(.white)
                    }
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 12)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(selected ? PocketZapColors.accent.opacity(0.12) : PocketZapColors.surface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(selected ? PocketZapColors.accent : PocketZapColors.borderSoft, lineWidth: selected ? 1.5 : 1)
            )
        }
        .buttonStyle(.plain)
    }

    // MARK: - Step 2

    private var stepPersonalizeAccounts: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Personalize your accounts")
                        .font(.title2.weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                    Text("Choose your default account for + Add. Opening balances are optional — leave blank to start at 0.")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.text2)
                }

                if let primaryFiat {
                    HStack(spacing: 8) {
                        Image(systemName: "bolt.fill")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(PocketZapColors.accent)
                        Text("Home fiat display currency will be set to \(primaryFiat) automatically.")
                            .font(.caption)
                            .foregroundStyle(PocketZapColors.text)
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(PocketZapColors.accent.opacity(0.10))
                    )
                }

                ForEach($drafts) { $draft in
                    let isDefault = draft.code == defaultCode
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            HStack(spacing: 8) {
                                Text(draft.badge)
                                    .font(.title3)
                                Text(draft.code)
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(PocketZapColors.text)
                            }
                            Spacer()
                            Button {
                                defaultCode = draft.code
                            } label: {
                                HStack(spacing: 4) {
                                    Image(systemName: isDefault ? "star.fill" : "star")
                                        .font(.caption2.weight(.semibold))
                                    Text(isDefault ? "Default" : "Set default")
                                        .font(.caption2.weight(.semibold))
                                }
                                .foregroundStyle(isDefault ? Color.white : PocketZapColors.text2)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(
                                    isDefault ? PocketZapColors.accent : PocketZapColors.surface2,
                                    in: Capsule(style: .continuous)
                                )
                            }
                            .buttonStyle(.plain)
                        }

                        VStack(alignment: .leading, spacing: 4) {
                            Text("Account name")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                            TextField("Account name", text: $draft.name)
                                .textFieldStyle(.roundedBorder)
                        }

                        VStack(alignment: .leading, spacing: 4) {
                            Text("Opening balance (\(draft.code), optional)")
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                            TextField("0", text: $draft.openingBalance)
                                .textFieldStyle(.roundedBorder)
                                #if os(iOS)
                                .keyboardType(.decimalPad)
                                #endif
                        }
                    }
                    .padding(14)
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
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.vertical, 8)
        }
    }

    // MARK: - Step 3

    private var stepReadySummary: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 6) {
                    Image(systemName: "checkmark")
                        .font(.system(size: 24, weight: .bold))
                        .foregroundStyle(PocketZapColors.income)
                        .frame(width: 52, height: 52)
                        .background(
                            PocketZapColors.income.opacity(0.14),
                            in: RoundedRectangle(cornerRadius: 16, style: .continuous)
                        )
                    Text("Your ledger is ready!")
                        .font(.title2.weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                    Text("Your accounts are saved locally and ready for instant tracking.")
                        .font(.subheadline)
                        .foregroundStyle(PocketZapColors.text2)
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("CREATED ACCOUNTS")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(PocketZapColors.muted)

                    ForEach(createdAccounts) { acc in
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(acc.name)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(PocketZapColors.text)
                                Text("\(acc.currency) · Opening \(acc.openingBalance == 0 ? "0" : String(format: "%.2f", acc.openingBalance))")
                                    .font(.caption2)
                                    .foregroundStyle(PocketZapColors.text2)
                            }
                            Spacer()
                            if acc.isDefault {
                                PocketZapBadge("Default", tint: PocketZapColors.accent)
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(PocketZapColors.surface2)
                        )
                    }

                    if let primaryFiat {
                        Text("Fiat display currency: \(primaryFiat)")
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.muted)
                    }
                }
                .padding(14)
                .background(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(PocketZapColors.surface)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )

                HStack(spacing: 12) {
                    Image(systemName: "plus")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 34, height: 34)
                        .background(PocketZapColors.accent, in: Circle())
                    Text("Tap the center + Add button anytime to log a transaction, set a goal, or write an encrypted journal entry.")
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.text2)
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(PocketZapColors.surface)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )
            }
            .padding(.horizontal, PocketZapSpacing.lg)
            .padding(.vertical, 12)
        }
    }

    // MARK: - Footer

    private var footerBar: some View {
        HStack(spacing: 10) {
            switch step {
            case 0:
                primaryFooterButton(
                    title: "Continue (\(selectedCodes.count) \(selectedCodes.count == 1 ? "account" : "accounts"))",
                    disabled: selectedCodes.isEmpty
                ) {
                    localError = nil
                    goToStep(1)
                }
            case 1:
                Button("Back") {
                    localError = nil
                    goToStep(0)
                }
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(PocketZapColors.text)
                .frame(height: 46)
                .padding(.horizontal, 18)
                .background(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(PocketZapColors.surface2)
                )
                .buttonStyle(.plain)
                .disabled(saving)

                primaryFooterButton(
                    title: saving ? "Creating…" : "Create Ledger",
                    disabled: saving || drafts.isEmpty
                ) {
                    Task { await createAccounts() }
                }
            default:
                primaryFooterButton(title: "Start using PocketZap", disabled: false) {
                    LedgerOnboardingPrefs.markCompleted(for: owner)
                    onFinish()
                }
            }
        }
        .padding(.horizontal, PocketZapSpacing.lg)
        .padding(.vertical, 14)
        .background(PocketZapColors.surface)
        .overlay(alignment: .top) {
            Rectangle()
                .fill(PocketZapColors.borderSoft)
                .frame(height: 1)
        }
    }

    private func primaryFooterButton(
        title: String,
        disabled: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Text(title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity)
                .frame(height: 46)
                .background(
                    PocketZapColors.accent.opacity(disabled ? 0.5 : 1),
                    in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                )
        }
        .buttonStyle(.plain)
        .disabled(disabled)
    }

    // MARK: - Helpers

    private func syncDrafts(from codes: [String]) {
        let existing = Dictionary(uniqueKeysWithValues: drafts.map { ($0.code, $0) })
        drafts = codes.compactMap { code in
            if let kept = existing[code] { return kept }
            guard let tmpl = currencyTemplates.first(where: { $0.code == code }) else { return nil }
            return AccountDraft(code: tmpl.code, badge: tmpl.badge, name: tmpl.defaultName)
        }
        if !codes.contains(defaultCode) {
            defaultCode = codes.first ?? "SATS"
        }
    }

    private func toggleCode(_ code: String) {
        if let idx = selectedCodes.firstIndex(of: code) {
            guard selectedCodes.count > 1 else { return }
            selectedCodes.remove(at: idx)
        } else {
            selectedCodes.append(code)
        }
        syncDrafts(from: selectedCodes)
    }

    private func applyBundle(_ bundle: QuickBundle) {
        selectedCodes = bundle.codes
        syncDrafts(from: bundle.codes)
    }

    private func createAccounts() async {
        guard !saving else { return }
        saving = true
        localError = nil
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        var saved: [LedgerAccountDTO] = []
        var defaultAccount: LedgerAccountDTO?

        for draft in drafts {
            let cleanName = draft.name.trimmingCharacters(in: .whitespacesAndNewlines)
            let name = cleanName.isEmpty ? "\(draft.code) Account" : cleanName
            let opening = Double(draft.openingBalance.replacingOccurrences(of: ",", with: "").trimmingCharacters(in: .whitespacesAndNewlines)) ?? 0
            let isDef = draft.code == defaultCode
            let dto = LedgerAccountDTO(
                owner: owner,
                name: name,
                currency: draft.code,
                openingBalance: opening,
                isDefault: isDef,
                createdAt: now,
                updatedAt: now
            )
            let ok = await model.saveAccount(dto)
            if !ok {
                saving = false
                localError = model.errorMessage ?? "Could not create \(name)"
                return
            }
            if isDef { defaultAccount = dto }
            saved.append(dto)
        }

        if let defaultAccount {
            _ = await model.setDefaultAccount(defaultAccount)
        }
        if let primaryFiat {
            priceCurrency = primaryFiat
        }

        createdAccounts = saved
        LedgerOnboardingPrefs.markCompleted(for: owner)
        saving = false
        goToStep(2)
    }
}
