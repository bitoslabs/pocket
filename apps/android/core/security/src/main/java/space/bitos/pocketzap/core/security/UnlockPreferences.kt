package space.bitos.pocketzap.core.security

import android.content.Context
import android.content.SharedPreferences

/**
 * Non-secret security preference. Kept separate from the vault so toggling the
 * unlock requirement never touches the encrypted nsec.
 */
class UnlockPreferences private constructor(private val prefs: SharedPreferences) {
    var requireUnlock: Boolean
        get() = prefs.getBoolean(KEY_REQUIRE_UNLOCK, false)
        set(value) {
            prefs.edit().putBoolean(KEY_REQUIRE_UNLOCK, value).apply()
        }

    var autoLockSeconds: Int
        get() = prefs.getInt(KEY_AUTO_LOCK_SECONDS, 0)
        set(value) {
            prefs.edit().putInt(KEY_AUTO_LOCK_SECONDS, value.coerceAtLeast(0)).apply()
        }

    companion object {
        private const val PREFS_FILE = "pocketzap_security"
        private const val KEY_REQUIRE_UNLOCK = "require_unlock"
        private const val KEY_AUTO_LOCK_SECONDS = "auto_lock_seconds"

        fun create(context: Context): UnlockPreferences {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            return UnlockPreferences(prefs)
        }
    }
}
