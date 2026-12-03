package space.bitos.pocketzap.core.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Supported PocketZap app languages in canonical display order (`lo`, `th`, `en`),
 * matching `docs/i18n-contract.md`.
 */
enum class PzLanguage(
    val code: String,
    val bcp47: String,
    val nativeLabel: String,
    val flag: String,
) {
    Lao("lo", "lo-LA", "ລາວ", "🇱🇦"),
    Thai("th", "th-TH", "ไทย", "🇹🇭"),
    English("en", "en-US", "English", "🇺🇸"),
    ;

    fun toLocale(): Locale = Locale.forLanguageTag(
        if (this == Thai) "th-TH-u-ca-gregory" else bcp47,
    )

    companion object {
        fun fromCode(code: String?): PzLanguage? = when (code?.lowercase()?.take(2)) {
            "lo" -> Lao
            "th" -> Thai
            "en" -> English
            else -> null
        }

        fun deviceDefault(): PzLanguage =
            fromCode(Locale.getDefault().language) ?: English
    }
}

@Stable
class PzLocalizationController internal constructor(
    private val context: Context?,
    initial: PzLanguage,
) {
    private var _language by mutableStateOf(initial)
    val language: PzLanguage
        get() = _language

    fun setLanguage(next: PzLanguage) {
        if (_language == next) return
        _language = next
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_APP_LANG, next.code)
            ?.apply()
    }

    fun t(key: String, vararg args: Pair<String, Any>): String {
        val map = when (language) {
            PzLanguage.Lao -> PzI18nCatalog.lo
            PzLanguage.Thai -> PzI18nCatalog.th
            PzLanguage.English -> PzI18nCatalog.en
        }
        var value = map[key] ?: PzI18nCatalog.en[key] ?: key
        for ((token, replacement) in args) {
            value = value.replace("{$token}", replacement.toString())
        }
        return value
    }

    companion object {
        private const val PREFS_NAME = "pocketzap.settings"
        private const val KEY_APP_LANG = "app_lang"

        fun loadSaved(context: Context): PzLanguage {
            val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_APP_LANG, null)
            return PzLanguage.fromCode(saved) ?: PzLanguage.deviceDefault()
        }
    }
}

val LocalPzLocalization = compositionLocalOf {
    PzLocalizationController(context = null, initial = PzLanguage.English)
}

@Composable
fun rememberPzLocalizationController(): PzLocalizationController {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        PzLocalizationController(context = context, initial = PzLocalizationController.loadSaved(context))
    }
}

@Composable
fun ProvidePzLocalization(
    controller: PzLocalizationController = rememberPzLocalizationController(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalPzLocalization provides controller, content = content)
}

/** Reactive translation lookup with mandatory `active -> en -> key` fallback. */
@Composable
fun pzString(key: String, vararg args: Pair<String, Any>): String =
    LocalPzLocalization.current.t(key, *args)
