import Foundation
import Observation

/// Single view-model shared by the iOS and macOS apps.
///
/// Owns the `PocketZapCoreClient`, loads every screen's data, and exposes
/// mutating actions that always route through the Rust core. No ledger math is
/// performed here.
@Observable
@MainActor
public final class AppModel {
    // MARK: - Identity / availability

    public private(set) var isAvailable = true
    public private(set) var isLoading = false
    public private(set) var isLoadingSecondary = false
    public private(set) var hasLoadedDashboard = false
    public private(set) var isBusy = false
    public var errorMessage: String?

    // MARK: - State

    public private(set) var dashboard: DashboardSnapshotDTO?
    public private(set) var accounts: [LedgerAccountDTO] = []
    public private(set) var accountBalances: [AccountBalanceDTO] = []
    public private(set) var assets: [InvestmentAssetDTO] = [] {
        didSet { assetById = Dictionary(uniqueKeysWithValues: assets.map { ($0.id, $0) }) }
    }
    public private(set) var assetPositionRows: [AssetPositionDTO] = []
    public private(set) var transactions: [TransactionDTO] = [] {
        didSet {
            recentTransactions = Array(transactions.sorted { $0.createdAt > $1.createdAt }.prefix(6))
        }
    }
    public private(set) var recentTransactions: [TransactionDTO] = []
    public private(set) var stats: TransactionStatsDTO?
    public private(set) var spendingByCategory: [CategorySpendingDTO] = []
    public private(set) var spendingTrend: CategoryTrendDTO?
    public private(set) var journal: [JournalEntryDTO] = []
    public private(set) var journalTags: [String: Int] = [:]
    public private(set) var categories: [CategoryDTO] = []
    public private(set) var budgets: [BudgetDTO] = [] {
        didSet { budgetById = Dictionary(uniqueKeysWithValues: budgets.map { ($0.id, $0) }) }
    }
    public private(set) var budgetProgress: [BudgetProgressDTO] = []
    public private(set) var budgetAlerts: [BudgetProgressDTO] = []
    public private(set) var goals: [SavingsGoalDTO] = []
    public private(set) var goalProgress: [GoalProgressDTO] = []
    public private(set) var netWorth: NetWorthSnapshotDTO?
    public private(set) var recurring: [RecurringRuleDTO] = []
    public private(set) var upcomingRecurring: [RecurringRuleDTO] = []
    public private(set) var recurringStats: RecurringStatsDTO?
    public private(set) var prices: [PriceQuoteDTO] = []
    public private(set) var syncStatus: SyncStatusDTO?
    public private(set) var syncedPreferences: SyncedPreferencesDTO?
    public private(set) var relays: [String] = []
    public private(set) var relayProbes: [RelayProbeDTO] = []
    public private(set) var authInfo: AuthInfoDTO?

    public private(set) var authenticated = false
    public private(set) var owner = "guest"
    public private(set) var npub: String?

    private var budgetById: [String: BudgetDTO] = [:]
    private var assetById: [String: InvestmentAssetDTO] = [:]
    private let client: any PocketZapCoreClient
    private var didBootstrap = false
    private var autoFlushTask: Task<Void, Never>?
    private var autoAuthSyncTask: Task<Void, Never>?
    private var backgroundWarmTask: Task<Void, Never>?
    private static let autoFlushDebounceNs: UInt64 = 800_000_000
    private static let alertHealthStates: Set<String> = ["warning", "danger", "over_budget"]

    private enum ProfileCacheKey {
        static let name = "pocketzap.profileName"
        static let about = "pocketzap.profileAbout"
        static let picture = "pocketzap.profilePicture"
        static let nip05 = "pocketzap.profileNip05"
        static let lud16 = "pocketzap.profileLud16"
    }

    public init(client: any PocketZapCoreClient) {
        self.client = client
    }

    /// Preview/test model backed by the explicitly unavailable core. Screens
    /// render their empty states without duplicating ledger logic.
    public static func preview() -> AppModel {
        AppModel(client: UnavailableCoreClient(reason: "Preview mode"))
    }

    // MARK: - Derived UI helpers

    public var primaryCurrency: String {
        accounts.first(where: { $0.isDefault })?.currency
            ?? accounts.first?.currency
            ?? dashboard?.balancesByCurrency.keys.sorted().first
            ?? "SATS"
    }

