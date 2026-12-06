package space.bitos.pocketzap.core.rustbridge

import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

fun newRecordId(prefix: String): String =
    "${prefix}_${System.currentTimeMillis()}_${Random.nextInt(100_000, 999_999)}"

/**
 * Thin suspend wrapper over the Rust contract. Reads return typed DTOs, or
 * empty/default values when the native library is missing; writes fail loudly.
 * No ledger behaviour is re-implemented in Kotlin.
 */
class PocketZapRepository(private val core: RustCore = RustCore) {

    val isCoreAvailable: Boolean get() = core.available
    val coreLoadError: String? get() = core.loadError
    val abiVersion: Int get() = core.abiVersion

    // ---- Core / auth -----------------------------------------------------

    suspend fun coreStatus(): CoreStatus =
        call("core.status", JsonObject(emptyMap()), CoreStatus.serializer(), CoreStatus())

    suspend fun authInfo(): AuthInfo =
        call("auth.info", JsonObject(emptyMap()), AuthInfo.serializer(), AuthInfo())

    suspend fun generateAccount(): AuthCredentials =
        callWrite("auth.generate", JsonObject(emptyMap()), AuthCredentials.serializer()).also {
            AutoSyncCoordinator.triggerAuthSync(core)
        }

    suspend fun importAccount(secret: String, claimGuest: Boolean = true): AuthCredentials {
        val params = buildJsonObject {
            put("secret", secret)
            put("claimGuest", claimGuest)
        }
        return callWrite("auth.import", params, AuthCredentials.serializer()).also {
            AutoSyncCoordinator.triggerAuthSync(core)
        }
    }

    suspend fun connectRemoteSigner(input: String, claimGuest: Boolean = true): RemoteSignerConnect {
        val params = buildJsonObject {
            put("input", input)
            put("claimGuest", claimGuest)
        }
        return callWrite("auth.nip46.connect", params, RemoteSignerConnect.serializer()).also {
            AutoSyncCoordinator.triggerAuthSync(core)
        }
    }

    suspend fun startNostrConnect(): NostrConnectStart =
        callWrite("auth.nip46.start", JsonObject(emptyMap()), NostrConnectStart.serializer())

    suspend fun pollNostrConnect(id: String): NostrConnectPoll {
        val params = buildJsonObject { put("id", id) }
        return callWrite("auth.nip46.poll", params, NostrConnectPoll.serializer()).also {
            if (it.status == "connected") {
                AutoSyncCoordinator.triggerAuthSync(core)
            }
        }
    }

    suspend fun cancelNostrConnect(id: String) {
        unitCall("auth.nip46.cancel", buildJsonObject { put("id", id) })
    }

    suspend fun restoreRemoteSigner(session: String, claimGuest: Boolean = true): AuthCredentials {
        val params = buildJsonObject {
            put("session", session)
            put("claimGuest", claimGuest)
        }
        return callWrite("auth.nip46.restore", params, AuthCredentials.serializer()).also {
            AutoSyncCoordinator.triggerAuthSync(core)
        }
    }

    suspend fun logout() {
        AutoSyncCoordinator.cancelPending()
        unitCall("auth.logout", JsonObject(emptyMap()))
        notifyDataChanged()
    }

    suspend fun eraseAllData() {
        AutoSyncCoordinator.cancelPending()
        unitCall("data.eraseAll", JsonObject(emptyMap()))
        notifyDataChanged()
    }

    suspend fun signEvent(
        kind: Int,
        createdAt: Long,
        tags: List<List<String>>,
        content: String,
    ): JsonObject {
        val params = buildJsonObject {
            put("kind", kind)
            put("createdAt", createdAt)
            put("tags", core.json.encodeToJsonElement(tags))
            put("content", content)
        }
        return withContext(Dispatchers.IO) {
            if (!core.available) throw RustCoreException(JnaPocketZapCoreBridge.FALLBACK_ERROR)
            core.invoke("auth.signEvent", params, JsonObject.serializer())
        }
    }

    suspend fun encrypt(recipient: String, plaintext: String, scheme: String = "nip04"): String {
        val params = buildJsonObject {
            put("recipient", recipient)
            put("plaintext", plaintext)
            put("scheme", scheme)
        }
        return callWrite("auth.encrypt", params, String.serializer())
    }

