package space.bitos.pocketzap.feature.budgets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.Budget
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.GoalProgress
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.RecurringRule
import space.bitos.pocketzap.core.rustbridge.RecurringStats
import space.bitos.pocketzap.core.rustbridge.SavingsGoal

data class BudgetsUiState(
    val loading: Boolean = true,
    val coreAvailable: Boolean = true,
    val error: String? = null,
    val message: String? = null,
    val budgets: List<Budget> = emptyList(),
    val progress: List<BudgetProgress> = emptyList(),
    val alerts: List<BudgetProgress> = emptyList(),
    val recurring: List<RecurringRule> = emptyList(),
    val upcoming: List<RecurringRule> = emptyList(),
    val recurringStats: RecurringStats = RecurringStats(),
    val categories: List<Category> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val goalProgress: List<GoalProgress> = emptyList(),
)

class BudgetsViewModel : ViewModel() {
    private val repository = PocketZapRepository()

    var state by mutableStateOf(BudgetsUiState(coreAvailable = repository.isCoreAvailable))
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            state = state.copy(loading = true, error = null)
            try {
                val budgets = repository.budgets()
                val progress = repository.allBudgetProgress()
                val alerts = repository.budgetAlerts()
                val recurring = repository.recurring()
                val upcoming = repository.upcomingRecurring(30)
                val stats = repository.recurringStats()
                val categories = repository.categories()
                val goals = repository.listGoals()
                val goalProgress = repository.goalProgress()
                state = state.copy(
                    loading = false,
                    error = null,
                    coreAvailable = repository.isCoreAvailable,
                    budgets = budgets,
                    progress = progress,
                    alerts = alerts,
                    recurring = recurring,
                    upcoming = upcoming,
                    recurringStats = stats,
                    categories = categories,
                    goals = goals,
                    goalProgress = goalProgress,
                )
            } catch (t: Throwable) {
                state = state.copy(
                    loading = false,
                    error = t.message ?: "Could not load budgets",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun clearMessage() {
        state = state.copy(message = null, error = null)
    }

    fun saveBudget(budget: Budget) {
        if (budget.name.isBlank()) {
            state = state.copy(error = "Budget name is required")
            return
        }
        if (budget.amount <= 0.0) {
            state = state.copy(error = "Budget amount must be greater than zero")
            return
        }
        if (budget.categoryId.isBlank()) {
            state = state.copy(error = "Category is required")
            return
        }
        viewModelScope.launch {
            try {
                repository.upsertBudget(budget)
                reloadBudgets("Budget saved")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save budget")
            }
        }
    }

    fun deleteBudget(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteBudget(id)
                reloadBudgets("Budget deleted")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete budget")
            }
        }
    }

    fun goalProgressFor(goalId: String): GoalProgress? =
        state.goalProgress.firstOrNull { it.goalId == goalId }

    fun saveGoal(goal: SavingsGoal) {
        if (goal.name.isBlank()) {
            state = state.copy(error = "Goal name is required")
            return
        }
        if (goal.targetAmount <= 0.0) {
            state = state.copy(error = "Target amount must be greater than zero")
            return
        }
        viewModelScope.launch {
            try {
                repository.upsertGoal(goal)
                val goals = repository.listGoals()
                val progress = repository.goalProgress()
                state = state.copy(goals = goals, goalProgress = progress, message = "Goal saved")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save goal")
            }
        }
    }

    fun deleteGoal(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteGoal(id)
                val goals = repository.listGoals()
                val progress = repository.goalProgress()
                state = state.copy(goals = goals, goalProgress = progress, message = "Goal deleted")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete goal")
            }
        }
    }

    fun saveRecurring(rule: RecurringRule) {
        if (rule.name.isBlank()) {
            state = state.copy(error = "Recurring rule name is required")
            return
        }
        if (rule.amount <= 0.0) {
            state = state.copy(error = "Recurring amount must be greater than zero")
            return
        }
        viewModelScope.launch {
            try {
                repository.upsertRecurring(rule)
                reloadRecurring("Recurring rule saved")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save recurring rule")
            }
        }
    }

    fun deleteRecurring(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteRecurring(id)
                reloadRecurring("Recurring rule deleted")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete recurring rule")
            }
        }
    }

    fun generateDue() {
        viewModelScope.launch {
            try {
                val generated = repository.generateDueRecurring()
                reloadRecurring("Generated $generated due transaction(s)")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not generate recurring transactions")
            }
        }
    }

    private suspend fun reloadBudgets(message: String) {
        val budgets = repository.budgets()
        val progress = repository.allBudgetProgress()
        val alerts = repository.budgetAlerts()
        state = state.copy(
            budgets = budgets,
            progress = progress,
            alerts = alerts,
            message = message,
        )
    }

    private suspend fun reloadRecurring(message: String) {
        val recurring = repository.recurring()
        val upcoming = repository.upcomingRecurring(30)
        val stats = repository.recurringStats()
        state = state.copy(
            recurring = recurring,
            upcoming = upcoming,
            recurringStats = stats,
            message = message,
        )
    }

    fun categoryName(id: String): String =
        state.categories.firstOrNull { it.id == id }?.name ?: id

    fun budgetName(id: String): String =
        state.budgets.firstOrNull { it.id == id }?.name ?: id

    fun progressFor(budgetId: String): BudgetProgress? =
        state.progress.firstOrNull { it.budgetId == budgetId }
}
