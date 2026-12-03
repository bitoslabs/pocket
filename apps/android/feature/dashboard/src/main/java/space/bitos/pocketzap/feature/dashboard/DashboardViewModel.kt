package space.bitos.pocketzap.feature.dashboard

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.Calendar
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.AutoSyncCoordinator
import space.bitos.pocketzap.core.rustbridge.Budget
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.CategorySpending
import space.bitos.pocketzap.core.rustbridge.CategoryTrend
import space.bitos.pocketzap.core.rustbridge.DashboardSnapshot
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.JournalEntry
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.RecurringRule
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.ui.ProfilePreferences

data class DashboardUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val coreAvailable: Boolean = true,
    val snapshot: DashboardSnapshot? = null,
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
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PocketZapRepository()
    private val profilePreferences = ProfilePreferences.create(application)
    private var lastProfileFetchAt = 0L

    var state by mutableStateOf(DashboardUiState(coreAvailable = repository.isCoreAvailable))
        private set

    init {
        load()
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

    fun load() {
        viewModelScope.launch {
            state = state.copy(loading = true, error = null)
            try {
                val calendar = Calendar.getInstance()
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                val startMs = calendar.timeInMillis
                calendar.add(Calendar.MONTH, 1)
                val endMs = calendar.timeInMillis

                val snapshot = repository.dashboardSnapshot(startMs, endMs)
                val assets = repository.assets()
                val recent = repository.transactions(limit = 6)
                val recentJournal = repository.journal(limit = 1).firstOrNull()
                val alerts = repository.budgetAlerts()
                val budgets = repository.budgets()
                val spending = repository.spendingByCategory(30)
                val trend = repository.spendingTrend(30)
                val budgetProgress = repository.allBudgetProgress()
                val upcomingRecurring = repository.upcomingRecurring(30)
                val profile = profilePreferences.snapshot()

                state = DashboardUiState(
                    loading = false,
                    error = null,
                    coreAvailable = repository.isCoreAvailable,
                    snapshot = snapshot,
                    assets = assets,
                    recentTransactions = recent,
                    recentJournal = recentJournal,
                    budgetAlerts = alerts,
                    budgets = budgets,
                    spending = spending,
                    trend = trend,
                    budgetProgress = budgetProgress,
                    upcomingRecurring = upcomingRecurring,
                    profileName = profile.name,
                    profilePicture = profile.picture,
                    profileNip05 = profile.nip05,
                )
                if (snapshot.sync.authenticated) refreshProfile()
            } catch (t: Throwable) {
                state = state.copy(
                    loading = false,
                    error = t.message ?: "Could not load dashboard",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun refreshProfile() {
        val local = profilePreferences.snapshot()
        state = state.copy(
            profileName = local.name,
            profilePicture = local.picture,
            profileNip05 = local.nip05,
        )
        if (!state.snapshot?.sync?.authenticated.orFalse()) return
        if (local.isComplete) return
        val now = System.currentTimeMillis()
        if (now - lastProfileFetchAt < PROFILE_REFRESH_INTERVAL_MS) return
        lastProfileFetchAt = now
        viewModelScope.launch {
            try {
                val remote = repository.fetchProfile()
                if (remote.name.isBlank() && remote.displayName.isBlank() &&
                    remote.about.isBlank() && remote.picture.isBlank() &&
                    remote.nip05.isBlank() && remote.lud16.isBlank()
                ) {
                    return@launch
                }
                val merged = profilePreferences.fillBlanks(
                    ProfilePreferences.Snapshot(
                        name = remote.name.ifBlank { remote.displayName },
                        about = remote.about,
                        picture = remote.picture,
                        nip05 = remote.nip05,
                        lud16 = remote.lud16,
                    ),
                )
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

    fun assetName(assetId: String): String =
        state.assets.firstOrNull { it.id == assetId }?.name ?: assetId

    fun budgetName(budgetId: String): String =
        state.budgets.firstOrNull { it.id == budgetId }?.name ?: budgetId

    private fun Boolean?.orFalse(): Boolean = this == true

    private companion object {
        const val PROFILE_REFRESH_INTERVAL_MS = 5 * 60 * 1000L
    }
}