    suspend fun decrypt(sender: String, ciphertext: String, scheme: String = "nip04"): String {
        val params = buildJsonObject {
            put("sender", sender)
            put("ciphertext", ciphertext)
            put("scheme", scheme)
        }
        return callWrite("auth.decrypt", params, String.serializer())
    }

    // ---- Relays ----------------------------------------------------------

    suspend fun relays(): List<String> =
        call("relays.list", JsonObject(emptyMap()), ListSerializer(String.serializer()), emptyList())

    suspend fun addRelay(url: String): List<String> {
        val params = buildJsonObject { put("url", url) }
        return callWrite("relays.add", params, ListSerializer(String.serializer()))
    }

    suspend fun removeRelay(url: String): List<String> {
        val params = buildJsonObject { put("url", url) }
        return callWrite("relays.remove", params, ListSerializer(String.serializer()))
    }

    suspend fun probeRelays(): List<RelayStatus> =
        callWrite(
            "relays.probe",
            JsonObject(emptyMap()),
            ListSerializer(RelayStatus.serializer()),
        )

    // ---- Dashboard -------------------------------------------------------

    suspend fun dashboardSnapshot(periodStartMs: Long, periodEndMs: Long): DashboardSnapshot {
        val params = buildJsonObject {
            put("periodStartMs", periodStartMs)
            put("periodEndMs", periodEndMs)
        }
        return call("dashboard.snapshot", params, DashboardSnapshot.serializer(), DashboardSnapshot())
    }

    // ---- Accounts --------------------------------------------------------

    suspend fun accounts(): List<LedgerAccount> =
        call(
            "accounts.list",
            JsonObject(emptyMap()),
            ListSerializer(LedgerAccount.serializer()),
            emptyList(),
        )

    suspend fun upsertAccount(account: LedgerAccount): LedgerAccount {
        val params = core.json.encodeToJsonElement(LedgerAccount.serializer(), account).jsonObject
        return callSyncedWrite("accounts.upsert", params, LedgerAccount.serializer())
    }

    suspend fun setDefaultAccount(id: String): List<LedgerAccount> =
        callSyncedWrite(
            "accounts.setDefault",
            buildJsonObject { put("id", id) },
            ListSerializer(LedgerAccount.serializer()),
        )

    suspend fun deleteAccount(id: String) {
        syncedUnitCall("accounts.delete", buildJsonObject { put("id", id) })
    }

    suspend fun accountBalances(): List<AccountBalance> =
        call(
            "accounts.balances",
            JsonObject(emptyMap()),
            ListSerializer(AccountBalance.serializer()),
            emptyList(),
        )

    suspend fun fetchProfile(): ProfileMetadata =
        call(
            "profile.fetch",
            JsonObject(emptyMap()),
            ProfileMetadata.serializer(),
            ProfileMetadata(),
        )

    suspend fun publishProfile(profile: ProfileMetadata): ProfilePublishResult {
        val params = core.json.encodeToJsonElement(ProfileMetadata.serializer(), profile).jsonObject
        return callWrite("profile.publish", params, ProfilePublishResult.serializer())
    }

    // ---- Assets ----------------------------------------------------------

    suspend fun assets(): List<InvestmentAsset> =
        call(
            "assets.list",
            JsonObject(emptyMap()),
            ListSerializer(InvestmentAsset.serializer()),
            emptyList(),
        )

    suspend fun upsertAsset(asset: InvestmentAsset): InvestmentAsset {
        val params = core.json.encodeToJsonElement(InvestmentAsset.serializer(), asset).jsonObject
        return callSyncedWrite("assets.upsert", params, InvestmentAsset.serializer())
    }

    suspend fun deleteAsset(id: String) {
        syncedUnitCall("assets.delete", buildJsonObject { put("id", id) })
    }

    suspend fun assetPositions(): List<AssetPosition> =
        call(
            "assets.positions",
            JsonObject(emptyMap()),
            ListSerializer(AssetPosition.serializer()),
            emptyList(),
        )

    // ---- Transactions ----------------------------------------------------

    suspend fun transactions(
        type: String? = null,
        category: String? = null,
        startDate: Long? = null,
        endDate: Long? = null,
        limit: Int? = null,
    ): List<Transaction> {
        val params = buildJsonObject {
            type?.let { put("type", it) }
            category?.let { put("category", it) }
            startDate?.let { put("startDate", it) }
            endDate?.let { put("endDate", it) }
            limit?.let { put("limit", it) }
        }
        return call(
            "transactions.list",
            params,
            ListSerializer(Transaction.serializer()),
            emptyList(),
        )
    }

