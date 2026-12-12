package space.bitos.pocketzap.feature.auth

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.ai.AiSessionRevoker
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.security.SecretVault
import space.bitos.pocketzap.core.security.UnlockPreferences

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
    val requireUnlock: Boolean = false,
    val hasRemoteSession: Boolean = false,
    val qrId: String? = null,
    val qrUri: String? = null,
    val qrStatus: String? = null,
)

class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PocketZapRepository()
    private val vault = SecretVault.create(application)
    private val unlockPreferences = UnlockPreferences.create(application)

    var state by mutableStateOf(
        AuthUiState(
            coreAvailable = repository.isCoreAvailable,
            encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
            requireUnlock = unlockPreferences.requireUnlock,
        ),
    )
        private set

    init {
        bootstrap()
    }

    /**
     * Revoke the previous identity's AI session without blocking the switch.
     * The payload is captured before clearing so the fire-and-forget call has it.
     */
    private fun revokeStoredAiSession() {
        val raw = runCatching { vault.readAiSession() }.getOrNull()
        vault.clearAiSession()
        if (raw == null || raw.isBlank()) return
        viewModelScope.launch { AiSessionRevoker.revokeRaw(raw) }
    }

    fun bootstrap() {
        viewModelScope.launch {
            state = state.copy(
                booting = true,
                error = null,
                requireUnlock = unlockPreferences.requireUnlock,
            )
            val stored = vault.readNsec()
            val remoteSession = vault.readRemoteSession()
            if (stored.isNullOrBlank() && remoteSession.isNullOrBlank()) {
                state = state.copy(
                    booting = false,
                    hasStoredKey = false,
                    hasRemoteSession = false,
                    restored = false,
                    authenticated = false,
                    owner = "guest",
                    npub = null,
                    coreAvailable = repository.isCoreAvailable,
                    encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
                )
                return@launch
            }
            if (unlockPreferences.requireUnlock) {
                // Do not load the signer until the user authenticates. This keeps
                // the nsec out of process memory while the app is locked.
                state = state.copy(
                    booting = false,
                    hasStoredKey = true,
                    hasRemoteSession = !remoteSession.isNullOrBlank(),
                    restored = false,
                    authenticated = false,
                    owner = "guest",
                    npub = null,
                    coreAvailable = repository.isCoreAvailable,
                    encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
                )
                return@launch
            }
            if (!stored.isNullOrBlank()) {
                importStored(stored, restored = true)
            } else if (!remoteSession.isNullOrBlank()) {
                restoreRemoteStored(remoteSession, restored = true)
            }
        }
    }

    private suspend fun importStored(stored: String, restored: Boolean) {
        try {
            val credentials = repository.importAccount(stored, claimGuest = true)
            vault.clearRemoteSession()
            state = state.copy(
                booting = false,
                hasStoredKey = true,
                hasRemoteSession = false,
                restored = restored,
                authenticated = true,
                owner = credentials.pubkey.ifBlank { "owner" },
                npub = credentials.npub.takeIf { it.isNotBlank() },
                coreAvailable = repository.isCoreAvailable,
                encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
            )
        } catch (t: Throwable) {
            state = state.copy(
                booting = false,
                hasStoredKey = true,
                hasRemoteSession = false,
                restored = false,
                authenticated = false,
                owner = "guest",
                npub = null,
                error = t.message ?: "Stored key could not be used. Import it again.",
                coreAvailable = repository.isCoreAvailable,
                encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
            )
        }
    }

    private suspend fun restoreRemoteStored(session: String, restored: Boolean) {
        try {
            val credentials = repository.restoreRemoteSigner(session, claimGuest = true)
            state = state.copy(
                booting = false,
                hasStoredKey = true,
                hasRemoteSession = true,
                restored = restored,
                authenticated = true,
                owner = credentials.pubkey.ifBlank { "owner" },
                npub = credentials.npub.takeIf { it.isNotBlank() },
                coreAvailable = repository.isCoreAvailable,
                encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
            )
        } catch (t: Throwable) {
            state = state.copy(
                booting = false,
                hasStoredKey = true,
                hasRemoteSession = true,
                restored = false,
                authenticated = false,
                owner = "guest",
                npub = null,
                error = t.message ?: "Remote signer session could not be restored.",
                coreAvailable = repository.isCoreAvailable,
                encryptedStorageAvailable = vault.isEncryptedStorageAvailable,
            )
        }
    }

    fun unlockStoredKey(onSuccess: () -> Unit) {
        val stored = vault.readNsec()
        val remoteSession = vault.readRemoteSession()
        if (stored.isNullOrBlank() && remoteSession.isNullOrBlank()) {
            state = state.copy(error = "No stored key found on this device")
            return
        }
        viewModelScope.launch {
            state = state.copy(error = null)
            if (!stored.isNullOrBlank()) {
                importStored(stored, restored = false)
            } else if (!remoteSession.isNullOrBlank()) {
                restoreRemoteStored(remoteSession, restored = false)
            }
            if (state.authenticated) onSuccess()
        }
    }

    fun startNostrConnect(onStarted: (String, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            state = state.copy(error = null)
            try {
                val result = repository.startNostrConnect()
                if (result.id.isBlank() || result.uri.isBlank()) {
                    state = state.copy(error = "Could not create a signer QR code")
                } else {
                    state = state.copy(
                        qrId = result.id,
                        qrUri = result.uri,
                        qrStatus = "pending",
                    )
                    onStarted(result.id, result.uri)
                }
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not start QR login")
            }
        }
    }

    suspend fun pollNostrConnect(id: String): String {
        return try {
            val result = repository.pollNostrConnect(id)
            if (result.status == "connected") {
                val session = result.session.orEmpty()
                if (session.isBlank()) {
                    state = state.copy(
                        qrId = null,
                        qrUri = null,
                        qrStatus = null,
                        error = "The remote signer returned no session",
                    )
                    return "error"
                }
                vault.saveRemoteSession(session)
                revokeStoredAiSession()
                vault.clearNsec()
                state = state.copy(
                    restored = false,
                    authenticated = true,
                    hasStoredKey = true,
                    hasRemoteSession = true,
                    owner = result.pubkey.orEmpty().ifBlank { "owner" },
                    npub = result.npub?.takeIf { it.isNotBlank() },
                    generatedNsec = null,
                    qrId = null,
                    qrUri = null,
                    qrStatus = "connected",
                    error = null,
                )
                "connected"
            } else {
                if (result.status == "expired" || result.status == "missing") {
                    state = state.copy(qrId = null, qrUri = null, qrStatus = result.status)
                } else {
                    state = state.copy(qrStatus = result.status)
                }
                result.status
            }
        } catch (t: Throwable) {
            state = state.copy(
                qrId = null,
                qrUri = null,
                qrStatus = null,
                error = t.message ?: "QR login failed",
            )
            "error"
        }
    }

    fun cancelNostrConnect(id: String? = state.qrId) {
        state = state.copy(qrId = null, qrUri = null, qrStatus = null)
        val targetId = id ?: return
        viewModelScope.launch {
            runCatching { repository.cancelNostrConnect(targetId) }
        }
    }

    fun connectRemoteSigner(input: String, onComplete: (Boolean) -> Unit) {
        if (input.isBlank()) {
            state = state.copy(error = "Paste a bunker:// URL or NIP-05 address first")
            onComplete(false)
            return
        }
        viewModelScope.launch {
            state = state.copy(error = null)
            try {
                val result = repository.connectRemoteSigner(input.trim(), claimGuest = true)
                vault.saveRemoteSession(result.session)
                revokeStoredAiSession()
                vault.clearNsec()
                state = state.copy(
                    restored = false,
                    authenticated = true,
                    hasStoredKey = true,
                    hasRemoteSession = true,
                    owner = result.pubkey.ifBlank { "owner" },
                    npub = result.npub.takeIf { it.isNotBlank() },
                    generatedNsec = null,
                    error = null,
                )
                onComplete(true)
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not connect remote signer")
                onComplete(false)
            }
        }
    }

    fun importNsec(secret: String, onSuccess: () -> Unit = {}) {
        if (secret.isBlank()) {
            state = state.copy(error = "Paste an nsec or hex secret key first")
            return
        }
        viewModelScope.launch {
            state = state.copy(error = null)
            try {
                val credentials = repository.importAccount(secret.trim(), claimGuest = true)
                vault.clearRemoteSession()
                vault.saveNsec(secret.trim())
                revokeStoredAiSession()
                state = state.copy(
                    restored = false,
                    authenticated = true,
                    hasStoredKey = true,
                    hasRemoteSession = false,
                    owner = credentials.pubkey.ifBlank { "owner" },
                    npub = credentials.npub.takeIf { it.isNotBlank() },
                    error = null,
                )
                onSuccess()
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
                vault.clearRemoteSession()
                vault.saveNsec(nsec)
                revokeStoredAiSession()
                state = state.copy(
                    restored = false,
                    authenticated = true,
                    hasStoredKey = true,
                    hasRemoteSession = false,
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

    fun continueAsGuest(onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                repository.logout()
            } catch (_: Throwable) {
                // Guest mode is still local even if the signer was never loaded.
            }
            state = state.copy(
                authenticated = false,
                restored = false,
                owner = "guest",
                npub = null,
                generatedNsec = null,
                error = null,
            )
            onSuccess()
        }
    }

    fun forgetStoredKey() {
        viewModelScope.launch {
            try {
                repository.logout()
            } catch (_: Throwable) {
                // Clearing the vault is what matters here.
            }
            vault.clear()
            state = state.copy(
                hasStoredKey = false,
                hasRemoteSession = false,
                restored = false,
                authenticated = false,
                owner = "guest",
                npub = null,
                generatedNsec = null,
                error = null,
            )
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
