package space.bitos.pocketzap.feature.journal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.JournalEntry
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.Transaction

data class JournalUiState(
    val loading: Boolean = true,
    val coreAvailable: Boolean = true,
    val authenticated: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val entries: List<JournalEntry> = emptyList(),
    val recentTransactions: List<Transaction> = emptyList(),
    val tags: Map<String, Int> = emptyMap(),
    val filterTag: String? = null,
    val query: String = "",
)

class JournalViewModel : ViewModel() {
    private val repository = PocketZapRepository()

    var state by mutableStateOf(JournalUiState(coreAvailable = repository.isCoreAvailable))
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            state = state.copy(loading = true, error = null)
            try {
                val entries = repository.journal()
                val tags = repository.journalTags()
                val transactions = runCatching {
                    repository.transactions().sortedByDescending { it.createdAt }.take(20)
                }.getOrDefault(emptyList())
                val authenticated = runCatching {
                    repository.authInfo().authenticated
                }.getOrDefault(false)
                state = state.copy(
                    loading = false,
                    error = null,
                    coreAvailable = repository.isCoreAvailable,
                    authenticated = authenticated,
                    entries = entries,
                    recentTransactions = transactions,
                    tags = tags,
                )
            } catch (t: Throwable) {
                state = state.copy(
                    loading = false,
                    error = t.message ?: "Could not load journal",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun setQuery(query: String) {
        state = state.copy(query = query)
    }

    fun setFilterTag(tag: String?) {
        state = state.copy(filterTag = tag)
    }

    fun clearMessage() {
        state = state.copy(message = null, error = null)
    }

    fun visibleEntries(): List<JournalEntry> {
        val query = state.query.trim().lowercase()
        return state.entries
            .filter { entry ->
                (state.filterTag == null || entry.tags.contains(state.filterTag)) &&
                    (
                        query.isEmpty() ||
                            listOf(entry.title, entry.text, entry.tag)
                                .plus(entry.tags)
                                .joinToString(" ")
                                .lowercase()
                                .contains(query)
                        )
            }
            .sortedByDescending { it.createdAt }
    }

    fun saveEntry(entry: JournalEntry) {
        if (entry.title.isBlank() && entry.text.isBlank()) {
            state = state.copy(error = "Write a title or some text first")
            return
        }
        viewModelScope.launch {
            try {
                repository.upsertJournal(entry)
                val entries = repository.journal()
                val tags = repository.journalTags()
                state = state.copy(entries = entries, tags = tags, message = "Journal entry saved")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save journal entry")
            }
        }
    }

    fun deleteEntry(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteJournal(id)
                val entries = repository.journal()
                val tags = repository.journalTags()
                state = state.copy(entries = entries, tags = tags, message = "Journal entry deleted")
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not delete journal entry")
            }
        }
    }
}