    suspend fun upsertTransaction(transaction: Transaction): Transaction {
        val params = core.json.encodeToJsonElement(Transaction.serializer(), transaction).jsonObject
        return callSyncedWrite("transactions.upsert", params, Transaction.serializer())
    }

    suspend fun deleteTransaction(id: String) {
        syncedUnitCall("transactions.delete", buildJsonObject { put("id", id) })
    }

    suspend fun transactionStats(): Stats =
        call("transactions.stats", JsonObject(emptyMap()), Stats.serializer(), Stats())

    suspend fun spendingByCategory(days: Int = 30): List<CategorySpending> {
        val params = buildJsonObject { put("days", days) }
        return call(
            "transactions.spendingByCategory",
            params,
            ListSerializer(CategorySpending.serializer()),
            emptyList(),
        )
    }

    suspend fun categoryTrends(categoryId: String, days: Int = 30): CategoryTrend {
        val params = buildJsonObject {
            put("categoryId", categoryId)
            put("days", days)
        }
        return call("transactions.categoryTrends", params, CategoryTrend.serializer(), CategoryTrend())
    }

    suspend fun spendingTrend(days: Int = 30): CategoryTrend {
        val params = buildJsonObject { put("days", days) }
        return call("transactions.spendingTrend", params, CategoryTrend.serializer(), CategoryTrend())
    }

    // ---- Journal ---------------------------------------------------------

    suspend fun journal(
        tag: String? = null,
        search: String? = null,
        startDate: Long? = null,
        endDate: Long? = null,
        limit: Int? = null,
    ): List<JournalEntry> {
        val params = buildJsonObject {
            tag?.let { put("tag", it) }
            search?.let { put("search", it) }
            startDate?.let { put("startDate", it) }
            endDate?.let { put("endDate", it) }
            limit?.let { put("limit", it) }
        }
        return call(
            "journal.list",
            params,
            ListSerializer(JournalEntry.serializer()),
            emptyList(),
        )
    }

    suspend fun upsertJournal(entry: JournalEntry): JournalEntry {
        val params = core.json.encodeToJsonElement(JournalEntry.serializer(), entry).jsonObject
        return callSyncedWrite("journal.upsert", params, JournalEntry.serializer())
    }

    suspend fun deleteJournal(id: String) {
        syncedUnitCall("journal.delete", buildJsonObject { put("id", id) })
    }

    suspend fun journalTags(): Map<String, Int> =
        call(
            "journal.tags",
            JsonObject(emptyMap()),
            MapSerializer(String.serializer(), Int.serializer()),
            emptyMap(),
        )

    // ---- Categories ------------------------------------------------------

    suspend fun categories(): List<Category> =
        call(
            "categories.list",
            JsonObject(emptyMap()),
            ListSerializer(Category.serializer()),
            emptyList(),
        )

    suspend fun upsertCategory(category: Category): Category {
        val params = core.json.encodeToJsonElement(Category.serializer(), category).jsonObject
        return callSyncedWrite("categories.upsert", params, Category.serializer())
    }

    suspend fun deleteCategory(id: String) {
        syncedUnitCall("categories.delete", buildJsonObject { put("id", id) })
    }

    // ---- Budgets ---------------------------------------------------------

    suspend fun budgets(): List<Budget> =
        call("budgets.list", JsonObject(emptyMap()), ListSerializer(Budget.serializer()), emptyList())

    suspend fun upsertBudget(budget: Budget): Budget {
        val params = core.json.encodeToJsonElement(Budget.serializer(), budget).jsonObject
        return callSyncedWrite("budgets.upsert", params, Budget.serializer())
    }

    suspend fun deleteBudget(id: String) {
        syncedUnitCall("budgets.delete", buildJsonObject { put("id", id) })
    }

    suspend fun budgetProgress(id: String): BudgetProgress {
        val params = buildJsonObject { put("id", id) }
        return call("budgets.progress", params, BudgetProgress.serializer(), BudgetProgress())
    }

    suspend fun allBudgetProgress(): List<BudgetProgress> =
        call(
            "budgets.allProgress",
            JsonObject(emptyMap()),
            ListSerializer(BudgetProgress.serializer()),
            emptyList(),
        )

