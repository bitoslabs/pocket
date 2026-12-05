import SwiftUI
import DesignSystem
import CoreUI
import RustBridge

public struct DashboardView: View {
    @Environment(\.pocketZapCompact) private var compact
    @Environment(\.pocketZapLayoutMode) private var layoutMode
    @EnvironmentObject private var i18n: PocketZapLocalizationStore
    @AppStorage("pocketzap.showFiat") private var showFiat = true
    @AppStorage("pocketzap.hideBalances") private var hideBalances = false
    @AppStorage("pocketzap.profileName") private var profileName = ""
    @AppStorage("pocketzap.profilePicture") private var profilePicture = ""
    @AppStorage("pocketzap.profileNip05") private var profileNip05 = ""
    @State private var showAlerts = false
    @State private var overviewTab = 0
    private let model: AppModel
    private let onOpenLedger: () -> Void
    private let onOpenSettings: () -> Void
    private let onOpenAssistant: () -> Void
    private let onOpenBudgets: () -> Void
    private let onAddExpense: () -> Void
    private let onAddIncome: () -> Void
    private let onWriteJournal: () -> Void

    public init(
        model: AppModel,
        onOpenLedger: @escaping () -> Void = {},
        onOpenSettings: @escaping () -> Void = {},
        onOpenAssistant: @escaping () -> Void = {},
        onOpenBudgets: @escaping () -> Void = {},
        onAddExpense: @escaping () -> Void = {},
        onAddIncome: @escaping () -> Void = {},
        onWriteJournal: @escaping () -> Void = {}
    ) {
        self.model = model
        self.onOpenLedger = onOpenLedger
        self.onOpenSettings = onOpenSettings
        self.onOpenAssistant = onOpenAssistant
        self.onOpenBudgets = onOpenBudgets
        self.onAddExpense = onAddExpense
        self.onAddIncome = onAddIncome
        self.onWriteJournal = onWriteJournal
    }

