import Foundation

/// One JSON request/response facade over the shared Rust engine.
///
/// Every native feature is implemented through the single C ABI function
/// `pocketzap_invoke(const PocketZapCore*, const char*)`. This protocol exposes
/// the raw dispatcher plus typed convenience methods mirroring
/// `docs/native-ffi-contract.md`.
public protocol PocketZapCoreClient: Sendable {
    /// Whether the underlying Rust core could be loaded. When `false` the app
    /// renders an empty read-only state instead of duplicating ledger logic.
    var isAvailable: Bool { get async }

    /// Raw JSON dispatcher.
    /// - Parameters:
    ///   - method: e.g. `"transactions.upsert"`.
    ///   - params: JSON-compatible object.
    /// - Returns: The `data` field of a successful `{"ok":true,"data":...}` response.
    func invoke(method: String, params: sending [String: Any]) async throws -> sending Any
}

// MARK: - Typed conveniences

public extension PocketZapCoreClient {
    // Dashboard ---------------------------------------------------------------

    func dashboardSnapshot(periodStartMs: Int64, periodEndMs: Int64) async throws -> DashboardSnapshotDTO {
        try await invokeDecoded(
            DashboardSnapshotDTO.self,
            method: "dashboard.snapshot",
            params: ["periodStartMs": periodStartMs, "periodEndMs": periodEndMs]
        )
    }

    // Accounts ----------------------------------------------------------------

    func listAccounts() async throws -> [LedgerAccountDTO] {
        try await invokeDecoded([LedgerAccountDTO].self, method: "accounts.list")
    }

    func fetchProfile() async throws -> ProfileMetadataDTO {
        try await invokeDecoded(ProfileMetadataDTO.self, method: "profile.fetch")
    }

    func publishProfile(_ profile: ProfileMetadataDTO) async throws -> ProfilePublishResultDTO {
        try await invokeDecoded(
            ProfilePublishResultDTO.self,
            method: "profile.publish",
            params: try zapEncode(profile)
        )
    }

    func listAccountBalances() async throws -> [AccountBalanceDTO] {
        try await invokeDecoded([AccountBalanceDTO].self, method: "accounts.balances")
    }

    func upsertAccount(_ account: LedgerAccountDTO) async throws -> LedgerAccountDTO {
        try await invokeDecoded(LedgerAccountDTO.self, method: "accounts.upsert", params: try zapEncode(account))
    }

    func setDefaultAccount(id: String) async throws -> [LedgerAccountDTO] {
        try await invokeDecoded(
            [LedgerAccountDTO].self,
            method: "accounts.setDefault",
            params: ["id": id]
        )
    }

    func deleteAccount(id: String) async throws {
        try await invokeVoid(method: "accounts.delete", params: ["id": id])
    }

    // Assets ------------------------------------------------------------------

    func listAssets() async throws -> [InvestmentAssetDTO] {
        try await invokeDecoded([InvestmentAssetDTO].self, method: "assets.list")
    }

    func listAssetPositions() async throws -> [AssetPositionDTO] {
        try await invokeDecoded([AssetPositionDTO].self, method: "assets.positions")
    }

    func upsertAsset(_ asset: InvestmentAssetDTO) async throws -> InvestmentAssetDTO {
        try await invokeDecoded(InvestmentAssetDTO.self, method: "assets.upsert", params: try zapEncode(asset))
    }

    func deleteAsset(id: String) async throws {
        try await invokeVoid(method: "assets.delete", params: ["id": id])
    }

    // Transactions ------------------------------------------------------------

    func listTransactions(
        type: String? = nil,
        category: String? = nil,
        startDate: Int64? = nil,
        endDate: Int64? = nil,
        limit: Int? = nil
    ) async throws -> [TransactionDTO] {
        var params: [String: Any] = [:]
        if let type { params["type"] = type }
        if let category { params["category"] = category }
        if let startDate { params["startDate"] = startDate }
        if let endDate { params["endDate"] = endDate }
        if let limit { params["limit"] = limit }
        return try await invokeDecoded([TransactionDTO].self, method: "transactions.list", params: params)
    }

    func upsertTransaction(_ transaction: TransactionDTO) async throws -> TransactionDTO {
        try await invokeDecoded(TransactionDTO.self, method: "transactions.upsert", params: try zapEncode(transaction))
    }

    func deleteTransaction(id: String) async throws {
        try await invokeVoid(method: "transactions.delete", params: ["id": id])
    }

