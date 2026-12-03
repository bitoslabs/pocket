package space.bitos.pocketzap.feature.transactions

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.Budget
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.PriceQuote
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.rustbridge.TxTypes
import java.util.Calendar

data class TransactionsUiState(
    val loading: Boolean = true,
    val saving: Boolean = false,
    val coreAvailable: Boolean = true,
    val error: String? = null,
    val message: String? = null,
    val transactions: List<Transaction> = emptyList(),
    val accounts: List<LedgerAccount> = emptyList(),
    val assets: List<InvestmentAsset> = emptyList(),
    val categories: List<Category> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val budgetProgress: List<BudgetProgress> = emptyList(),
    val prices: List<PriceQuote> = emptyList(),
    val priceCurrency: String = "USD",
    val displayUnit: String = "sats",
    val monthAnchor: Long = monthStartMillis(System.currentTimeMillis()),
    val filterType: String? = null,
    val filterCategory: String? = null,
    val query: String = "",
)

class TransactionsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PocketZapRepository()
    private val preferences = application.getSharedPreferences(
        "pocketzap.settings",
        Context.MODE_PRIVATE,
    )

    var state by mutableStateOf(
        TransactionsUiState(
            coreAvailable = repository.isCoreAvailable,
            priceCurrency = savedPriceCurrency(),
            displayUnit = savedDisplayUnit(),
        ),
    )
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            state = state.copy(loading = true, error = null)
            try {
                val transactions = repository.transactions()
                val accounts = repository.accounts()
                val assets = repository.assets()
                val categories = repository.categories()
                val budgets = repository.budgets()
                val budgetProgress = repository.allBudgetProgress()
                val prices = repository.cachedPrices()
                state = state.copy(
                    loading = false,
                    error = null,
                    coreAvailable = repository.isCoreAvailable,
                    transactions = transactions,
                    accounts = accounts,
                    assets = assets,
                    categories = categories,
                    budgets = budgets,
                    budgetProgress = budgetProgress,
                    prices = prices,
                    priceCurrency = savedPriceCurrency(),
                    displayUnit = savedDisplayUnit(),
                )
                val neededCurrencies = buildSet {
                    add(savedPriceCurrency())
                    accounts.forEach { add(it.currency.uppercase()) }
                    transactions.forEach { add(it.unit.uppercase()) }
                }.filter { it.isNotBlank() && it != "SATS" && it != "BTC" }
                neededCurrencies.forEach { code -> ensurePriceCached(code) }
            } catch (t: Throwable) {
                state = state.copy(
                    loading = false,
                    error = t.message ?: "Could not load ledger",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun setFilterType(type: String?) {
        state = state.copy(filterType = type)
    }

    fun setFilterCategory(categoryId: String?) {
        state = state.copy(filterCategory = categoryId)
    }

    fun setQuery(query: String) {
        state = state.copy(query = query)
    }

    fun clearMessage() {
        state = state.copy(message = null, error = null)
    }

    fun setDisplayUnit(unit: String) {
        val normalized = if (unit == "fiat" && hasFiatRate()) "fiat" else "sats"
        preferences.edit().putString(KEY_LEDGER_UNIT, normalized).apply()
        state = state.copy(displayUnit = normalized)
    }

    /** BTC rate in the configured display currency, or 0 when unavailable. */
    fun fiatRate(): Double = state.prices
        .firstOrNull { it.currency.equals(state.priceCurrency, ignoreCase = true) }
        ?.btcRate
        ?: 0.0

    fun hasFiatRate(): Boolean = fiatRate() > 0

    /**
     * Ensures a BTC rate for [currency] is cached locally (fetching from API via
     * Rust core if missing or older than 15 minutes, matching apps/web).
     */
    fun ensurePriceCached(currency: String) {
        val code = currency.trim().uppercase()
        if (code.isBlank() || code == "SATS" || code == "BTC") return
        val existing = state.prices.firstOrNull { it.currency.equals(code, ignoreCase = true) }
        val staleMs = 15L * 60L * 1000L
        val nowMs = System.currentTimeMillis()
        val isFresh = existing != null && existing.btcRate > 0 &&
            (existing.updatedAtMs <= 0L || (nowMs - existing.updatedAtMs) < staleMs)
        if (isFresh) return
        viewModelScope.launch {
            runCatching { repository.refreshPrice(code) }
            val refreshed = runCatching { repository.cachedPrices() }.getOrDefault(emptyList())
            if (refreshed.isNotEmpty()) {
                state = state.copy(prices = refreshed)
            }
        }
    }

    private fun savedPriceCurrency(): String = preferences
        .getString(KEY_PRICE_CURRENCY, "USD")
        ?.uppercase()
        ?.ifBlank { "USD" }
        ?: "USD"

    private fun savedDisplayUnit(): String =
        if (preferences.getString(KEY_LEDGER_UNIT, "sats") == "fiat") "fiat" else "sats"

    private companion object {
        const val KEY_PRICE_CURRENCY = "price_currency"
        const val KEY_LEDGER_UNIT = "ledger_unit"
    }

    fun shiftMonth(delta: Int) {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = state.monthAnchor
            add(Calendar.MONTH, delta)
        }
        state = state.copy(monthAnchor = monthStartMillis(calendar.timeInMillis))
    }

    fun monthTransactions(): List<Transaction> {
        val end = nextMonthMillis(state.monthAnchor)
        return state.transactions.filter { it.createdAt in state.monthAnchor until end }
    }

    fun visibleTransactions(): List<Transaction> {
        val query = state.query.trim().lowercase()
        val end = nextMonthMillis(state.monthAnchor)
        return state.transactions
            .filter { tx ->
                tx.createdAt in state.monthAnchor until end &&
                    (state.filterType == null || tx.type == state.filterType) &&
                    (state.filterCategory == null || tx.category == state.filterCategory) &&
                    (
                        query.isEmpty() ||
                            listOfNotNull(tx.description, tx.category, tx.type, tx.unit)
                                .joinToString(" ")
                                .lowercase()
                                .contains(query)
                        )
            }
            .sortedByDescending { it.createdAt }
    }

    fun accountName(id: String?): String {
        if (id.isNullOrBlank()) return "No account"
        return state.accounts.firstOrNull { it.id == id }?.let { "${it.name} (${it.currency})" }
            ?: id
    }

    fun assetName(id: String?): String {
        if (id.isNullOrBlank()) return "No asset"
        return state.assets.firstOrNull { it.id == id }?.name ?: id
    }

    fun categoryName(id: String?): String {
        if (id.isNullOrBlank()) return "Uncategorized"
        return state.categories.firstOrNull { it.id == id }?.name ?: id
    }

    fun saveTransaction(transaction: Transaction) {
        val validation = validate(transaction)
        if (validation != null) {
            state = state.copy(error = validation)
            return
        }
        viewModelScope.launch {
            state = state.copy(saving = true, error = null)
            try {
                repository.upsertTransaction(transaction)
                val refreshed = repository.transactions()
                state = state.copy(
                    saving = false,
                    transactions = refreshed,
                    message = "Transaction saved",
                )
            } catch (t: Throwable) {
                state = state.copy(
                    saving = false,
                    error = t.message ?: "Could not save transaction",
                )
            }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteTransaction(id)
                val refreshed = repository.transactions()
                state = state.copy(transactions = refreshed, message = "Transaction deleted")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete transaction")
            }
        }
    }

    fun saveAccount(account: LedgerAccount) {
        if (account.name.isBlank()) {
            state = state.copy(error = "Account name is required")
            return
        }
        viewModelScope.launch {
            try {
                repository.upsertAccount(account.copy(currency = account.currency.uppercase()))
                val accounts = repository.accounts()
                state = state.copy(accounts = accounts, message = "Account saved")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save account")
            }
        }
    }

    fun deleteAccount(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteAccount(id)
                state = state.copy(
                    accounts = repository.accounts(),
                    message = "Account deleted",
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete account")
            }
        }
    }

    fun saveAsset(asset: InvestmentAsset) {
        if (asset.name.isBlank()) {
            state = state.copy(error = "Asset name is required")
            return
        }
        viewModelScope.launch {
            try {
                repository.upsertAsset(
                    asset.copy(
                        symbol = asset.symbol.uppercase(),
                        subtype = asset.subtype.lowercase(),
                    ),
                )
                state = state.copy(assets = repository.assets(), message = "Asset saved")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save asset")
            }
        }
    }

    fun deleteAsset(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteAsset(id)
                state = state.copy(assets = repository.assets(), message = "Asset deleted")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete asset")
            }
        }
    }

    private fun validate(tx: Transaction): String? {
        if (tx.amount <= 0.0) return "Amount must be greater than zero"
        if (tx.type == TxTypes.TRANSFER) {
            if (tx.fromAccountId.isNullOrBlank() || tx.toAccountId.isNullOrBlank()) {
                return "Transfers need a source and destination account"
            }
            if (tx.fromAccountId == tx.toAccountId) {
                return "Transfer source and destination must differ"
            }
        }
        if ((tx.type == TxTypes.INVESTMENT || tx.type == TxTypes.INVESTMENT_RETURN) &&
            tx.assetId.isNullOrBlank()
        ) {
            return "Investment transactions need an asset"
        }
        return null
    }
}

internal fun monthStartMillis(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

internal fun nextMonthMillis(monthStart: Long): Long = Calendar.getInstance().apply {
    timeInMillis = monthStart
    add(Calendar.MONTH, 1)
}.timeInMillis