    public var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: compact ? PocketZapSpacing.md : PocketZapSpacing.xl) {
                header

                if !model.isAvailable {
                    PocketZapUnavailableBanner()
                }
                if let error = model.errorMessage {
                    PocketZapErrorBanner(message: error) { model.clearError() }
                }

                if !model.hasLoadedDashboard && model.isLoading {
                    DashboardSkeletonView()
                        .transition(.opacity)
                } else if layoutMode == .twoPane {
                    HStack(alignment: .top, spacing: PocketZapSpacing.xl) {
                        VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.md : PocketZapSpacing.xl) {
                            if !hasAccount || !hasEntry {
                                gettingStartedCard
                            }
                            balanceHero
                            quickActions
                            if !model.budgetAlerts.isEmpty {
                                budgetAlertsCard
                            }
                            journalCheckInCard
                        }
                        .frame(maxWidth: .infinity, alignment: .topLeading)

                        VStack(alignment: .leading, spacing: compact ? PocketZapSpacing.md : PocketZapSpacing.xl) {
                            recentTransactionsCard
                            spendingOverviewCard
                            budgetGoalCard
                            if !model.spendingByCategory.isEmpty {
                                spendingCard
                            }
                            if !(model.dashboard?.assetPositions.isEmpty ?? true) {
                                assetPositionsCard
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .topLeading)
                    }
                } else {
                    if !hasAccount || !hasEntry {
                        gettingStartedCard
                    }

                    balanceHero
                    quickActions
                    if !model.budgetAlerts.isEmpty {
                        budgetAlertsCard
                    }
                    recentTransactionsCard
                    journalCheckInCard
                    spendingOverviewCard
                    budgetGoalCard
                    if !model.spendingByCategory.isEmpty {
                        spendingCard
                    }
                    if !(model.dashboard?.assetPositions.isEmpty ?? true) {
                        assetPositionsCard
                    }
                }
            }
            .animation(.easeOut(duration: 0.25), value: model.hasLoadedDashboard)
            .padding(compact ? PocketZapSpacing.md : PocketZapSpacing.lg)
            .frame(maxWidth: 900, alignment: .leading)
            .frame(maxWidth: .infinity)
        }
        .background {
            ZStack {
                PocketZapColors.bg
                RadialGradient(
                    colors: [PocketZapColors.accent.opacity(0.14), PocketZapColors.bg.opacity(0)],
                    center: .topLeading,
                    startRadius: 0,
                    endRadius: 460
                )
                RadialGradient(
                    colors: [PocketZapColors.zap.opacity(0.05), PocketZapColors.bg.opacity(0)],
                    center: .topTrailing,
                    startRadius: 0,
                    endRadius: 300
                )
            }
            .ignoresSafeArea()
        }
        .task {
            await model.bootstrap()
            await model.refreshProfileCacheIfNeeded()
            await model.refreshNetWorth()
        }
        .refreshable {
            await model.refreshAll()
            await model.refreshNetWorth()
        }
        .sheet(isPresented: $showAlerts) {
            AlertsSheet(
                model: model,
                onOpenBudgets: {
                    showAlerts = false
                    onOpenBudgets()
                },
                onOpenSettings: {
                    showAlerts = false
                    onOpenSettings()
                }
            )
        }
        #if os(macOS)
        .toolbar {
            ToolbarItem(placement: .automatic) {
                Button {
                    Task { await model.refreshAll() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                }
                .disabled(model.isLoading)
            }
        }
        #endif
    }

    // MARK: - Header

    private var header: some View {
        let syncSubtitle: String = {
            let base = model.authenticated
                ? (profileNip05.isEmpty ? shortIdentity : profileNip05)
                : "Guest workspace"
            guard let sync = model.syncStatus else { return base }
            let stateText = (sync.pending ?? 0) > 0
                ? "\(sync.pending ?? 0) pending"
                : (sync.online == true ? "Synced" : "Offline")
            return "\(base) · \(stateText)"
        }()
        return PocketZapPageHeader(
            systemImage: "bolt.fill",
            title: greeting,
            subtitle: syncSubtitle,
            useBrandMark: true
        ) {
            alertsButton
            PocketZapHeaderTrailingActions(
                authenticated: model.authenticated,
                owner: model.owner,
                onOpenAssistant: onOpenAssistant,
                onOpenSettings: onOpenSettings
            )
        }
    }

    private var avatarName: String {
        if !profileName.isEmpty { return profileName }
        if model.authenticated { return model.owner.isEmpty ? shortIdentity : model.owner }
        return "Guest"
    }

    private var alertCount: Int {
        model.budgetAlerts.count + model.upcomingRecurring.count
    }

    private var assistantButton: some View {
        Button(action: onOpenAssistant) {
            Image(systemName: "sparkles")
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(PocketZapColors.accent)
                .frame(width: 38, height: 38)
                .background(Circle().fill(PocketZapColors.accent.opacity(0.12)))
                .overlay(
                    Circle().strokeBorder(PocketZapColors.accent.opacity(0.28), lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
        .accessibilityLabel("AI assistant")
    }

    private var alertsButton: some View {
        Button {
            showAlerts = true
        } label: {
            ZStack(alignment: .topTrailing) {
                Image(systemName: "bell.fill")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(PocketZapColors.text2)
                    .frame(width: 34, height: 34)
                    .background(Circle().fill(PocketZapColors.surface2.opacity(0.7)))
                    .overlay(
                        Circle().strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                    )
                if alertCount > 0 {
                    Text("\(min(alertCount, 99))")
                        .font(.system(size: 9, weight: .bold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 4)
                        .padding(.vertical, 2)
                        .background(PocketZapColors.expense)
                        .clipShape(Capsule())
                        .offset(x: 2, y: -2)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Notifications")
        .accessibilityValue("\(alertCount) items")
    }

    private var shortIdentity: String {
        if let npub = model.npub, !npub.isEmpty {
            return npub.count > 16 ? "\(npub.prefix(10))…\(npub.suffix(4))" : npub
        }
        return model.owner
    }

    // MARK: - Hero balance

    private var balanceHero: some View {
        let others = model.dashboard?.balancesByCurrency
            .filter { $0.key.uppercased() != model.primaryCurrency.uppercased() && abs($0.value) > 0.0000001 }
            .sorted { $0.key < $1.key } ?? []

        return PocketZapHeroCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                HStack {
                    Label(i18n.t("dashboard.cashBalance"), systemImage: "banknote.fill")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.white.opacity(0.82))
                    Spacer()
                    Button {
                        let next = !hideBalances
                        withAnimation(.easeOut(duration: 0.18)) {
                            hideBalances = next
                        }
                        Task { await model.saveSyncedPreferences(hideBalances: next) }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: hideBalances ? "eye.slash.fill" : "eye.fill")
                                .font(.system(size: 11, weight: .semibold))
                            Text(hideBalances ? i18n.t("privacy.hidden") : i18n.t("privacy.private"))
                                .font(.caption2.weight(.semibold))
                        }
                        .foregroundStyle(.white.opacity(0.85))
                        .padding(.horizontal, 9)
                        .padding(.vertical, 4)
                        .background(.white.opacity(0.16), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(hideBalances ? i18n.t("privacy.showBalances") : i18n.t("privacy.hideBalances"))
                }

                HStack(alignment: .firstTextBaseline, spacing: PocketZapSpacing.sm) {
                    Text(hideBalances ? "••••••" : PocketZapFormat.number(model.primaryBalance, decimals: decimals(for: model.primaryCurrency)))
                        .font(.system(size: 42, weight: .bold, design: .rounded))
                        .foregroundStyle(.white)
                        .minimumScaleFactor(0.55)
                        .lineLimit(1)
                        .contentTransition(.numericText())
                    Text(model.primaryCurrency)
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(.white.opacity(0.72))
                }

                if let net = model.dashboard?.periodTotals.netCashFlow {
                    HStack(spacing: 5) {
                        Image(systemName: net >= 0 ? "arrow.up.right" : "arrow.down.right")
                            .font(.system(size: 10, weight: .bold))
                        Text(hideBalances ? "•••• this month" : "\(net >= 0 ? "+" : "−")\(PocketZapFormat.amount(abs(net), currency: model.primaryCurrency)) this month")
                            .font(.caption.weight(.semibold))
                    }
                    .foregroundStyle(.white.opacity(0.82))
                }

                if model.primaryCurrency.uppercased() == "SATS" {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(hideBalances ? "≈ •••• BTC" : "≈ \(PocketZapFormat.btc(fromSats: model.primaryBalance))")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.white.opacity(0.78))
                        if showFiat, let quote = model.primaryPrice {
                            Text("1 BTC = \(PocketZapFormat.fiat(quote.btcRate, code: quote.currency))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(.white.opacity(0.58))
                        }
                    }
                }

                if !others.isEmpty {
                    Divider().overlay(.white.opacity(0.18))
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: PocketZapSpacing.sm) {
                            ForEach(others, id: \.key) { entry in
                                HStack(spacing: 5) {
                                    Text(entry.key)
                                        .font(.caption2.weight(.bold))
                                        .foregroundStyle(.white.opacity(0.7))
                                    Text(hideBalances ? "••••" : PocketZapFormat.number(entry.value, decimals: decimals(for: entry.key)))
                                        .font(.caption2.weight(.semibold).monospacedDigit())
                                        .foregroundStyle(.white)
                                }
                                .padding(.horizontal, PocketZapSpacing.sm)
                                .padding(.vertical, 5)
                                .background(.white.opacity(0.14))
                                .clipShape(Capsule())
                            }
                        }
                    }
                }

                if let nw = model.netWorth, nw.totalInvestments > 0 {
                    Divider().overlay(.white.opacity(0.18))
                    HStack(spacing: PocketZapSpacing.sm) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(i18n.t("dashboard.netWorth"))
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.white.opacity(0.72))
                            Text(hideBalances ? "••••" : PocketZapFormat.amount(nw.totalNetWorth, currency: nw.currency))
                                .font(.subheadline.weight(.bold).monospacedDigit())
                                .foregroundStyle(.white)
                                .lineLimit(1)
                                .minimumScaleFactor(0.75)
                        }
                        Spacer(minLength: 4)
                        VStack(alignment: .trailing, spacing: 2) {
                            Text(i18n.t("dashboard.investments"))
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.white.opacity(0.72))
                            Text(hideBalances ? "••••" : PocketZapFormat.amount(nw.totalInvestments, currency: nw.currency))
                                .font(.caption.weight(.semibold).monospacedDigit())
                                .foregroundStyle(.white.opacity(0.92))
                                .lineLimit(1)
                                .minimumScaleFactor(0.75)
                        }
                    }
                    .padding(.horizontal, PocketZapSpacing.sm)
                    .padding(.vertical, 8)
                    .background(.white.opacity(0.12), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
            }
            .background(alignment: .trailing) {
                Image(systemName: "banknote.fill")
                    .font(.system(size: 104, weight: .bold))
                    .foregroundStyle(.white.opacity(0.10))
                    .offset(x: 16, y: 4)
                    .allowsHitTesting(false)
            }
        }
        .animation(.easeInOut(duration: 0.3), value: model.primaryBalance)
    }

    private var quickActions: some View {
        HStack(spacing: PocketZapSpacing.sm) {
            PocketZapQuickAction(
                title: "Expense",
                systemImage: "arrow.up.right",
                tint: PocketZapColors.expense,
                action: onAddExpense
            )
            PocketZapQuickAction(
                title: "Income",
                systemImage: "arrow.down.left",
                tint: PocketZapColors.income,
                action: onAddIncome
            )
            PocketZapQuickAction(
                title: i18n.t("dashboard.scanBill"),
                systemImage: "doc.text.viewfinder",
                tint: PocketZapColors.accent,
                action: onOpenAssistant
            )
            PocketZapQuickAction(
                title: i18n.t("nav.journal"),
                systemImage: "square.and.pencil",
                tint: PocketZapColors.zap,
                action: onWriteJournal
            )
        }
    }

    private func isJournalEntryToday(_ entry: JournalEntryDTO) -> Bool {
        let secs = entry.createdAt > 1_000_000_000_000
            ? TimeInterval(entry.createdAt) / 1000
            : TimeInterval(entry.createdAt)
        return Calendar.current.isDateInToday(Date(timeIntervalSince1970: secs))
    }

    @ViewBuilder
    private var journalCheckInCard: some View {
        let latest = model.journal.first
        if let latest, isJournalEntryToday(latest) {
            Button(action: onWriteJournal) {
                HStack(spacing: PocketZapSpacing.sm) {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(PocketZapColors.income)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(i18n.t("dashboard.loggedToday"))
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.text)
                        if !latest.title.isEmpty {
                            Text(latest.title)
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                                .lineLimit(1)
                        }
                    }
                    Spacer()
                    Text(i18n.t("dashboard.readInJournal"))
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.accent)
                }
                .padding(.horizontal, PocketZapSpacing.md)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(PocketZapColors.surface)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .strokeBorder(PocketZapColors.borderSoft, lineWidth: 1)
                )
            }
            .buttonStyle(.plain)
        } else {
            let moods: [(emoji: String, label: String)] = [
                ("😊", "Good"),
                ("🙏", "Grateful"),
                ("💡", "Focused"),
                ("😌", "Calm"),
                ("🔥", "Energized"),
            ]
            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(i18n.t("dashboard.howWasToday"))
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(PocketZapColors.text)
                        Text(latest.map { !$0.title.isEmpty ? "Latest: \($0.title)" : i18n.t("dashboard.journalWaiting") } ?? i18n.t("dashboard.journalWaiting"))
                            .font(.caption2)
                            .foregroundStyle(PocketZapColors.muted)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button("Write") {
                        onWriteJournal()
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(PocketZapColors.accent)
                    .buttonStyle(.plain)
                }

                HStack(spacing: 6) {
                    ForEach(moods, id: \.label) { mood in
                        Button {
                            onWriteJournal()
                        } label: {
                            VStack(spacing: 2) {
                                Text(mood.emoji)
                                    .font(.title3)
                                Text(mood.label)
                                    .font(.system(size: 10, weight: .medium))
                                    .foregroundStyle(PocketZapColors.text2)
                                    .lineLimit(1)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .fill(PocketZapColors.surface2)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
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

    private var spendingOverviewCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                HStack(alignment: .center, spacing: PocketZapSpacing.sm) {
                    Text(overviewTab == 0 ? "Spending this month" : i18n.t("dashboard.netCashFlow"))
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(PocketZapColors.text)
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    HStack(spacing: 4) {
                        overviewSegmentButton(title: i18n.t("dashboard.overviewTrend"), tag: 0)
                        overviewSegmentButton(title: i18n.t("dashboard.overviewSummary"), tag: 1)
                    }
                    .padding(3)
                    .background(PocketZapColors.surface2, in: Capsule())
                }

                if overviewTab == 0 {
                    if model.isLoadingSecondary && model.spendingTrend == nil {
                        DashboardAnalyticsSkeletonCard()
                    } else {
                        weeklySpendingContent
                    }
                } else {
                    totalsContent
                }
            }
        }
    }

    private func overviewSegmentButton(title: String, tag: Int) -> some View {
        let selected = overviewTab == tag
        return Button {
            withAnimation(.easeOut(duration: 0.18)) {
                overviewTab = tag
            }
        } label: {
            Text(title)
                .font(.caption2.weight(.semibold))
                .foregroundStyle(selected ? .white : PocketZapColors.text2)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(selected ? PocketZapColors.accent : Color.clear, in: Capsule())
        }
        .buttonStyle(.plain)
    }

    // MARK: - Weekly analytics

    private var greeting: String {
        let hour = Calendar.current.component(.hour, from: Date())
        let base: String
        switch hour {
        case 5..<12: base = i18n.t("dashboard.greetingMorning")
        case 12..<18: base = i18n.t("dashboard.greetingAfternoon")
        default: base = i18n.t("dashboard.greetingEvening")
        }
        let firstName = profileName.split(separator: " ").first.map(String.init)
        guard model.authenticated, let firstName, !firstName.isEmpty else { return base }
        return "\(base), \(firstName)"
    }

    private struct SpendingBar: Identifiable {
        let id: Int64
        let label: String
        let value: Double
    }

    private var monthlyBars: [SpendingBar] {
        let today = Int64(floor(Date().timeIntervalSince1970 / 86_400))
        let values = model.spendingTrend?.dailySpending ?? [:]
        return (0..<4).map { week in
            let start = today - 27 + Int64(week * 7)
            let end = start + 7
            let value = (start..<end).reduce(0.0) { partial, day in
                partial + (values[String(day)] ?? 0)
            }
            return SpendingBar(id: Int64(week), label: "W\(week + 1)", value: value)
        }
    }

    private var weeklySpendingContent: some View {
        let bars = monthlyBars
        let maxValue = max(bars.map(\.value).max() ?? 0, 1)
        let total = bars.reduce(0) { $0 + $1.value }
        let trend = model.spendingTrend?.trend ?? "stable"
        return VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
            HStack(alignment: .center) {
                Text("Last 4 weeks · \(hideBalances ? "••••" : PocketZapFormat.amount(total, currency: model.primaryCurrency))")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
                Spacer(minLength: PocketZapSpacing.sm)
                PocketZapBadge(trendTitle(trend), tint: trendColor(trend))
            }

            if total <= 0 {
                Text("No spending in the last 4 weeks.")
                    .font(.caption)
                    .foregroundStyle(PocketZapColors.muted)
            } else {
                HStack(alignment: .bottom, spacing: PocketZapSpacing.sm) {
                    ForEach(bars) { bar in
                        VStack(spacing: 6) {
                            Spacer(minLength: 0)
                            RoundedRectangle(cornerRadius: 6, style: .continuous)
                                .fill(
                                    LinearGradient(
                                        colors: bar.value >= maxValue
                                            ? [PocketZapColors.accent, PocketZapColors.accent.opacity(0.55)]
                                            : [PocketZapColors.accent.opacity(0.55), PocketZapColors.accent.opacity(0.20)],
                                        startPoint: .top,
                                        endPoint: .bottom
                                    )
                                )
                                .frame(height: max(4, 84 * (bar.value / maxValue)))
                            Text(bar.label)
                                .font(.system(size: 9, weight: .semibold))
                                .foregroundStyle(PocketZapColors.muted)
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
                .frame(height: 108, alignment: .bottom)

                HStack {
                    Text("Daily avg \(hideBalances ? "••••" : PocketZapFormat.amount(model.spendingTrend?.dailyAverage ?? 0, currency: model.primaryCurrency))")
                    Spacer()
                    Text("\(model.spendingTrend?.transactionCount ?? 0) expenses")
                }
                .font(.caption2.monospacedDigit())
                .foregroundStyle(PocketZapColors.muted)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Monthly spending chart")
    }

    @ViewBuilder
    private var budgetGoalCard: some View {
        if let progress = model.budgetProgress.first {
            let budget = model.budget(byId: progress.budgetId)
            let fraction = min(max(progress.percentage / 100, 0), 1)
            let tint = healthColor(progress)
            PocketZapCard {
                HStack(spacing: PocketZapSpacing.md) {
                    ZStack {
                        Circle()
                            .stroke(PocketZapColors.surface3, lineWidth: 9)
                        Circle()
                            .trim(from: 0, to: fraction)
                            .stroke(tint, style: StrokeStyle(lineWidth: 9, lineCap: .round))
                            .rotationEffect(.degrees(-90))
                        VStack(spacing: 0) {
                            Text("\(Int(progress.percentage.rounded()))%")
                                .font(.caption.weight(.bold).monospacedDigit())
                                .foregroundStyle(tint)
                            Text("used")
                                .font(.system(size: 8, weight: .medium))
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    }
                    .frame(width: 74, height: 74)

                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 4) {
                            Image(systemName: "leaf.fill")
                                .font(.system(size: 9, weight: .bold))
                                .foregroundStyle(PocketZapColors.accent)
                            Text("GOAL")
                                .font(.caption2.weight(.bold))
                                .tracking(0.9)
                                .foregroundStyle(PocketZapColors.accent)
                        }
                        Text(budget?.name ?? "Budget goal")
                            .font(.headline)
                            .foregroundStyle(PocketZapColors.text)
                            .lineLimit(1)
                        Text(hideBalances ? "•••• of •••• \(model.primaryCurrency)" : "\(PocketZapFormat.number(progress.spent, decimals: 0)) of \(PocketZapFormat.number(progress.limit, decimals: 0)) \(model.primaryCurrency)")
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(PocketZapColors.text2)
                        Button("View goal", action: onOpenBudgets)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(PocketZapColors.accent)
                    }
                    Spacer(minLength: 0)
                }
            }
        }
    }

    private func trendTitle(_ trend: String) -> String {
        switch trend {
        case "increasing": return "Rising"
        case "decreasing": return "Falling"
        default: return "Stable"
        }
    }

    private func trendColor(_ trend: String) -> Color {
        switch trend {
        case "increasing": return PocketZapColors.expense
        case "decreasing": return PocketZapColors.income
        default: return PocketZapColors.muted
        }
    }

    // MARK: - Period totals

    private var totalsContent: some View {
        let totals = model.dashboard?.periodTotals
        return VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
            HStack(alignment: .top, spacing: PocketZapSpacing.sm) {
                PocketZapStatTile(
                    title: i18n.t("dashboard.incomeMonth"),
                    value: hideBalances ? "••••" : PocketZapFormat.amount(totals?.income ?? 0, currency: model.primaryCurrency),
                    tint: PocketZapColors.income,
                    systemImage: "arrow.down.left"
                )
                PocketZapStatTile(
                    title: i18n.t("dashboard.expensesMonth"),
                    value: hideBalances ? "••••" : PocketZapFormat.amount(totals?.expenses ?? 0, currency: model.primaryCurrency),
                    tint: PocketZapColors.expense,
                    systemImage: "arrow.up.right"
                )
            }
            HStack(alignment: .top, spacing: PocketZapSpacing.sm) {
                PocketZapStatTile(
                    title: i18n.t("dashboard.invested"),
                    value: hideBalances ? "••••" : PocketZapFormat.amount(totals?.invested ?? 0, currency: model.primaryCurrency),
                    tint: PocketZapColors.zap,
                    systemImage: "chart.line.uptrend.xyaxis"
                )
                PocketZapStatTile(
                    title: "Net flow",
                    value: hideBalances ? "••••" : PocketZapFormat.amount(totals?.netCashFlow ?? 0, currency: model.primaryCurrency),
                    tint: (totals?.netCashFlow ?? 0) >= 0 ? PocketZapColors.income : PocketZapColors.expense,
                    systemImage: "equal.circle"
                )
            }
        }
    }

    // MARK: - Budget alerts

    private var budgetAlertsCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                PocketZapSectionHeader(
                    "Budget alerts",
                    subtitle: "Approaching or over limit",
                    eyebrow: "Guardrails"
                )
                ForEach(Array(model.budgetAlerts.prefix(4))) { progress in
                    HStack(alignment: .top, spacing: PocketZapSpacing.sm) {
                        PocketZapIconChip(
                            systemImage: "exclamationmark.triangle.fill",
                            tint: healthColor(progress),
                            size: 32
                        )
                        VStack(alignment: .leading, spacing: 5) {
                            HStack {
                                Text(model.budget(byId: progress.budgetId)?.name ?? progress.budgetId)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(PocketZapColors.text)
                                    .lineLimit(1)
                                Spacer(minLength: 8)
                                PocketZapBadge(healthTitle(progress), tint: healthColor(progress))
                            }
                            PocketZapProgressBar(
                                value: max(0, min(1, progress.percentage / 100)),
                                tint: healthColor(progress),
                                height: 6,
                                label: progress.budgetId
                            )
                            Text("\(PocketZapFormat.number(progress.spent, decimals: 2)) of \(PocketZapFormat.number(progress.limit, decimals: 2)) · \(PocketZapFormat.percent(progress.percentage))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    }
                }
            }
        }
    }

    // MARK: - Recent activity

    private var recentTransactionsCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                HStack(alignment: .center) {
                    PocketZapSectionHeader(
                        i18n.t("dashboard.recentActivity"),
                        subtitle: "Newest first",
                        eyebrow: i18n.t("nav.ledger")
                    )
                    Button(i18n.t("dashboard.viewAll"), action: onOpenLedger)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.accent)
                }
                if model.recentTransactions.isEmpty {
                    PocketZapEmptyState(
                        title: "No transactions yet",
                        message: "Add income or expenses to start your ledger.",
                        systemImage: "list.bullet.rectangle",
                        actionTitle: "Add transaction",
                        action: onAddExpense
                    )
                } else {
                    ForEach(model.recentTransactions) { tx in
                        dashboardTransactionRow(tx)
                        if tx.id != model.recentTransactions.last?.id {
                            Divider().overlay(PocketZapColors.borderSoft)
                        }
                    }
                }
            }
        }
    }

    private func dashboardTransactionRow(_ tx: TransactionDTO) -> some View {
        let type = tx.txType ?? .expense
        return HStack(spacing: PocketZapSpacing.sm) {
            PocketZapIconChip(systemImage: type.systemImage, tint: tint(for: type), size: 34)
            VStack(alignment: .leading, spacing: 2) {
                Text(tx.description?.isEmpty == false ? tx.description! : type.title)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(PocketZapColors.text)
                    .lineLimit(1)
                Text(PocketZapFormat.dateTime(ms: tx.createdAt))
                    .font(.caption2)
                    .foregroundStyle(PocketZapColors.muted)
            }
            Spacer(minLength: 8)
            VStack(alignment: .trailing, spacing: 2) {
                Text(hideBalances ? "••••" : "\(signedPrefix(type))\(PocketZapFormat.number(tx.amount, decimals: decimals(for: tx.unit)))")
                    .font(.subheadline.weight(.semibold).monospacedDigit())
                    .foregroundStyle(tint(for: type))
                Text(tx.unit)
                    .font(.caption2.weight(.medium))
                    .foregroundStyle(PocketZapColors.muted)
            }
        }
        .padding(.vertical, compact ? 1 : 2)
    }

    // MARK: - Spending

    private var spendingCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                PocketZapSectionHeader(
                    "Spending by category",
                    subtitle: "Last 30 days",
                    eyebrow: "Insights"
                )
                ForEach(Array(model.spendingByCategory.prefix(6))) { item in
                    let tint = categoryColor(item.color)
                    HStack(spacing: PocketZapSpacing.sm) {
                        Text(item.icon)
                            .font(.system(size: 15))
                            .frame(width: 32, height: 32)
                            .background(tint.opacity(0.14))
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        VStack(alignment: .leading, spacing: 5) {
                            HStack(spacing: PocketZapSpacing.sm) {
                                Text(item.name)
                                    .font(.subheadline.weight(.medium))
                                    .foregroundStyle(PocketZapColors.text)
                                    .lineLimit(1)
                                Spacer(minLength: 8)
                                Text(hideBalances ? "••••" : PocketZapFormat.number(item.amount, decimals: 0))
                                    .font(.callout.weight(.semibold).monospacedDigit())
                                    .foregroundStyle(PocketZapColors.text2)
                                Text(String(format: "%.0f%%", item.percentage))
                                    .font(.caption2)
                                    .foregroundStyle(PocketZapColors.muted)
                                    .frame(width: 36, alignment: .trailing)
                            }
                            PocketZapProgressBar(
                                value: fraction(item.percentage),
                                tint: tint,
                                height: 6,
                                label: item.name
                            )
                        }
                    }
                }
            }
        }
    }

    // MARK: - Assets

    private var assetPositionsCard: some View {
        let positions = (model.dashboard?.assetPositions.values).map { Array($0) } ?? []
        let sorted = positions.sorted { $0.assetId < $1.assetId }
        return PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.sm) {
                PocketZapSectionHeader("Asset positions", subtitle: "Quantity and cost basis", eyebrow: "Portfolio")
                ForEach(sorted, id: \.assetId) { position in
                    HStack(spacing: PocketZapSpacing.sm) {
                        PocketZapIconChip(systemImage: "chart.line.uptrend.xyaxis", tint: PocketZapColors.zap, size: 34)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(assetName(for: position.assetId))
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(PocketZapColors.text)
                                .lineLimit(1)
                            Text(position.assetId)
                                .font(.caption2)
                                .foregroundStyle(PocketZapColors.muted)
                                .lineLimit(1)
                        }
                        Spacer(minLength: 8)
                        VStack(alignment: .trailing, spacing: 2) {
                            Text(hideBalances ? "••••" : PocketZapFormat.number(position.quantity, decimals: 8))
                                .font(.subheadline.weight(.medium).monospacedDigit())
                                .foregroundStyle(PocketZapColors.text)
                            Text(hideBalances ? "Cost ••••" : "Cost \(PocketZapFormat.number(position.costBasis, decimals: 2))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(PocketZapColors.muted)
                        }
                    }
                    if position.assetId != sorted.last?.assetId {
                        Divider().overlay(PocketZapColors.borderSoft)
                    }
                }
            }
        }
    }

    // MARK: - Getting started

    private var hasAccount: Bool { !model.accounts.isEmpty }
    private var hasEntry: Bool { !model.transactions.isEmpty }
    private var hasSync: Bool { model.authenticated }
    private var requiredStepsDone: Int {
        [hasAccount, hasEntry].filter { $0 }.count
    }

    private var gettingStartedCard: some View {
        PocketZapCard {
            VStack(alignment: .leading, spacing: PocketZapSpacing.md) {
                PocketZapSectionHeader(
                    requiredStepsDone == 0
                        ? "Get started"
                        : requiredStepsDone == 1 ? "One step left" : "Finish setup",
                    subtitle: "\(requiredStepsDone) of 2 required steps complete",
                    eyebrow: "Welcome"
                )
                stepRow(
                    1,
                    title: "Add a cash account",
                    detail: "SATS, LAK, THB, or any currency you use",
                    action: "Open ledger",
                    completed: hasAccount,
                    onTap: onOpenLedger
                )
                stepRow(
                    2,
                    title: "Record your first entry",
                    detail: "Income, expense, transfer, or investment",
                    action: "Add entry",
                    completed: hasEntry,
                    onTap: onAddExpense
                )
                stepRow(
                    3,
                    title: "Connect Nostr",
                    detail: "Optional end-to-end encrypted sync",
                    action: "Open settings",
                    completed: hasSync,
                    onTap: onOpenSettings
                )
            }
        }
    }

    private func stepRow(
        _ number: Int,
        title: String,
        detail: String,
        action: String,
        completed: Bool,
        onTap: @escaping () -> Void
    ) -> some View {
        Button(action: onTap) {
            HStack(alignment: .center, spacing: PocketZapSpacing.md) {
                ZStack {
                    Circle()
                        .fill(completed ? PocketZapColors.income.opacity(0.16) : PocketZapColors.accent)
                    if completed {
                        Image(systemName: "checkmark")
                            .font(.caption2.bold())
                            .foregroundStyle(PocketZapColors.income)
                    } else {
                        Text("\(number)")
                            .font(.caption.bold())
                            .foregroundStyle(.white)
                    }
                }
                .frame(width: 24, height: 24)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(completed ? PocketZapColors.text2 : PocketZapColors.text)
                    Text(detail)
                        .font(.caption)
                        .foregroundStyle(PocketZapColors.muted)
                }
                Spacer(minLength: 8)
                Text(completed ? "Done" : action)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(completed ? PocketZapColors.income : PocketZapColors.accent)
                if !completed {
                    Image(systemName: "chevron.right")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(PocketZapColors.muted)
                }
            }
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    // MARK: - Helpers

    private func assetName(for id: String) -> String {
        model.asset(byId: id)?.name ?? id
    }

    private func tint(for type: TxType) -> Color {
        switch type {
        case .income, .investmentReturn: return PocketZapColors.income
        case .expense, .investment: return PocketZapColors.expense
        case .transfer, .adjustment: return PocketZapColors.text2
        }
    }

    private func signedPrefix(_ type: TxType) -> String {
        switch type {
        case .income, .investmentReturn: return "+"
        case .expense, .investment: return "−"
        default: return ""
        }
    }

    private func decimals(for currency: String) -> Int {
        ["SATS", "LAK", "JPY", "VND", "KHR"].contains(currency.uppercased()) ? 0 : 2
    }

    private func healthColor(_ progress: BudgetProgressDTO) -> Color {
        switch progress.healthValue {
        case .onTrack: return PocketZapColors.income
        case .warning: return PocketZapColors.zap
        case .danger: return PocketZapColors.expense
        case .overBudget: return PocketZapColors.expense
        case nil: return PocketZapColors.accent
        }
    }

    private func healthTitle(_ progress: BudgetProgressDTO) -> String {
        progress.healthValue?.title ?? progress.health
    }

    private func fraction(_ percentage: Double) -> CGFloat {
        CGFloat(min(max(percentage / 100.0, 0), 1))
    }

    private func categoryColor(_ hex: String) -> Color {
        var value = hex.trimmingCharacters(in: .whitespacesAndNewlines)
        if value.hasPrefix("#") {
            value.removeFirst()
        }
        guard value.count == 6, let rgb = UInt64(value, radix: 16) else {
            return PocketZapColors.accent
        }
        return Color(
            red: Double((rgb >> 16) & 0xFF) / 255.0,
            green: Double((rgb >> 8) & 0xFF) / 255.0,
            blue: Double(rgb & 0xFF) / 255.0
        )
    }
}