    func transactionStats() async throws -> TransactionStatsDTO {
        try await invokeDecoded(TransactionStatsDTO.self, method: "transactions.stats")
    }

    func spendingByCategory(days: Int = 30) async throws -> [CategorySpendingDTO] {
        try await invokeDecoded([CategorySpendingDTO].self, method: "transactions.spendingByCategory", params: ["days": days])
    }

    func spendingTrend(days: Int = 30) async throws -> CategoryTrendDTO {
        try await invokeDecoded(CategoryTrendDTO.self, method: "transactions.spendingTrend", params: ["days": days])
    }

    // Journal -----------------------------------------------------------------

    func listJournal(
        tag: String? = nil,
        search: String? = nil,
        startDate: Int64? = nil,
        endDate: Int64? = nil,
        limit: Int? = nil
    ) async throws -> [JournalEntryDTO] {
        var params: [String: Any] = [:]
        if let tag, !tag.isEmpty { params["tag"] = tag }
        if let search, !search.isEmpty { params["search"] = search }
        if let startDate { params["startDate"] = startDate }
        if let endDate { params["endDate"] = endDate }
        if let limit { params["limit"] = limit }
        return try await invokeDecoded([JournalEntryDTO].self, method: "journal.list", params: params)
    }

    func upsertJournal(_ entry: JournalEntryDTO) async throws -> JournalEntryDTO {
        try await invokeDecoded(JournalEntryDTO.self, method: "journal.upsert", params: try zapEncode(entry))
    }

    func deleteJournal(id: String) async throws {
        try await invokeVoid(method: "journal.delete", params: ["id": id])
    }

    func journalTags() async throws -> [String: Int] {
        try await invokeDecoded([String: Int].self, method: "journal.tags")
    }

    // Categories --------------------------------------------------------------

    func listCategories() async throws -> [CategoryDTO] {
        try await invokeDecoded([CategoryDTO].self, method: "categories.list")
    }

    func upsertCategory(_ category: CategoryDTO) async throws -> CategoryDTO {
        try await invokeDecoded(CategoryDTO.self, method: "categories.upsert", params: try zapEncode(category))
    }

    func deleteCategory(id: String) async throws {
        try await invokeVoid(method: "categories.delete", params: ["id": id])
    }

    // Budgets -----------------------------------------------------------------

    func listBudgets() async throws -> [BudgetDTO] {
        try await invokeDecoded([BudgetDTO].self, method: "budgets.list")
    }

    func upsertBudget(_ budget: BudgetDTO) async throws -> BudgetDTO {
        try await invokeDecoded(BudgetDTO.self, method: "budgets.upsert", params: try zapEncode(budget))
    }

    func deleteBudget(id: String) async throws {
        try await invokeVoid(method: "budgets.delete", params: ["id": id])
    }

    func budgetProgress(id: String) async throws -> BudgetProgressDTO {
        try await invokeDecoded(BudgetProgressDTO.self, method: "budgets.progress", params: ["id": id])
    }

    func allBudgetProgress() async throws -> [BudgetProgressDTO] {
        try await invokeDecoded([BudgetProgressDTO].self, method: "budgets.allProgress")
    }

    func budgetAlerts() async throws -> [BudgetProgressDTO] {
        try await invokeDecoded([BudgetProgressDTO].self, method: "budgets.alerts")
    }

    // Recurring ---------------------------------------------------------------

    func listRecurring() async throws -> [RecurringRuleDTO] {
        try await invokeDecoded([RecurringRuleDTO].self, method: "recurring.list")
    }

    func upsertRecurring(_ rule: RecurringRuleDTO) async throws -> RecurringRuleDTO {
        try await invokeDecoded(RecurringRuleDTO.self, method: "recurring.upsert", params: try zapEncode(rule))
    }

    func deleteRecurring(id: String) async throws {
        try await invokeVoid(method: "recurring.delete", params: ["id": id])
    }

    func generateDueRecurring() async throws -> Int {
        try await invokeDecoded(Int.self, method: "recurring.generateDue")
    }

    func upcomingRecurring(days: Int = 30) async throws -> [RecurringRuleDTO] {
        try await invokeDecoded([RecurringRuleDTO].self, method: "recurring.upcoming", params: ["days": days])
    }

    func recurringStats() async throws -> RecurringStatsDTO {
        try await invokeDecoded(RecurringStatsDTO.self, method: "recurring.stats")
    }