    suspend fun budgetAlerts(): List<BudgetProgress> =
        call(
            "budgets.alerts",
            JsonObject(emptyMap()),
            ListSerializer(BudgetProgress.serializer()),
            emptyList(),
        )

    // ---- Recurring -------------------------------------------------------

    suspend fun recurring(): List<RecurringRule> =
        call(
            "recurring.list",
            JsonObject(emptyMap()),
            ListSerializer(RecurringRule.serializer()),
            emptyList(),
        )

    suspend fun upsertRecurring(rule: RecurringRule): RecurringRule {
        val params = core.json.encodeToJsonElement(RecurringRule.serializer(), rule).jsonObject
        return callSyncedWrite("recurring.upsert", params, RecurringRule.serializer())
    }

    suspend fun deleteRecurring(id: String) {
        syncedUnitCall("recurring.delete", buildJsonObject { put("id", id) })
    }

    suspend fun generateDueRecurring(): Int =
        callWrite("recurring.generateDue", JsonObject(emptyMap()), Int.serializer()).also { count ->
            if (count > 0) {
                notifyDataChanged()
                AutoSyncCoordinator.scheduleFlush(core)
            }
        }

    suspend fun upcomingRecurring(days: Int = 30): List<RecurringRule> {
        val params = buildJsonObject { put("days", days) }
        return call(
            "recurring.upcoming",
            params,
            ListSerializer(RecurringRule.serializer()),
            emptyList(),
        )
    }

    suspend fun recurringStats(): RecurringStats =
        call(
            "recurring.stats",
            JsonObject(emptyMap()),
            RecurringStats.serializer(),
            RecurringStats(),
        )

    suspend fun getPreferences(): SyncedPreferences =
        call(
            "preferences.get",
            JsonObject(emptyMap()),
            SyncedPreferences.serializer(),
            SyncedPreferences(),
        )

    suspend fun savePreferences(appLang: String? = null, hideBalances: Boolean? = null): SyncedPreferences {
        val params = buildJsonObject {
            if (appLang != null) put("appLang", appLang)
            if (hideBalances != null) put("hideBalances", hideBalances)
        }
        return callWrite("preferences.save", params, SyncedPreferences.serializer())
    }

    // ---- Sync ------------------------------------------------------------

    suspend fun syncStatus(): SyncStatus =
        call("sync.status", JsonObject(emptyMap()), SyncStatus.serializer(), SyncStatus())

    suspend fun syncFlush(): FlushReport =
        callWrite("sync.flush", JsonObject(emptyMap()), FlushReport.serializer())

    suspend fun syncPull(full: Boolean = true): PullReport =
        callWrite("sync.pull", buildJsonObject { put("full", full) }, PullReport.serializer()).also { report ->
            if (report.merged > 0) notifyDataChanged()
        }

    suspend fun syncPullZaps(): PullReport =
        callWrite("sync.pullZaps", JsonObject(emptyMap()), PullReport.serializer()).also { report ->
            if (report.merged > 0) notifyDataChanged()
        }

    suspend fun syncRetryNow(): FlushReport =
        callWrite("sync.retryNow", JsonObject(emptyMap()), FlushReport.serializer())

    // ---- Phase 2: CSV, NIP-65, Goals & Net Worth -------------------------

    suspend fun exportTransactionsCsv(): String =
        call("transactions.exportCsv", JsonObject(emptyMap()), String.serializer(), "")

    suspend fun pullNip65Relays(): List<String> =
        callWrite("relays.pullNip65", JsonObject(emptyMap()), ListSerializer(String.serializer())).also {
            notifyDataChanged()
        }

    suspend fun publishNip65Relays(): ProfilePublishResult =
        callWrite("relays.publishNip65", JsonObject(emptyMap()), ProfilePublishResult.serializer())

    suspend fun listGoals(): List<SavingsGoal> =
        call("goals.list", JsonObject(emptyMap()), ListSerializer(SavingsGoal.serializer()), emptyList())

    suspend fun upsertGoal(goal: SavingsGoal): SavingsGoal {
        val params = core.json.encodeToJsonElement(SavingsGoal.serializer(), goal).jsonObject
        return callSyncedWrite("goals.upsert", params, SavingsGoal.serializer())
    }

    suspend fun deleteGoal(id: String) {
        syncedUnitCall("goals.delete", buildJsonObject { put("id", id) })
    }

    suspend fun goalProgress(): List<GoalProgress> =
        call("goals.progress", JsonObject(emptyMap()), ListSerializer(GoalProgress.serializer()), emptyList())

