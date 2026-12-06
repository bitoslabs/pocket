package space.bitos.pocketzap.core.ui

import android.content.Context

/**
 * Non-secret profile display fields shared by the dashboard and settings.
 * The values mirror the kind 0 metadata saved locally on this device.
 */
class ProfilePreferences private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    data class Snapshot(
        val name: String = "",
        val about: String = "",
        val picture: String = "",
        val nip05: String = "",
        val lud16: String = "",
    ) {
        val isEmpty: Boolean
            get() = name.isBlank() && about.isBlank() && picture.isBlank() &&
                nip05.isBlank() && lud16.isBlank()

        val isComplete: Boolean
            get() = name.isNotBlank() && about.isNotBlank() && picture.isNotBlank() &&
                nip05.isNotBlank() && lud16.isNotBlank()
    }

    var name: String
        get() = prefs.getString(KEY_NAME, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_NAME, value.trim()).apply()

    var about: String
        get() = prefs.getString(KEY_ABOUT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_ABOUT, value.trim()).apply()

    var picture: String
        get() = prefs.getString(KEY_PICTURE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PICTURE, value.trim()).apply()

    var nip05: String
        get() = prefs.getString(KEY_NIP05, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_NIP05, value.trim()).apply()

    var lud16: String
        get() = prefs.getString(KEY_LUD16, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LUD16, value.trim()).apply()

    fun snapshot(): Snapshot = Snapshot(name, about, picture, nip05, lud16)

    fun fillBlanks(remote: Snapshot): Snapshot {
        val current = snapshot()
        val merged = Snapshot(
            name = current.name.ifBlank { remote.name },
            about = current.about.ifBlank { remote.about },
            picture = current.picture.ifBlank { remote.picture },
            nip05 = current.nip05.ifBlank { remote.nip05 },
            lud16 = current.lud16.ifBlank { remote.lud16 },
        )
        if (merged != current) {
            name = merged.name
            about = merged.about
            picture = merged.picture
            nip05 = merged.nip05
            lud16 = merged.lud16
        }
        return merged
    }

    fun reset() {
        prefs.edit()
            .remove(KEY_NAME)
            .remove(KEY_ABOUT)
            .remove(KEY_PICTURE)
            .remove(KEY_NIP05)
            .remove(KEY_LUD16)
            .apply()
    }

    companion object {
        private const val PREFS_FILE = "pocketzap.settings"
        private const val KEY_NAME = "profile_name"
        private const val KEY_ABOUT = "profile_about"
        private const val KEY_PICTURE = "profile_picture"
        private const val KEY_NIP05 = "profile_nip05"
        private const val KEY_LUD16 = "profile_lud16"

        fun create(context: Context): ProfilePreferences = ProfilePreferences(context)
    }
}
