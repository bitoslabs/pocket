package space.bitos.pocketzap.feature.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Calendar
import kotlinx.coroutines.launch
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
)

class DashboardViewModel : ViewModel() {
    private val repository = PocketZapRepository()

    var state by mutableStateOf(DashboardUiState(coreAvailable = repository.isCoreAvailable))
        private set

    init {
        load()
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
                )
            } catch (t: Throwable) {
                state = state.copy(
                    loading = false,
                    error = t.message ?: "Could not load dashboard",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun assetName(assetId: String): String =
        state.assets.firstOrNull { it.id == assetId }?.name ?: assetId

    fun budgetName(budgetId: String): String =
        state.budgets.firstOrNull { it.id == budgetId }?.name ?: budgetId
}