    suspend fun netWorthSnapshot(currency: String = "USD"): NetWorthSnapshot =
        call(
            "dashboard.netWorth",
            buildJsonObject { put("currency", currency) },
            NetWorthSnapshot.serializer(),
            NetWorthSnapshot(currency = currency),
        )

    suspend fun nwcInfo(uri: String): NwcInfo =
        callWrite("nwc.info", buildJsonObject { put("uri", uri) }, NwcInfo.serializer())

    suspend fun nwcBalanceSats(uri: String): Long =
        callWrite("nwc.balance", buildJsonObject { put("uri", uri) }, NwcBalance.serializer()).balanceSats

    suspend fun nwcSyncTransactions(
        uri: String,
        accountId: String? = null,
        limit: Int = 50,
    ): PullReport {
        val params = buildJsonObject {
            put("uri", uri)
            put("limit", limit)
            if (!accountId.isNullOrBlank()) put("accountId", accountId)
        }
        return callWrite("nwc.syncTransactions", params, PullReport.serializer()).also { report ->
            if (report.merged > 0) {
                notifyDataChanged()
                AutoSyncCoordinator.scheduleFlush(core)
            }
        }
    }

    // ---- Encrypted backup ------------------------------------------------

    suspend fun exportBackup(): BackupExport =
        callWrite("backup.export", JsonObject(emptyMap()), BackupExport.serializer())

    suspend fun importBackup(ciphertext: String): BackupImport {
        val params = buildJsonObject { put("ciphertext", ciphertext) }
        return callSyncedWrite("backup.import", params, BackupImport.serializer())
    }

    // ---- Price -----------------------------------------------------------

    suspend fun refreshPrice(currency: String): PriceQuote {
        val params = buildJsonObject { put("currency", currency) }
        return callWrite("price.refresh", params, PriceQuote.serializer())
    }

    suspend fun cachedPrices(): List<PriceQuote> =
        call(
            "price.cached",
            JsonObject(emptyMap()),
            ListSerializer(PriceQuote.serializer()),
            emptyList(),
        )

    suspend fun satsToFiat(sats: Long, rate: Double): Double {
        val params = buildJsonObject {
            put("sats", sats)
            put("rate", rate)
        }
        return call("price.satsToFiat", params, Double.serializer(), 0.0)
    }

    suspend fun fiatToSats(fiat: Double, rate: Double): Double {
        val params = buildJsonObject {
            put("fiat", fiat)
            put("rate", rate)
        }
        return call("price.fiatToSats", params, Double.serializer(), 0.0)
    }

    private suspend fun <T> call(
        method: String,
        params: JsonObject,
        serializer: DeserializationStrategy<T>,
        fallback: T,
    ): T = withContext(Dispatchers.IO) {
        if (!core.available) return@withContext fallback
        core.invoke(method, params, serializer)
    }

    private suspend fun unitCall(method: String, params: JsonObject) {
        withContext(Dispatchers.IO) {
            if (!core.available) throw RustCoreException(JnaPocketZapCoreBridge.FALLBACK_ERROR)
            core.invokeUnit(method, params)
        }
    }

    private suspend fun <T> callWrite(
        method: String,
        params: JsonObject,
        serializer: DeserializationStrategy<T>,
    ): T = withContext(Dispatchers.IO) {
        if (!core.available) throw RustCoreException(JnaPocketZapCoreBridge.FALLBACK_ERROR)
        core.invoke(method, params, serializer)
    }

    private suspend fun <T> callSyncedWrite(
        method: String,
        params: JsonObject,
        serializer: DeserializationStrategy<T>,
    ): T = callWrite(method, params, serializer).also {
        notifyDataChanged()
        AutoSyncCoordinator.scheduleFlush(core)
    }

    private suspend fun syncedUnitCall(method: String, params: JsonObject) {
        unitCall(method, params)
        notifyDataChanged()
        AutoSyncCoordinator.scheduleFlush(core)
    }

    companion object {
        private val _dataVersion = MutableStateFlow(0L)

        /**
         * Monotonically increasing version bumped whenever any local write or
         * sync merge modifies persisted ledger/budget/journal data. Screens
         * such as Home observe this to stay up to date immediately.
         */
        val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()

        fun notifyDataChanged() {
            _dataVersion.update { it + 1L }
        }
    }
}
