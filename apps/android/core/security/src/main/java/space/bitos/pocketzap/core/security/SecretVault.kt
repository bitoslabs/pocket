package space.bitos.pocketzap.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Android Keystore-backed secret storage. The nsec is never written to plain
 * SharedPreferences: if encrypted preferences cannot be opened the vault keeps
 * the secret in process memory only and reports that persistence is degraded.
 */
class SecretVault private constructor(
    private val prefs: SharedPreferences?,
    private val openError: String?,
) {
    @Volatile
    private var memorySecret: String? = null

    val isEncryptedStorageAvailable: Boolean get() = prefs != null
    val storageError: String? get() = openError

    fun saveNsec(nsec: String) {
        memorySecret = nsec
        prefs?.edit()?.putString(KEY_NSEC, nsec)?.apply()
    }

    fun readNsec(): String? = prefs?.getString(KEY_NSEC, null) ?: memorySecret

    fun hasNsec(): Boolean = !readNsec().isNullOrBlank()

    fun saveRemoteSession(session: String) {
        prefs?.edit()?.putString(KEY_NIP46, session)?.apply()
    }

    fun readRemoteSession(): String? = prefs?.getString(KEY_NIP46, null)

    fun hasRemoteSession(): Boolean = !readRemoteSession().isNullOrBlank()

    fun clearRemoteSession() {
        prefs?.edit()?.remove(KEY_NIP46)?.commit()
    }

    fun saveAiSession(session: String) {
        prefs?.edit()?.putString(KEY_AI_SESSION, session)?.apply()
    }

    fun readAiSession(): String? = prefs?.getString(KEY_AI_SESSION, null)

    fun hasAiSession(): Boolean = !readAiSession().isNullOrBlank()

    fun clearAiSession() {
        prefs?.edit()?.remove(KEY_AI_SESSION)?.commit()
    }

    fun saveNwcUri(uri: String) {
        prefs?.edit()?.putString(KEY_NWC_URI, uri)?.apply()
    }

    fun readNwcUri(): String? = prefs?.getString(KEY_NWC_URI, null)

    fun hasNwcUri(): Boolean = !readNwcUri().isNullOrBlank()

    fun clearNwcUri() {
        prefs?.edit()?.remove(KEY_NWC_URI)?.commit()
    }

    fun clearNsec() {
        memorySecret = null
        prefs?.edit()?.remove(KEY_NSEC)?.commit()
    }

    fun clear() {
        memorySecret = null
        // Logout must be durable: commit the removal instead of scheduling it.
        prefs?.edit()
            ?.remove(KEY_NSEC)
            ?.remove(KEY_NIP46)
            ?.remove(KEY_AI_SESSION)
            ?.remove(KEY_NWC_URI)
            ?.commit()
    }

    companion object {
        private const val PREFS_FILE = "pocketzap_secure_vault"
        private const val KEY_NSEC = "nostr_nsec"
        private const val KEY_NIP46 = "nip46_session"
        private const val KEY_AI_SESSION = "ai_session"
        private const val KEY_NWC_URI = "nwc_uri"

        fun create(context: Context): SecretVault {
            val appContext = context.applicationContext
            return try {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                @Suppress("DEPRECATION")
                val prefs = EncryptedSharedPreferences.create(
                    appContext,
                    PREFS_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
                SecretVault(prefs, null)
            } catch (t: Throwable) {
                SecretVault(null, t.message ?: t::class.java.simpleName)
            }
        }
    }
}