private struct AlertsSheet: View {
    let model: AppModel
    let onOpenBudgets: () -> Void
    let onOpenSettings: () -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.pocketZapCompact) private var compact

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: compact ? 12 : 16) {
                    if model.budgetAlerts.isEmpty && model.upcomingRecurring.isEmpty {
                        PocketZapEmptyState(
                            title: "You're all caught up",
                            message: "Budget alerts and upcoming recurring entries appear here.",
                            systemImage: "bell.badge"
                        )
                    }

                    if !model.budgetAlerts.isEmpty {
                        PocketZapCard {
                            VStack(alignment: .leading, spacing: 10) {
                                PocketZapSectionHeader(
                                    "Budget alerts",
                                    subtitle: "Approaching or over limit",
                                    eyebrow: "Guardrails"
                                )
                                ForEach(model.budgetAlerts) { alert in
                                    let budget = model.budgets.first(where: { $0.id == alert.budgetId })
                                    let tint = alertTint(alert)
                                    HStack(spacing: 10) {
                                        PocketZapIconChip(
                                            systemImage: "exclamationmark.triangle.fill",
                                            tint: tint,
                                            size: 32
                                        )
                                        VStack(alignment: .leading, spacing: 3) {
                                            Text(budget?.name ?? "Budget")
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(PocketZapColors.text)
                                            Text(
                                                "\(PocketZapFormat.number(alert.spent, decimals: 0)) of \(PocketZapFormat.number(alert.limit, decimals: 0))"
                                            )
                                            .font(.caption2.monospacedDigit())
                                            .foregroundStyle(PocketZapColors.muted)
                                        }
                                        Spacer(minLength: 8)
                                        PocketZapBadge(
                                            "\(Int(alert.percentage.rounded()))%",
                                            tint: tint
                                        )
                                    }
                                }
                                Button("Open budgets", action: onOpenBudgets)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(PocketZapColors.accent)
                            }
                        }
                    }

                    if !model.upcomingRecurring.isEmpty {
                        PocketZapCard {
                            VStack(alignment: .leading, spacing: 10) {
                                PocketZapSectionHeader(
                                    "Upcoming",
                                    subtitle: "Recurring entries in the next 30 days",
                                    eyebrow: "Schedule"
                                )
                                ForEach(model.upcomingRecurring.prefix(8)) { rule in
                                    HStack(spacing: 10) {
                                        PocketZapIconChip(
                                            systemImage: "arrow.triangle.2.circlepath",
                                            tint: PocketZapColors.zap,
                                            size: 32
                                        )
                                        VStack(alignment: .leading, spacing: 3) {
                                            Text(rule.name.isEmpty ? rule.type.capitalized : rule.name)
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(PocketZapColors.text)
                                                .lineLimit(1)
                                            Text(PocketZapFormat.dateTime(ms: rule.nextDue))
                                                .font(.caption2)
                                                .foregroundStyle(PocketZapColors.muted)
                                        }
                                        Spacer(minLength: 8)
                                        Text(PocketZapFormat.amount(rule.amount, currency: model.primaryCurrency))
                                            .font(.caption.weight(.semibold).monospacedDigit())
                                            .foregroundStyle(PocketZapColors.text2)
                                    }
                                }
                            }
                        }
                    }

                    if let sync = model.syncStatus {
                        PocketZapCard {
                            HStack(spacing: 10) {
                                Circle()
                                    .fill(sync.online == true ? PocketZapColors.income : PocketZapColors.muted)
                                    .frame(width: 8, height: 8)
                                Text(sync.online == true ? "Nostr online" : "Nostr offline")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(PocketZapColors.text)
                                Spacer()
                                Text("\(sync.pending ?? 0) pending")
                                    .font(.caption.monospacedDigit())
                                    .foregroundStyle(PocketZapColors.muted)
                            }
                        }
                    }

                    Button("Settings", action: onOpenSettings)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(PocketZapColors.accent)
                }
                .padding(PocketZapSpacing.lg)
            }
            .background(PocketZapColors.bg)
            .navigationTitle("Notifications")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }

    private func alertTint(_ alert: BudgetProgressDTO) -> Color {
        switch alert.health {
        case "danger", "over_budget": return PocketZapColors.expense
        case "warning": return PocketZapColors.zap
        default: return PocketZapColors.income
        }
    }
}