    public var primaryBalance: Double {
        if let dashboard { return dashboard.primaryCashBalance }
        return dashboard?.balancesByCurrency[primaryCurrency] ?? 0
    }

    public var primaryPrice: PriceQuoteDTO? {
        prices.first(where: { $0.currency.uppercased() == primaryCurrency.uppercased() })
    }

    public var categoryLookup: [String: CategoryDTO] {
        Dictionary(uniqueKeysWithValues: categories.map { ($0.id, $0) })
    }

    public func budget(byId id: String) -> BudgetDTO? {
        budgetById[id]
    }

    public func asset(byId id: String) -> InvestmentAssetDTO? {
        assetById[id]
    }

    public func fetchProfile() async -> ProfileMetadataDTO? {
        guard requireCore() else { return nil }
        do {
            return try await client.fetchProfile()
        } catch {
            handle(error)
            return nil
        }
    }

    public func publishProfile(_ profile: ProfileMetadataDTO) async -> ProfilePublishResultDTO? {
        guard requireCore() else { return nil }
        do {
            return try await client.publishProfile(profile)
        } catch {
            handle(error)
            return nil
        }
    }

    /// Fills missing local kind 0 fields from Nostr once per account refresh.
    /// Locally saved values always win, so a publish is never overwritten by a
    /// slower relay response.
    public func refreshProfileCacheIfNeeded() async {
        guard authenticated else { return }
        let defaults = UserDefaults.standard
        let name = defaults.string(forKey: ProfileCacheKey.name) ?? ""
        let about = defaults.string(forKey: ProfileCacheKey.about) ?? ""
        let picture = defaults.string(forKey: ProfileCacheKey.picture) ?? ""
        let nip05 = defaults.string(forKey: ProfileCacheKey.nip05) ?? ""
        let lud16 = defaults.string(forKey: ProfileCacheKey.lud16) ?? ""
        let complete = !name.isEmpty && !about.isEmpty && !picture.isEmpty &&
            !nip05.isEmpty && !lud16.isEmpty
        guard !complete else { return }
        guard let remote = await fetchProfile() else { return }
        if name.isEmpty {
            defaults.set(remote.name.isEmpty ? remote.displayName : remote.name, forKey: ProfileCacheKey.name)
        }
        if about.isEmpty { defaults.set(remote.about, forKey: ProfileCacheKey.about) }
        if picture.isEmpty { defaults.set(remote.picture, forKey: ProfileCacheKey.picture) }
        if nip05.isEmpty { defaults.set(remote.nip05, forKey: ProfileCacheKey.nip05) }
        if lud16.isEmpty { defaults.set(remote.lud16, forKey: ProfileCacheKey.lud16) }
    }

    public func accountBalance(for accountId: String) -> Double? {
        accountBalances.first(where: { $0.accountId == accountId })?.balance
    }

    public func assetPosition(for assetId: String) -> AssetPositionDTO? {
        assetPositionRows.first(where: { $0.assetId == assetId })
            ?? dashboard?.assetPositions[assetId]
    }

    public func budget(for categoryId: String) -> BudgetDTO? {
        budgets.first(where: { $0.categoryId == categoryId })
    }

    public func progress(for budgetId: String) -> BudgetProgressDTO? {
        budgetProgress.first(where: { $0.budgetId == budgetId })
    }

    public func goalProgress(for goalId: String) -> GoalProgressDTO? {
        goalProgress.first(where: { $0.goalId == goalId })
    }

    public func refreshGoals() async {
        guard isAvailable else { return }
        do {
            async let g = client.listGoals()
            async let p = client.goalProgress()
            goals = try await g
            goalProgress = try await p
        } catch {
            handle(error)
        }
    }

