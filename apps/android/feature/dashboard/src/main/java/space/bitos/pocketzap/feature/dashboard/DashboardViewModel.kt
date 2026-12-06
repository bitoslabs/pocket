package space.bitos.pocketzap.feature.dashboard

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.bitos.pocketzap.core.rustbridge.AutoSyncCoordinator
import space.bitos.pocketzap.core.rustbridge.Budget
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.CategorySpending
import space.bitos.pocketzap.core.rustbridge.CategoryTrend
import space.bitos.pocketzap.core.rustbridge.DashboardSnapshot
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.JournalEntry
import space.bitos.pocketzap.core.rustbridge.NetWorthSnapshot
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.RecurringRule
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.ui.ProfilePreferences

data class DashboardUiState(
    val loading: Boolean = true,
    val secondaryLoading: Boolean = false,
    val error: String? = null,
    val coreAvailable: Boolean = true,
    val snapshot: DashboardSnapshot? = null,
    val netWorth: NetWorthSnapshot? = null,
    val assets: List<InvestmentAsset> = emptyList(),
    val recentTransactions: List<Transaction> = emptyList(),
    val recentJournal: JournalEntry? = null,
    val budgetAlerts: List<BudgetProgress> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val spending: List<CategorySpending> = emptyList(),
    val trend: CategoryTrend? = null,
    val budgetProgress: List<BudgetProgress> = emptyList(),
    val upcomingRecurring: List<RecurringRule> = emptyList(),
    val profileName: String = "",
    val profilePicture: String = "",
    val profileNip05: String = "",
    val assetNames: Map<String, String> = emptyMap(),
    val budgetNames: Map<String, String> = emptyMap(),
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PocketZapRepository()
    private val profilePreferences = ProfilePreferences.create(application)
    private var lastProfileFetchAt = 0L
    private var lastLoadedVersion = -1L
    private var loadJob: Job? = null

    var state by mutableStateOf(DashboardUiState(coreAvailable = repository.isCoreAvailable))
        private set

    init {
        load()
        viewModelScope.launch {
            PocketZapRepository.dataVersion.collect { version ->
                if (version != lastLoadedVersion) {
                    load()
                }
            }
        }
        viewModelScope.launch {
            AutoSyncCoordinator.events.collect { event ->
                if (event.merged > 0) {
                    load()
                } else {
                    val current = state.snapshot ?: return@collect
                    val latestSync = runCatching { repository.syncStatus() }.getOrNull() ?: return@collect
                    state = state.copy(snapshot = current.copy(sync = latestSync))
                }
            }
        }
    }

    /** Reloads silently if any ledger/budget/journal write occurred while Home was off-screen. */
    fun refreshIfStale() {
        if (lastLoadedVersion != PocketZapRepository.dataVersion.value) {
            load()
        }
    }

    fun load() {
        val targetVersion = PocketZapRepository.dataVersion.value
        lastLoadedVersion = targetVersion
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val isInitial = state.snapshot == null
            state = state.copy(
                loading = isInitial,
                secondaryLoading = true,
                error = null,
            )
            try {
                val (startMs, endMs) = currentMonthRangeMs()

                // Stage 1: Fetch above-the-fold Home Dashboard essentials in parallel
                // so the balance hero, recent activity, and journal check-in render
                // immediately without waiting for analytics or budget scans.
                val (snapshot, recent, recentJournal, profile) = coroutineScope {
                    val snapshotDeferred = async { repository.dashboardSnapshot(startMs, endMs) }
                    val recentDeferred = async { repository.transactions(limit = 6) }
                    val journalDeferred = async { repository.journal(limit = 1).firstOrNull() }
                    val profileDeferred = async(Dispatchers.IO) { profilePreferences.snapshot() }
                    PrimaryDashboardData(
                        snapshot = snapshotDeferred.await(),
                        recentTransactions = recentDeferred.await(),
                        recentJournal = journalDeferred.await(),
                        profile = profileDeferred.await(),
                    )
                }

                state = state.copy(
                    loading = false,
                    error = null,
                    coreAvailable = repository.isCoreAvailable,
                    snapshot = snapshot,
                    recentTransactions = recent,
                    recentJournal = recentJournal,
                    profileName = profile.name,
                    profilePicture = profile.picture,
                    profileNip05 = profile.nip05,
                )

                // Stage 2: Fetch analytics, budgets, assets, and upcoming recurring
                // rules in parallel. Derive budgetAlerts from allBudgetProgress to
                // avoid scanning and deserializing all transactions twice in Rust.
                val secondary = coroutineScope {
                    val assetsDeferred = async { repository.assets() }
                    val budgetsDeferred = async { repository.budgets() }
                    val spendingDeferred = async { repository.spendingByCategory(30) }
                    val trendDeferred = async { repository.spendingTrend(30) }
                    val budgetProgressDeferred = async { repository.allBudgetProgress() }
                    val upcomingDeferred = async { repository.upcomingRecurring(30) }
                    val primaryCur = snapshot.balancesByCurrency.keys.firstOrNull() ?: "SATS"
                    val netWorthDeferred = async {
                        runCatching { repository.netWorthSnapshot(primaryCur) }.getOrNull()
                    }
                    SecondaryDashboardData(
                        assets = assetsDeferred.await(),
                        budgets = budgetsDeferred.await(),
                        spending = spendingDeferred.await(),
                        trend = trendDeferred.await(),
                        budgetProgress = budgetProgressDeferred.await(),
                        upcomingRecurring = upcomingDeferred.await(),
                        netWorth = netWorthDeferred.await(),
                    )
                }

                val alerts = secondary.budgetProgress
                    .filter { it.health in ALERT_HEALTH_STATES }
                    .sortedByDescending { it.percentage }

                state = state.copy(
                    secondaryLoading = false,
                    assets = secondary.assets,
                    budgets = secondary.budgets,
                    spending = secondary.spending,
                    trend = secondary.trend,
                    budgetProgress = secondary.budgetProgress,
                    budgetAlerts = alerts,
                    upcomingRecurring = secondary.upcomingRecurring,
                    netWorth = secondary.netWorth,
                    assetNames = secondary.assets.associate { it.id to it.name },
                    budgetNames = secondary.budgets.associate { it.id to it.name },
                )

                if (snapshot.sync.authenticated) refreshProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                state = state.copy(
                    loading = false,
                    secondaryLoading = false,
                    error = t.message ?: "Could not load dashboard",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun refreshProfile() {
        viewModelScope.launch {
            val local = withContext(Dispatchers.IO) { profilePreferences.snapshot() }
            state = state.copy(
                profileName = local.name,
                profilePicture = local.picture,
                profileNip05 = local.nip05,
            )
            if (!state.snapshot?.sync?.authenticated.orFalse()) return@launch
            if (local.isComplete) return@launch
            val now = System.currentTimeMillis()
            if (now - lastProfileFetchAt < PROFILE_REFRESH_INTERVAL_MS) return@launch
            lastProfileFetchAt = now
            try {
                val remote = repository.fetchProfile()
                if (remote.name.isBlank() && remote.displayName.isBlank() &&
                    remote.about.isBlank() && remote.picture.isBlank() &&
                    remote.nip05.isBlank() && remote.lud16.isBlank()
                ) {
                    return@launch
                }
                val merged = withContext(Dispatchers.IO) {
                    profilePreferences.fillBlanks(
                        ProfilePreferences.Snapshot(
                            name = remote.name.ifBlank { remote.displayName },
                            about = remote.about,
                            picture = remote.picture,
                            nip05 = remote.nip05,
                            lud16 = remote.lud16,
                        ),
                    )
                }
                state = state.copy(
                    profileName = merged.name,
                    profilePicture = merged.picture,
                    profileNip05 = merged.nip05,
                )
            } catch (_: Throwable) {
                // Profile lookup is best-effort; the dashboard stays usable offline.
            }
        }
    }

    fun assetName(assetId: String): String = state.assetNames[assetId] ?: assetId

    fun budgetName(budgetId: String): String = state.budgetNames[budgetId] ?: budgetId

    fun saveHideBalances(hideBalances: Boolean) {
        viewModelScope.launch {
            runCatching { repository.savePreferences(hideBalances = hideBalances) }
        }
    }

    private fun Boolean?.orFalse(): Boolean = this == true

    private fun currentMonthRangeMs(): Pair<Long, Long> {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startMs = calendar.timeInMillis
        calendar.add(Calendar.MONTH, 1)
        val endMs = calendar.timeInMillis
        return startMs to endMs
    }

    private data class PrimaryDashboardData(
        val snapshot: DashboardSnapshot,
        val recentTransactions: List<Transaction>,
        val recentJournal: JournalEntry?,
        val profile: ProfilePreferences.Snapshot,
    )

    private data class SecondaryDashboardData(
        val assets: List<InvestmentAsset>,
        val budgets: List<Budget>,
        val spending: List<CategorySpending>,
        val trend: CategoryTrend,
        val budgetProgress: List<BudgetProgress>,
        val upcomingRecurring: List<RecurringRule>,
        val netWorth: NetWorthSnapshot?,
    )

    private companion object {
        const val PROFILE_REFRESH_INTERVAL_MS = 5 * 60 * 1000L
        val ALERT_HEALTH_STATES = setOf("warning", "danger", "over_budget")
    }
}
