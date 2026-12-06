package space.bitos.pocketzap.feature.settings

import android.content.Context
import space.bitos.pocketzap.core.ui.ProfilePreferences

/** Local, non-secret display and price preferences for the settings screen. */
class SettingsPreferences private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("pocketzap.settings", Context.MODE_PRIVATE)
    private val profile = ProfilePreferences.create(context)

    var priceCurrency: String
        get() = prefs.getString(KEY_CURRENCY, "USD")?.uppercase().orEmpty().ifBlank { "USD" }
        set(value) = prefs.edit().putString(KEY_CURRENCY, value.uppercase()).apply()

    var showFiat: Boolean
        get() = prefs.getBoolean(KEY_SHOW_FIAT, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_FIAT, value).apply()

    var rateSource: String
        get() = prefs.getString(KEY_RATE_SOURCE, "auto")?.takeIf { it == "manual" } ?: "auto"
        set(value) = prefs.edit().putString(KEY_RATE_SOURCE, if (value == "manual") "manual" else "auto").apply()

    var manualRate: Double
        get() = prefs.getFloat(KEY_MANUAL_RATE, 0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_MANUAL_RATE, value.toFloat()).apply()

    var profileName: String
        get() = profile.name
        set(value) { profile.name = value }

    var profileAbout: String
        get() = profile.about
        set(value) { profile.about = value }

    var profilePicture: String
        get() = profile.picture
        set(value) { profile.picture = value }

    var profileNip05: String
        get() = profile.nip05
        set(value) { profile.nip05 = value }

    var profileLud16: String
        get() = profile.lud16
        set(value) { profile.lud16 = value }

    fun reset() {
        prefs.edit()
            .remove(KEY_CURRENCY)
            .remove(KEY_SHOW_FIAT)
            .remove(KEY_RATE_SOURCE)
            .remove(KEY_MANUAL_RATE)
            .apply()
        profile.reset()
    }

    companion object {
        private const val KEY_CURRENCY = "price_currency"
        private const val KEY_SHOW_FIAT = "show_fiat"
        private const val KEY_RATE_SOURCE = "rate_source"
        private const val KEY_MANUAL_RATE = "manual_rate"

        fun create(context: Context): SettingsPreferences = SettingsPreferences(context)
    }
}