    @discardableResult
    public func saveGoal(_ goal: SavingsGoalDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.upsertGoal(goal)
            await refreshGoals()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteGoal(_ goal: SavingsGoalDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteGoal(id: goal.id)
            await refreshGoals()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    public func refreshNetWorth(currency: String? = nil) async {
        guard isAvailable else { return }
        let target = currency ?? UserDefaults.standard.string(forKey: "pocketzap.priceCurrency") ?? primaryCurrency
        do {
            netWorth = try await client.netWorthSnapshot(currency: target)
        } catch {
            // Non-fatal: dashboard still renders cash balances if rates aren't cached yet.
        }
    }

    // MARK: - Bootstrap / refresh

    public func bootstrap() async {
        guard !didBootstrap else { return }
        didBootstrap = true
        await refreshAll()
        if authenticated {
            scheduleAuthSync()
        }
    }

    public func refreshAll() async {
        guard !isLoading else { return }
        isLoading = true
        isLoadingSecondary = true
        errorMessage = nil
        defer {
            isLoading = false
            isLoadingSecondary = false
        }

        isAvailable = await client.isAvailable
        guard isAvailable else {
            hasLoadedDashboard = true
            return
        }

        let range = Self.currentMonthRange()
        let c = client

        // Stage 1: Fetch above-the-fold Home Dashboard essentials in parallel
        // and apply in a single @MainActor batch so the hero balance, quick
        // actions, totals, and recent activity render immediately.
        async let authResult: Result<AuthInfoDTO, Error> = Self.capture { try await c.authInfo() }
        async let accountsResult: Result<[LedgerAccountDTO], Error> = Self.capture { try await c.listAccounts() }
        async let dashboardResult: Result<DashboardSnapshotDTO, Error> = Self.capture {
            try await c.dashboardSnapshot(periodStartMs: range.start, periodEndMs: range.end)
        }
        async let txResult: Result<[TransactionDTO], Error> = Self.capture { try await c.listTransactions() }
        async let pricesResult: Result<[PriceQuoteDTO], Error> = Self.capture { try await c.cachedPrices() }
        async let syncResult: Result<SyncStatusDTO, Error> = Self.capture { try await c.syncStatus() }

        let (authRes, accountsRes, dashboardRes, txRes, pricesRes, syncRes) =
            await (authResult, accountsResult, dashboardResult, txResult, pricesResult, syncResult)

        switch authRes {
        case .success(let info):
            authInfo = info
            authenticated = info.authenticated ?? false
            owner = info.owner ?? "guest"
            npub = info.npub
        case .failure(let error):
            handle(error)
        }
        if case .success(let value) = accountsRes { accounts = value }
        else if case .failure(let error) = accountsRes { handle(error) }
        if case .success(let value) = dashboardRes { dashboard = value }
        else if case .failure(let error) = dashboardRes { handle(error) }
        if case .success(let value) = txRes { transactions = value }
        else if case .failure(let error) = txRes { handle(error) }
        if case .success(let value) = pricesRes { prices = value }
        else if case .failure(let error) = pricesRes { handle(error) }
        if case .success(let value) = syncRes { syncStatus = value }
        else if case .failure(let error) = syncRes { handle(error) }
        if let prefs = try? await c.preferences() {
            syncedPreferences = prefs
        }

        hasLoadedDashboard = true

        // Stage 2: Fetch Home Dashboard analytics, budgets, assets, and alerts
        // in parallel. Derive budgetAlerts from allBudgetProgress to avoid
        // scanning all transactions twice in Rust.
        async let assetsResult: Result<[InvestmentAssetDTO], Error> = Self.capture { try await c.listAssets() }
        async let spendingResult: Result<[CategorySpendingDTO], Error> = Self.capture { try await c.spendingByCategory(days: 30) }
        async let trendResult: Result<CategoryTrendDTO, Error> = Self.capture { try await c.spendingTrend(days: 30) }
        async let budgetsResult: Result<[BudgetDTO], Error> = Self.capture { try await c.listBudgets() }
        async let progressResult: Result<[BudgetProgressDTO], Error> = Self.capture { try await c.allBudgetProgress() }
        async let upcomingResult: Result<[RecurringRuleDTO], Error> = Self.capture { try await c.upcomingRecurring(days: 30) }

        let (assetsRes, spendingRes, trendRes, budgetsRes, progressRes, upcomingRes) =
            await (assetsResult, spendingResult, trendResult, budgetsResult, progressResult, upcomingResult)

        if case .success(let value) = assetsRes { assets = value }
        else if case .failure(let error) = assetsRes { handle(error) }
        if case .success(let value) = spendingRes { spendingByCategory = value }
        else if case .failure(let error) = spendingRes { handle(error) }
        if case .success(let value) = trendRes { spendingTrend = value }
        else if case .failure(let error) = trendRes { handle(error) }
        if case .success(let value) = budgetsRes { budgets = value }
        else if case .failure(let error) = budgetsRes { handle(error) }
        if case .success(let value) = progressRes {
            budgetProgress = value
            budgetAlerts = Self.deriveBudgetAlerts(from: value)
        } else if case .failure(let error) = progressRes { handle(error) }
        if case .success(let value) = upcomingRes { upcomingRecurring = value }
        else if case .failure(let error) = upcomingRes { handle(error) }

        isLoadingSecondary = false

        // Stage 3: Warm secondary tabs (Ledger balances, Journal, Recurring,
        // Categories, Relays) in the background so Home never waits on them.
        backgroundWarmTask?.cancel()
        backgroundWarmTask = Task { [weak self] in
            guard let self else { return }
            await self.refreshSecondaryTabs()
        }
        Task { await refreshProfileCacheIfNeeded() }
    }

    private func refreshSecondaryTabs() async {
        guard isAvailable else { return }
        let c = client
        async let balancesRes: Result<[AccountBalanceDTO], Error> = Self.capture { try await c.listAccountBalances() }
        async let positionsRes: Result<[AssetPositionDTO], Error> = Self.capture { try await c.listAssetPositions() }
        async let statsRes: Result<TransactionStatsDTO, Error> = Self.capture { try await c.transactionStats() }
        async let categoriesRes: Result<[CategoryDTO], Error> = Self.capture { try await c.listCategories() }
        async let journalRes: Result<[JournalEntryDTO], Error> = Self.capture { try await c.listJournal() }
        async let tagsRes: Result<[String: Int], Error> = Self.capture { try await c.journalTags() }
        async let recurringRes: Result<[RecurringRuleDTO], Error> = Self.capture { try await c.listRecurring() }
        async let recStatsRes: Result<RecurringStatsDTO, Error> = Self.capture { try await c.recurringStats() }
        async let relaysRes: Result<[String], Error> = Self.capture { try await c.listRelays() }

        let (bal, pos, st, cat, jr, tags, rec, rStats, rel) = await (
            balancesRes, positionsRes, statsRes, categoriesRes,
            journalRes, tagsRes, recurringRes, recStatsRes, relaysRes
        )
        guard !Task.isCancelled else { return }

        if case .success(let v) = bal { accountBalances = v }
        if case .success(let v) = pos { assetPositionRows = v }
        if case .success(let v) = st { stats = v }
        if case .success(let v) = cat { categories = v }
        if case .success(let v) = jr { journal = v }
        if case .success(let v) = tags { journalTags = v }
        if case .success(let v) = rec { recurring = v }
        if case .success(let v) = rStats { recurringStats = v }
        if case .success(let v) = rel { relays = v }
    }

    private static func deriveBudgetAlerts(from progress: [BudgetProgressDTO]) -> [BudgetProgressDTO] {
        progress
            .filter { alertHealthStates.contains($0.health) }
            .sorted { $0.percentage > $1.percentage }
    }

    private static func capture<T: Sendable>(_ work: @Sendable () async throws -> T) async -> Result<T, Error> {
        do {
            return .success(try await work())
        } catch {
            return .failure(error)
        }
    }

    public func clearError() {
        errorMessage = nil
    }

    // MARK: - Loading sections

    public func refreshAuth() async {
        guard isAvailable else { return }
        do {
            let info = try await client.authInfo()
            authInfo = info
            authenticated = info.authenticated ?? false
            owner = info.owner ?? "guest"
            npub = info.npub
        } catch {
            handle(error)
        }
    }

    public func refreshAccounts() async {
        guard isAvailable else { return }
        let c = client
        async let accRes: Result<[LedgerAccountDTO], Error> = Self.capture { try await c.listAccounts() }
        async let balRes: Result<[AccountBalanceDTO], Error> = Self.capture { try await c.listAccountBalances() }
        let (acc, bal) = await (accRes, balRes)
        if case .success(let v) = acc { accounts = v } else if case .failure(let e) = acc { handle(e) }
        if case .success(let v) = bal { accountBalances = v } else if case .failure(let e) = bal { handle(e) }
    }

    public func refreshAssets() async {
        guard isAvailable else { return }
        let c = client
        async let aRes: Result<[InvestmentAssetDTO], Error> = Self.capture { try await c.listAssets() }
        async let pRes: Result<[AssetPositionDTO], Error> = Self.capture { try await c.listAssetPositions() }
        let (a, p) = await (aRes, pRes)
        if case .success(let v) = a { assets = v } else if case .failure(let e) = a { handle(e) }
        if case .success(let v) = p { assetPositionRows = v } else if case .failure(let e) = p { handle(e) }
    }

    public func refreshDashboard() async {
        guard isAvailable else { return }
        let range = Self.currentMonthRange()
        let c = client
        async let dRes: Result<DashboardSnapshotDTO, Error> = Self.capture {
            try await c.dashboardSnapshot(periodStartMs: range.start, periodEndMs: range.end)
        }
        async let stRes: Result<TransactionStatsDTO, Error> = Self.capture { try await c.transactionStats() }
        async let spRes: Result<[CategorySpendingDTO], Error> = Self.capture { try await c.spendingByCategory(days: 30) }
        async let trRes: Result<CategoryTrendDTO, Error> = Self.capture { try await c.spendingTrend(days: 30) }
        let (d, st, sp, tr) = await (dRes, stRes, spRes, trRes)
        if case .success(let v) = d { dashboard = v } else if case .failure(let e) = d { handle(e) }
        if case .success(let v) = st { stats = v } else if case .failure(let e) = st { handle(e) }
        if case .success(let v) = sp { spendingByCategory = v } else if case .failure(let e) = sp { handle(e) }
        if case .success(let v) = tr { spendingTrend = v } else if case .failure(let e) = tr { handle(e) }
    }

    public func refreshTransactions() async {
        guard isAvailable else { return }
        do { transactions = try await client.listTransactions() } catch { handle(error) }
    }

    public func refreshJournal() async {
        guard isAvailable else { return }
        do { journal = try await client.listJournal() } catch { handle(error) }
        do { journalTags = try await client.journalTags() } catch { handle(error) }
    }

    public func refreshCategories() async {
        guard isAvailable else { return }
        do { categories = try await client.listCategories() } catch { handle(error) }
    }

    public func refreshBudgets() async {
        guard isAvailable else { return }
        let c = client
        async let bRes: Result<[BudgetDTO], Error> = Self.capture { try await c.listBudgets() }
        async let pRes: Result<[BudgetProgressDTO], Error> = Self.capture { try await c.allBudgetProgress() }
        let (budgetsResult, progressResult) = await (bRes, pRes)
        if case .success(let value) = budgetsResult { budgets = value }
        else if case .failure(let error) = budgetsResult { handle(error) }
        if case .success(let value) = progressResult {
            budgetProgress = value
            budgetAlerts = Self.deriveBudgetAlerts(from: value)
        } else if case .failure(let error) = progressResult { handle(error) }
    }

    public func refreshRecurring() async {
        guard isAvailable else { return }
        let c = client
        async let rRes: Result<[RecurringRuleDTO], Error> = Self.capture { try await c.listRecurring() }
        async let uRes: Result<[RecurringRuleDTO], Error> = Self.capture { try await c.upcomingRecurring(days: 30) }
        async let sRes: Result<RecurringStatsDTO, Error> = Self.capture { try await c.recurringStats() }
        let (r, u, s) = await (rRes, uRes, sRes)
        if case .success(let v) = r { recurring = v } else if case .failure(let e) = r { handle(e) }
        if case .success(let v) = u { upcomingRecurring = v } else if case .failure(let e) = u { handle(e) }
        if case .success(let v) = s { recurringStats = v } else if case .failure(let e) = s { handle(e) }
    }

    public func refreshPrice() async {
        guard isAvailable else { return }
        do { prices = try await client.cachedPrices() } catch { handle(error) }
    }

    public func refreshSync() async {
        guard isAvailable else { return }
        do { syncStatus = try await client.syncStatus() } catch { handle(error) }
    }

    public func refreshRelays() async {
        guard isAvailable else { return }
        do { relays = try await client.listRelays() } catch { handle(error) }
    }

    public func fetchSyncedPreferences() async -> SyncedPreferencesDTO? {
        guard isAvailable else { return nil }
        return try? await client.preferences()
    }

    public func saveSyncedPreferences(appLang: String? = nil, hideBalances: Bool? = nil) async {
        guard isAvailable else { return }
        do {
            syncedPreferences = try await client.savePreferences(appLang: appLang, hideBalances: hideBalances)
            scheduleAutoFlush()
        } catch {
            handle(error)
        }
    }

    // MARK: - Ledger mutations

    @discardableResult
    public func saveTransaction(_ transaction: TransactionDTO) async -> Bool {
        guard requireCore() else { return false }
        isBusy = true
        defer { isBusy = false }
        do {
            _ = try await client.upsertTransaction(transaction)
            await refreshAfterLedgerChange()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteTransaction(_ transaction: TransactionDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteTransaction(id: transaction.id)
            await refreshAfterLedgerChange()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func saveAccount(_ account: LedgerAccountDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.upsertAccount(account)
            await refreshAccounts()
            await refreshDashboard()
            await refreshTransactions()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    public func setDefaultAccount(_ account: LedgerAccountDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.setDefaultAccount(id: account.id)
            await refreshAccounts()
            await refreshDashboard()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteAccount(_ account: LedgerAccountDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteAccount(id: account.id)
            await refreshAccounts()
            await refreshDashboard()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func saveAsset(_ asset: InvestmentAssetDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.upsertAsset(asset)
            async let a: Void = refreshAssets()
            async let d: Void = refreshDashboard()
            _ = await (a, d)
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteAsset(_ asset: InvestmentAssetDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteAsset(id: asset.id)
            async let a: Void = refreshAssets()
            async let d: Void = refreshDashboard()
            _ = await (a, d)
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    // MARK: - Journal mutations

    @discardableResult
    public func saveJournal(_ entry: JournalEntryDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.upsertJournal(entry)
            await refreshJournal()
            await refreshSync()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteJournal(_ entry: JournalEntryDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteJournal(id: entry.id)
            await refreshJournal()
            await refreshSync()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    // MARK: - Categories

    @discardableResult
    public func saveCategory(_ category: CategoryDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.upsertCategory(category)
            async let c: Void = refreshCategories()
            async let d: Void = refreshDashboard()
            _ = await (c, d)
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteCategory(_ category: CategoryDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteCategory(id: category.id)
            async let c: Void = refreshCategories()
            async let d: Void = refreshDashboard()
            _ = await (c, d)
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    // MARK: - Budgets

    @discardableResult
    public func saveBudget(_ budget: BudgetDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.upsertBudget(budget)
            await refreshBudgets()
            await refreshDashboard()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteBudget(_ budget: BudgetDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteBudget(id: budget.id)
            await refreshBudgets()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    // MARK: - Recurring

    @discardableResult
    public func saveRecurring(_ rule: RecurringRuleDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.upsertRecurring(rule)
            await refreshRecurring()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func deleteRecurring(_ rule: RecurringRuleDTO) async -> Bool {
        guard requireCore() else { return false }
        do {
            try await client.deleteRecurring(id: rule.id)
            await refreshRecurring()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func generateDueRecurring() async -> Bool {
        guard requireCore() else { return false }
        do {
            let generated = try await client.generateDueRecurring()
            await refreshRecurring()
            await refreshAfterLedgerChange()
            if generated > 0 {
                scheduleAutoFlush()
            } else {
                errorMessage = nil
            }
            return true
        } catch {
            handle(error)
            return false
        }
    }

    // MARK: - Price

    @discardableResult
    public func refreshRate(currency: String) async -> Bool {
        guard requireCore() else { return false }
        do {
            let quote = try await client.refreshPrice(currency: currency)
            if let index = prices.firstIndex(where: { $0.currency == quote.currency }) {
                prices[index] = quote
            } else {
                prices.append(quote)
            }
            return true
        } catch {
            handle(error)
            return false
        }
    }

    public func satsToFiat(sats: Int64, rate: Double) async -> Double? {
        do { return try await client.satsToFiat(sats: sats, rate: rate) } catch { handle(error); return nil }
    }

    public func fiatToSats(fiat: Double, rate: Double) async -> Int64? {
        do { return try await client.fiatToSats(fiat: fiat, rate: rate) } catch { handle(error); return nil }
    }

    // MARK: - Auth

    /// Sign a Nostr event through the Rust core. Used by AI authentication and
    /// NIP-98 request headers; the secret never leaves the core/vault.
    public func signEvent(
        kind: UInt16,
        createdAt: Int64,
        tags: [[String]],
        content: String
    ) async throws -> SignedNostrEventDTO {
        try await client.signEvent(kind: kind, createdAt: createdAt, tags: tags, content: content)
    }

    public func signIn(secret: String) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.importAccount(secret: secret, claimGuest: true)
            await refreshAuth()
            await refreshAll()
            if authenticated { scheduleAuthSync() }
            return authenticated
        } catch {
            handle(error)
            return false
        }
    }

    public func createAccount() async -> AuthInfoDTO? {
        guard requireCore() else { return nil }
        do {
            let info = try await client.generateAccount()
            await refreshAuth()
            await refreshAll()
            if authenticated { scheduleAuthSync() }
            return info
        } catch {
            handle(error)
            return nil
        }
    }

    public func connectRemoteSigner(input: String) async -> RemoteSignerConnectDTO? {
        guard requireCore() else { return nil }
        do {
            let result = try await client.connectRemoteSigner(input: input)
            await refreshAuth()
            await refreshAll()
            if authenticated { scheduleAuthSync() }
            return result
        } catch {
            handle(error)
            return nil
        }
    }

    public func startNostrConnect() async -> NostrConnectStartDTO? {
        guard requireCore() else { return nil }
        do {
            return try await client.startNostrConnect()
        } catch {
            handle(error)
            return nil
        }
    }

    public func pollNostrConnect(id: String) async -> NostrConnectPollDTO? {
        guard requireCore() else { return nil }
        do {
            let result = try await client.pollNostrConnect(id: id)
            if result.status == "connected" {
                await refreshAuth()
                await refreshAll()
                if authenticated { scheduleAuthSync() }
            }
            return result
        } catch {
            handle(error)
            return nil
        }
    }

    public func cancelNostrConnect(id: String) async {
        guard requireCore() else { return }
        do {
            try await client.cancelNostrConnect(id: id)
        } catch {
            handle(error)
        }
    }

    public func restoreRemoteSigner(session: String) async -> Bool {
        guard requireCore() else { return false }
        do {
            _ = try await client.restoreRemoteSigner(session: session)
            await refreshAuth()
            await refreshAll()
            if authenticated { scheduleAuthSync() }
            return authenticated
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func logout() async -> Bool {
        guard requireCore() else { return false }
        cancelAutoSync()
        do {
            try await client.logout()
            await refreshAuth()
            await refreshAll()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    /// Erase every local record, cached value, relay override, and the signer.
    /// Callers must also wipe the platform secret vault.
    @discardableResult
    public func eraseAllData() async -> Bool {
        guard requireCore() else { return false }
        cancelAutoSync()
        do {
            try await client.eraseAllData()
            await refreshAuth()
            await refreshAll()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    // MARK: - Relays

    // MARK: - Encrypted backup

    /// Export every owned record as a NIP-04 self-encrypted backup document.
    public func exportBackupCiphertext() async -> String? {
        guard requireCore() else { return nil }
        do {
            let value = try await client.invoke(method: "backup.export", params: [:])
            guard let object = value as? [String: Any],
                  let ciphertext = object["ciphertext"] as? String
            else {
                errorMessage = "Backup export returned an unexpected response."
                return nil
            }
            return ciphertext
        } catch {
            handle(error)
            return nil
        }
    }

    /// Restore a backup produced by `exportBackupCiphertext()`.
    @discardableResult
    public func importBackup(_ ciphertext: String) async -> Bool {
        guard requireCore() else { return false }
        let trimmed = ciphertext.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return false }
        do {
            _ = try await client.invoke(method: "backup.import", params: ["ciphertext": trimmed])
            await refreshAll()
            scheduleAutoFlush()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func addRelay(url: String) async -> Bool {
        guard requireCore() else { return false }
        do {
            relays = try await client.addRelay(url: url)
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func removeRelay(url: String) async -> Bool {
        guard requireCore() else { return false }
        do {
            relays = try await client.removeRelay(url: url)
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func probeRelays() async -> Bool {
        guard requireCore() else { return false }
        do {
            relayProbes = try await client.probeRelays()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func pullNip65Relays() async -> Bool {
        guard requireCore() else { return false }
        do {
            relays = try await client.pullNip65Relays()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    public func exportTransactionsCsv() async -> String? {
        guard requireCore() else { return nil }
        do {
            return try await client.exportTransactionsCsv()
        } catch {
            handle(error)
            return nil
        }
    }

    public func nwcInfo(uri: String) async -> NwcInfoDTO? {
        guard requireCore() else { return nil }
        do {
            return try await client.nwcInfo(uri: uri)
        } catch {
            handle(error)
            return nil
        }
    }

    public func nwcBalanceSats(uri: String) async -> Int64? {
        guard requireCore() else { return nil }
        do {
            return try await client.nwcBalanceSats(uri: uri)
        } catch {
            handle(error)
            return nil
        }
    }

    public func nwcSyncTransactions(uri: String, accountId: String? = nil) async -> PullReportDTO? {
        guard requireCore() else { return nil }
        do {
            let satsAccountId = accountId ?? accounts.first(where: { $0.currency == "SATS" })?.id
            let report = try await client.nwcSyncTransactions(uri: uri, accountId: satsAccountId)
            if (report.merged ?? 0) > 0 {
                await refreshAfterLedgerChange()
                scheduleAutoFlush()
            }
            return report
        } catch {
            handle(error)
            return nil
        }
    }

    // MARK: - Sync

    @discardableResult
    public func flush() async -> Bool {
        guard requireCore() else { return false }
        isBusy = true
        defer { isBusy = false }
        do {
            let report = try await client.flush()
            await refreshSync()
            await refreshTransactions()
            return report.error?.isEmpty ?? true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func pull() async -> Bool {
        guard requireCore() else { return false }
        isBusy = true
        defer { isBusy = false }
        do {
            let report = try await client.pull(full: true)
            await refreshAll()
            return report.error?.isEmpty ?? true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func pullZaps() async -> Bool {
        guard requireCore() else { return false }
        isBusy = true
        defer { isBusy = false }
        do {
            let report = try await client.pullZaps()
            await refreshAfterLedgerChange()
            return report.error?.isEmpty ?? true
        } catch {
            handle(error)
            return false
        }
    }

    @discardableResult
    public func retrySync() async -> Bool {
        guard requireCore() else { return false }
        isBusy = true
        defer { isBusy = false }
        do {
            _ = try await client.retryNow()
            await refreshSync()
            return true
        } catch {
            handle(error)
            return false
        }
    }

    private var lastForegroundSyncAt: Date = .distantPast
    private static let foregroundSyncMinInterval: TimeInterval = 120

    /// Throttled incremental sync when the app becomes active again.
    public func syncOnForegroundIfNeeded() {
        guard isAvailable, authenticated else { return }
        let now = Date()
        guard now.timeIntervalSince(lastForegroundSyncAt) >= Self.foregroundSyncMinInterval else { return }
        lastForegroundSyncAt = now
        scheduleAuthSync()
    }

    // MARK: - Internals

    private func scheduleAutoFlush() {
        guard isAvailable, authenticated else { return }
        autoFlushTask?.cancel()
        autoFlushTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: Self.autoFlushDebounceNs)
            guard !Task.isCancelled, let self, self.isAvailable, self.authenticated else { return }
            _ = try? await self.client.flush()
            guard !Task.isCancelled else { return }
            await self.refreshSync()
        }
    }

    private func scheduleAuthSync() {
        guard isAvailable, authenticated else { return }
        autoAuthSyncTask?.cancel()
        autoAuthSyncTask = Task { [weak self] in
            guard let self, self.isAvailable, self.authenticated else { return }
            _ = try? await self.client.flush()
            let pullReport = try? await self.client.pull(full: false)
            let zapsReport = try? await self.client.pullZaps()
            guard !Task.isCancelled else { return }
            let totalMerged = (pullReport?.merged ?? 0) + (zapsReport?.merged ?? 0)
            if totalMerged > 0 {
                await self.refreshAll()
            } else {
                await self.refreshSync()
            }
        }
    }

    private func cancelAutoSync() {
        autoFlushTask?.cancel()
        autoFlushTask = nil
        autoAuthSyncTask?.cancel()
        autoAuthSyncTask = nil
    }

    private func refreshAfterLedgerChange() async {
        async let a: Void = refreshAccounts()
        async let asst: Void = refreshAssets()
        async let d: Void = refreshDashboard()
        async let tx: Void = refreshTransactions()
        async let b: Void = refreshBudgets()
        async let s: Void = refreshSync()
        _ = await (a, asst, d, tx, b, s)
    }

    private func requireCore() -> Bool {
        if !isAvailable {
            errorMessage = "The shared Rust core is unavailable."
            return false
        }
        return true
    }

    private func handle(_ error: Error) {
        if let localized = error as? LocalizedError, let description = localized.errorDescription {
            errorMessage = description
        } else {
            errorMessage = error.localizedDescription
        }
    }

    static func currentMonthRange(now: Date = Date()) -> (start: Int64, end: Int64) {
        let calendar = Calendar(identifier: .gregorian)
        let components = calendar.dateComponents([.year, .month], from: now)
        let start = calendar.date(from: components) ?? now
        let end = calendar.date(byAdding: .month, value: 1, to: start) ?? now
        return (Int64(start.timeIntervalSince1970 * 1000), Int64(end.timeIntervalSince1970 * 1000))
    }
}