    func preferences() async throws -> SyncedPreferencesDTO {
        try await invokeDecoded(SyncedPreferencesDTO.self, method: "preferences.get")
    }

    @discardableResult
    func savePreferences(appLang: String? = nil, hideBalances: Bool? = nil) async throws -> SyncedPreferencesDTO {
        var params: [String: Any] = [:]
        if let appLang { params["appLang"] = appLang }
        if let hideBalances { params["hideBalances"] = hideBalances }
        return try await invokeDecoded(SyncedPreferencesDTO.self, method: "preferences.save", params: params)
    }

    // Price -------------------------------------------------------------------

    func refreshPrice(currency: String) async throws -> PriceQuoteDTO {
        try await invokeDecoded(PriceQuoteDTO.self, method: "price.refresh", params: ["currency": currency])
    }

    func cachedPrices() async throws -> [PriceQuoteDTO] {
        try await invokeDecoded([PriceQuoteDTO].self, method: "price.cached")
    }

    func satsToFiat(sats: Int64, rate: Double) async throws -> Double {
        try await invokeDecoded(Double.self, method: "price.satsToFiat", params: ["sats": sats, "rate": rate])
    }

    func fiatToSats(fiat: Double, rate: Double) async throws -> Int64 {
        try await invokeDecoded(Int64.self, method: "price.fiatToSats", params: ["fiat": fiat, "rate": rate])
    }

    // Auth --------------------------------------------------------------------

    func authInfo() async throws -> AuthInfoDTO {
        try await invokeDecoded(AuthInfoDTO.self, method: "auth.info")
    }

    func generateAccount() async throws -> AuthInfoDTO {
        try await invokeDecoded(AuthInfoDTO.self, method: "auth.generate")
    }

    func importAccount(secret: String, claimGuest: Bool = true) async throws -> AuthInfoDTO {
        try await invokeDecoded(
            AuthInfoDTO.self,
            method: "auth.import",
            params: ["secret": secret, "claimGuest": claimGuest]
        )
    }

    func connectRemoteSigner(input: String, claimGuest: Bool = true) async throws -> RemoteSignerConnectDTO {
        try await invokeDecoded(
            RemoteSignerConnectDTO.self,
            method: "auth.nip46.connect",
            params: ["input": input, "claimGuest": claimGuest]
        )
    }

    func startNostrConnect() async throws -> NostrConnectStartDTO {
        try await invokeDecoded(NostrConnectStartDTO.self, method: "auth.nip46.start")
    }

    func pollNostrConnect(id: String) async throws -> NostrConnectPollDTO {
        try await invokeDecoded(
            NostrConnectPollDTO.self,
            method: "auth.nip46.poll",
            params: ["id": id]
        )
    }

    func cancelNostrConnect(id: String) async throws {
        try await invokeVoid(method: "auth.nip46.cancel", params: ["id": id])
    }

    func restoreRemoteSigner(session: String, claimGuest: Bool = true) async throws -> AuthInfoDTO {
        try await invokeDecoded(
            AuthInfoDTO.self,
            method: "auth.nip46.restore",
            params: ["session": session, "claimGuest": claimGuest]
        )
    }

    func logout() async throws {
        try await invokeVoid(method: "auth.logout")
    }

    // MARK: - Signing (NIP-98 / AI sessions)

    func signEvent(kind: UInt16, createdAt: Int64, tags: [[String]], content: String) async throws -> SignedNostrEventDTO {
        try await invokeDecoded(
            SignedNostrEventDTO.self,
            method: "auth.signEvent",
            params: ["kind": Int(kind), "created_at": createdAt, "tags": tags, "content": content]
        )
    }

    func eraseAllData() async throws {
        try await invokeVoid(method: "data.eraseAll")
    }

    // Sync --------------------------------------------------------------------

    func syncStatus() async throws -> SyncStatusDTO {
        try await invokeDecoded(SyncStatusDTO.self, method: "sync.status")
    }

    func flush() async throws -> FlushReportDTO {
        try await invokeDecoded(FlushReportDTO.self, method: "sync.flush")
    }

    func pull(full: Bool = false) async throws -> PullReportDTO {
        try await invokeDecoded(PullReportDTO.self, method: "sync.pull", params: ["full": full])
    }

    func pullZaps() async throws -> PullReportDTO {
        try await invokeDecoded(PullReportDTO.self, method: "sync.pullZaps")
    }

