package space.bitos.pocketzap.feature.auth

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.security.SecretVault

data class AuthUiState(
    val booting: Boolean = true,
    val coreAvailable: Boolean = true,
    val error: String? = null,
    val hasStoredKey: Boolean = false,
    val restored: Boolean = false,
    val authenticated: Boolean = false,
    val owner: String = "guest",
    val npub: String? = null,
    val generatedNsec: String? = null,
    val encryptedStorageAvailable: Boolean = true,
)

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PocketZapRepository()
    private val vault = SecretVault.create(application)

    var state by mutableStateOf(
        AuthUiState(
            coreAvailable = repository.isCoreAvailable,
            encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
        ),
    )
        private set

    init {
        bootstrap()
    }

    fun bootstrap() {
        viewModelScope.launch {
            state = state.copy(booting = true, error = null)
            val stored = vault.readNsec()
            if (stored.isNullOrBlank()) {
                state = state.copy(
                    booting = false,
                    hasStoredKey = false,
                    coreAvailable = repository.isCoreAvailable,
                    encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
                )
                return@launch
            }
            try {
                val credentials = repository.importAccount(stored, claimGuest = true)
                state = state.copy(
                    booting = false,
                    hasStoredKey = true,
                    restored = true,
                    authenticated = true,
                    owner = credentials.pubkey.ifBlank { "owner" },
                    npub = credentials.npub.takeIf { it.isNotBlank() },
                    coreAvailable = repository.isCoreAvailable,
                )
            } catch (t: Throwable) {
                state = state.copy(
                    booting = false,
                    hasStoredKey = true,
                    restored = false,
                    authenticated = false,
                    error = t.message ?: "Stored key could not be used. Import it again.",
                    coreAvailable = repository.isCoreAvailable,
                )
            }
        }
    }

    fun importNsec(secret: String) {
        if (secret.isBlank()) {
            state = state.copy(error = "Paste an nsec or hex secret key first")
            return
        }
        viewModelScope.launch {
            state = state.copy(error = null)
            try {
                val credentials = repository.importAccount(secret.trim(), claimGuest = true)
                vault.saveNsec(secret.trim())
                state = state.copy(
                    restored = false,
                    authenticated = true,
                    hasStoredKey = true,
                    owner = credentials.pubkey.ifBlank { "owner" },
                    npub = credentials.npub.takeIf { it.isNotBlank() },
                    error = null,
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not import identity")
            }
        }
    }

    fun generateAccount() {
        viewModelScope.launch {
            state = state.copy(error = null)
            try {
                val credentials = repository.generateAccount()
                val nsec = credentials.nsec
                if (nsec.isNullOrBlank()) {
                    state = state.copy(error = "Core did not return a new nsec")
                    return@launch
                }
                vault.saveNsec(nsec)
                state = state.copy(
                    restored = false,
                    authenticated = true,
                    hasStoredKey = true,
                    owner = credentials.pubkey.ifBlank { "owner" },
                    npub = credentials.npub.takeIf { it.isNotBlank() },
                    generatedNsec = nsec,
                    error = null,
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not generate identity")
            }
        }
    }

    fun dismissGeneratedNsec() {
        state = state.copy(generatedNsec = null)
    }

    fun setError(message: String) {
        state = state.copy(error = message)
    }

    fun clearError() {
        state = state.copy(error = null)
    }
}
