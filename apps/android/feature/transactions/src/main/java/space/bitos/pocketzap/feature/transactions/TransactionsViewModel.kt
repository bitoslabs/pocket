package space.bitos.pocketzap.feature.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.rustbridge.TxTypes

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
    val filterType: String? = null,
    val filterCategory: String? = null,
    val query: String = "",
)

class TransactionsViewModel : ViewModel() {
    private val repository = PocketZapRepository()

    var state by mutableStateOf(TransactionsUiState(coreAvailable = repository.isCoreAvailable))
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
                state = state.copy(
                    loading = false,
                    error = null,
                    coreAvailable = repository.isCoreAvailable,
                    transactions = transactions,
                    accounts = accounts,
                    assets = assets,
                    categories = categories,
                )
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

    fun visibleTransactions(): List<Transaction> {
        val query = state.query.trim().lowercase()
        return state.transactions
            .filter { tx ->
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