    func retryNow() async throws -> FlushReportDTO {
        try await invokeDecoded(FlushReportDTO.self, method: "sync.retryNow")
    }

    // Relays ------------------------------------------------------------------

    func listRelays() async throws -> [String] {
        try await invokeDecoded([String].self, method: "relays.list")
    }

    func pullNip65Relays() async throws -> [String] {
        try await invokeDecoded([String].self, method: "relays.pullNip65")
    }

    func publishNip65Relays() async throws -> ProfilePublishResultDTO {
        try await invokeDecoded(ProfilePublishResultDTO.self, method: "relays.publishNip65")
    }

    func exportTransactionsCsv() async throws -> String {
        try await invokeDecoded(String.self, method: "transactions.exportCsv")
    }

    func listGoals() async throws -> [SavingsGoalDTO] {
        try await invokeDecoded([SavingsGoalDTO].self, method: "goals.list")
    }

    func upsertGoal(_ goal: SavingsGoalDTO) async throws -> SavingsGoalDTO {
        try await invokeDecoded(SavingsGoalDTO.self, method: "goals.upsert", params: try zapEncode(goal))
    }

    func deleteGoal(id: String) async throws {
        try await invokeVoid(method: "goals.delete", params: ["id": id])
    }

    func goalProgress() async throws -> [GoalProgressDTO] {
        try await invokeDecoded([GoalProgressDTO].self, method: "goals.progress")
    }

    func netWorthSnapshot(currency: String = "USD") async throws -> NetWorthSnapshotDTO {
        try await invokeDecoded(NetWorthSnapshotDTO.self, method: "dashboard.netWorth", params: ["currency": currency])
    }

    func nwcInfo(uri: String) async throws -> NwcInfoDTO {
        try await invokeDecoded(NwcInfoDTO.self, method: "nwc.info", params: ["uri": uri])
    }

    func nwcBalanceSats(uri: String) async throws -> Int64 {
        let dto = try await invokeDecoded(NwcBalanceDTO.self, method: "nwc.balance", params: ["uri": uri])
        return dto.balanceSats
    }

    func nwcSyncTransactions(uri: String, accountId: String? = nil, limit: Int = 50) async throws -> PullReportDTO {
        var params: [String: Any] = ["uri": uri, "limit": limit]
        if let accountId, !accountId.isEmpty {
            params["accountId"] = accountId
        }
        return try await invokeDecoded(PullReportDTO.self, method: "nwc.syncTransactions", params: params)
    }

    func addRelay(url: String) async throws -> [String] {
        try await invokeDecoded([String].self, method: "relays.add", params: ["url": url])
    }

    func removeRelay(url: String) async throws -> [String] {
        try await invokeDecoded([String].self, method: "relays.remove", params: ["url": url])
    }

    func probeRelays() async throws -> [RelayProbeDTO] {
        try await invokeDecoded([RelayProbeDTO].self, method: "relays.probe")
    }
}

// MARK: - Helpers

extension PocketZapCoreClient {
    func invokeDecoded<T: Decodable>(
        _ type: T.Type,
        method: String,
        params: sending [String: Any] = [:]
    ) async throws -> T {
        let raw = try await invoke(method: method, params: params)
        let data: Data
        do {
            data = try JSONSerialization.data(withJSONObject: raw, options: [.fragmentsAllowed])
        } catch {
            throw PocketZapCoreError.decoding("response is not JSON: \(error.localizedDescription)")
        }
        do {
            return try JSONDecoder().decode(T.self, from: data)
        } catch {
            throw PocketZapCoreError.decoding("\(T.self): \(error)")
        }
    }

    func invokeVoid(method: String, params: sending [String: Any] = [:]) async throws {
        _ = try await invoke(method: method, params: params)
    }
}

/// Encode a Codable record into the JSON object shape the core expects.
func zapEncode<T: Encodable>(_ value: T) throws -> [String: Any] {
    let data: Data
    do {
        data = try JSONEncoder().encode(value)
    } catch {
        throw PocketZapCoreError.encoding(String(describing: error))
    }
    guard let object = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
        throw PocketZapCoreError.encoding("record did not encode to a JSON object")
    }
    return object
}

/// Current Unix timestamp in milliseconds.
public func zapNowMs() -> Int64 {
    Int64((Date().timeIntervalSince1970 * 1000).rounded())
}
