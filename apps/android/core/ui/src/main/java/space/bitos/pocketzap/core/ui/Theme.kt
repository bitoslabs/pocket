package space.bitos.pocketzap.core.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.bitos.pocketzap.core.designsystem.PocketZapColors
import space.bitos.pocketzap.core.designsystem.PocketZapColorsLight

// ---------------------------------------------------------------------------
// Appearance model (mirrors the web theme picker)
// ---------------------------------------------------------------------------

enum class PzThemeMode(val key: String, val label: String) {
    System("system", "System"),
    Light("light", "Light"),
    Dark("dark", "Dark");

    companion object {
        fun fromKey(key: String?): PzThemeMode =
            entries.firstOrNull { it.key == key } ?: Light
    }
}

enum class PzFontStyle(val key: String, val label: String) {
    System("system", "System"),
    Chanthavong("chanthavong", "Chanthavong"),
    Serif("serif", "Serif"),
    Mono("mono", "Mono"),
    Playful("playful", "Playful");

    companion object {
        fun fromKey(key: String?): PzFontStyle =
            entries.firstOrNull { it.key == key } ?: System
    }
}

enum class PzTextSize(val key: String, val label: String, val scale: Float) {
    Small("small", "A-", 0.90f),
    Default("default", "A", 1.00f),
    Large("large", "A+", 1.12f);

    companion object {
        fun fromKey(key: String?): PzTextSize =
            entries.firstOrNull { it.key == key } ?: Default
    }
}

data class PzAccentPreset(val name: String, val hex: String)

object PzAccents {
    const val DEFAULT_HEX = "#16A34A"

    val presets = listOf(
        PzAccentPreset("Violet", "#8B5CF6"),
        PzAccentPreset("Indigo", "#6366F1"),
        PzAccentPreset("Blue", "#3B82F6"),
        PzAccentPreset("Cyan", "#22D3EE"),
        PzAccentPreset("Emerald", "#16A34A"),
        PzAccentPreset("Amber", "#F59E0B"),
        PzAccentPreset("Orange", "#F97316"),
        PzAccentPreset("Rose", "#F43F5E"),
        PzAccentPreset("Pink", "#EC4899"),
        PzAccentPreset("Teal", "#14B8A6"),
        PzAccentPreset("Green", "#22C55E"),
        PzAccentPreset("Lime", "#84CC16"),
        PzAccentPreset("Red", "#EF4444"),
        PzAccentPreset("Brown", "#A16207"),
        PzAccentPreset("Slate", "#64748B"),
    )
}

data class PocketZapThemeState(
    val mode: PzThemeMode = PzThemeMode.Light,
    val accentHex: String = PzAccents.DEFAULT_HEX,
    val font: PzFontStyle = PzFontStyle.System,
    val compact: Boolean = false,
    val textSize: PzTextSize = PzTextSize.Default,
)

class PocketZapThemeController(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "pocketzap_appearance",
        Context.MODE_PRIVATE,
    )

    var state by mutableStateOf(load())
        private set

    init {
        migrateLegacyDefaults()
    }

    private fun migrateLegacyDefaults() {
        if (prefs.getInt("app_appearance_version", 0) >= 2) return
        if (state.mode == PzThemeMode.Dark && state.accentHex.equals("#8B5CF6", ignoreCase = true)) {
            state = state.copy(mode = PzThemeMode.Light, accentHex = PzAccents.DEFAULT_HEX)
            persist()
        }
        prefs.edit().putInt("app_appearance_version", 2).apply()
    }

    fun setMode(mode: PzThemeMode) {
        state = state.copy(mode = mode)
        persist()
    }

    fun setAccent(hex: String) {
        state = state.copy(accentHex = normalizeAccent(hex))
        persist()
    }

    fun setFont(font: PzFontStyle) {
        state = state.copy(font = font)
        persist()
    }

    fun setTextSize(size: PzTextSize) {
        state = state.copy(textSize = size)
        persist()
    }

    fun setCompact(compact: Boolean) {
        state = state.copy(compact = compact)
        persist()
    }

    private fun load(): PocketZapThemeState = PocketZapThemeState(
        mode = PzThemeMode.fromKey(prefs.getString("app_theme", null)),
        accentHex = normalizeAccent(prefs.getString("app_accent", null)),
        font = PzFontStyle.fromKey(prefs.getString("app_font", null)),
        compact = prefs.getBoolean("app_compact", false),
        textSize = PzTextSize.fromKey(prefs.getString("app_text_size", null)),
    )

    private fun persist() {
        prefs.edit()
            .putString("app_theme", state.mode.key)
            .putString("app_accent", state.accentHex)
            .putString("app_font", state.font.key)
            .putBoolean("app_compact", state.compact)
            .putString("app_text_size", state.textSize.key)
            .apply()
    }

    private fun normalizeAccent(raw: String?): String {
        val value = raw?.trim()?.removePrefix("#") ?: return PzAccents.DEFAULT_HEX
        val expanded = if (value.length == 3) {
            value.map { "$it$it" }.joinToString("")
        } else {
            value
        }
        return if (expanded.length == 6 && expanded.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            "#${expanded.uppercase()}"
        } else {
            PzAccents.DEFAULT_HEX
        }
    }
}

@Composable
fun rememberPocketZapThemeController(): PocketZapThemeController {
    val context = LocalContext.current
    return remember { PocketZapThemeController(context) }
}

// ---------------------------------------------------------------------------
// Palettes
// ---------------------------------------------------------------------------

data class PocketZapPalette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val border: Color,
    val borderSoft: Color,
    val text: Color,
    val text2: Color,
    val muted: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentBright: Color,
    val zap: Color,
    val income: Color,
    val expense: Color,
)

private fun parseAccent(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }
        .getOrDefault(Color(PocketZapColors.accent))

private fun pocketZapPalette(dark: Boolean, accentHex: String): PocketZapPalette {
    val accent = parseAccent(accentHex)
    val accentDeep = lerp(accent, Color.Black, if (dark) 0.34f else 0.28f)
    val accentBright = lerp(accent, Color.White, if (dark) 0.24f else 0.18f)
    return if (dark) {
        PocketZapPalette(
            dark = true,
            bg = Color(PocketZapColors.bg),
            surface = Color(PocketZapColors.surface),
            surface2 = Color(PocketZapColors.surface2),
            surface3 = Color(PocketZapColors.surface3),
            border = Color(PocketZapColors.border),
            borderSoft = Color(PocketZapColors.borderSoft),
            text = Color(PocketZapColors.text),
            text2 = Color(PocketZapColors.text2),
            muted = Color(PocketZapColors.muted),
            accent = accent,
            accentDeep = accentDeep,
            accentBright = accentBright,
            zap = Color(PocketZapColors.zap),
            income = Color(PocketZapColors.income),
            expense = Color(PocketZapColors.expense),
        )
    } else {
        PocketZapPalette(
            dark = false,
            bg = Color(PocketZapColorsLight.bg),
            surface = Color(PocketZapColorsLight.surface),
            surface2 = Color(PocketZapColorsLight.surface2),
            surface3 = Color(PocketZapColorsLight.surface3),
            border = Color(PocketZapColorsLight.border),
            borderSoft = Color(PocketZapColorsLight.borderSoft),
            text = Color(PocketZapColorsLight.text),
            text2 = Color(PocketZapColorsLight.text2),
            muted = Color(PocketZapColorsLight.muted),
            accent = accent,
            accentDeep = accentDeep,
            accentBright = accentBright,
            zap = Color(PocketZapColorsLight.zap),
            income = Color(PocketZapColorsLight.income),
            expense = Color(PocketZapColorsLight.expense),
        )
    }
}

val LocalPocketZapPalette = staticCompositionLocalOf {
    pocketZapPalette(dark = true, accentHex = PzAccents.DEFAULT_HEX)
}

val LocalPocketZapCompact = staticCompositionLocalOf { false }

val LocalPocketZapThemeController = staticCompositionLocalOf<PocketZapThemeController?> { null }

/** Palette accessors backed by the active [PocketZapTheme] scope. */
object PzColors {
    val bg: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.bg
    val surface: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.surface
    val surface2: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.surface2
    val surface3: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.surface3
    val border: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.border
    val borderSoft: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.borderSoft
    val text: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.text
    val text2: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.text2
    val muted: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.muted
    val accent: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.accent
    val accentDeep: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.accentDeep
    val accentBright: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.accentBright
    val zap: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.zap
    val income: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.income
    val expense: Color @Composable @ReadOnlyComposable get() = LocalPocketZapPalette.current.expense
}

object PzGradients {
    val card: Brush
        @Composable @ReadOnlyComposable
        get() {
            val palette = LocalPocketZapPalette.current
            return Brush.linearGradient(listOf(palette.surface, palette.surface2))
        }

    val hero: Brush
        @Composable @ReadOnlyComposable
        get() {
            val palette = LocalPocketZapPalette.current
            return Brush.linearGradient(listOf(palette.accentBright, palette.accentDeep))
        }

    val accent: Brush
        @Composable @ReadOnlyComposable
        get() {
            val palette = LocalPocketZapPalette.current
            return Brush.linearGradient(listOf(palette.accentBright, palette.accent))
        }
}

object PzShapes {
    val control = RoundedCornerShape(14.dp)
    val tile = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(20.dp)
    val hero = RoundedCornerShape(24.dp)
}

// ---------------------------------------------------------------------------
// Theme
// ---------------------------------------------------------------------------

private fun pocketZapScheme(palette: PocketZapPalette, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = palette.accent,
        onPrimary = Color.White,
        primaryContainer = palette.surface3,
        onPrimaryContainer = palette.text,
        secondary = palette.zap,
        onSecondary = palette.bg,
        background = palette.bg,
        onBackground = palette.text,
        surface = palette.surface,
        onSurface = palette.text,
        surfaceVariant = palette.surface2,
        onSurfaceVariant = palette.text2,
        outline = palette.border,
        error = palette.expense,
        onError = Color.White,
    )
} else {
    lightColorScheme(
        primary = palette.accent,
        onPrimary = Color.White,
        primaryContainer = palette.surface3,
        onPrimaryContainer = palette.text,
        secondary = palette.zap,
        onSecondary = Color.White,
        background = palette.bg,
        onBackground = palette.text,
        surface = palette.surface,
        onSurface = palette.text,
        surfaceVariant = palette.surface2,
        onSurfaceVariant = palette.text2,
        outline = palette.border,
        error = palette.expense,
        onError = Color.White,
    )
}

private fun TextStyle.withFamily(family: FontFamily): TextStyle = copy(fontFamily = family)

private fun pocketZapTypography(style: PzFontStyle): Typography {
    val base = Typography()
    val family = when (style) {
        PzFontStyle.System -> FontFamily.Default
        PzFontStyle.Chanthavong -> FontFamily(Font(R.font.chanthavong))
        PzFontStyle.Serif -> FontFamily.Serif
        PzFontStyle.Mono -> FontFamily.Monospace
        PzFontStyle.Playful -> FontFamily(Font(R.font.rainyhearts))
    }
    return base.copy(
        displayLarge = base.displayLarge.withFamily(family),
        displayMedium = base.displayMedium.withFamily(family),
        displaySmall = base.displaySmall.withFamily(family),
        headlineLarge = base.headlineLarge.withFamily(family),
        headlineMedium = base.headlineMedium.withFamily(family),
        headlineSmall = base.headlineSmall.withFamily(family),
        titleLarge = base.titleLarge.withFamily(family),
        titleMedium = base.titleMedium.withFamily(family),
        titleSmall = base.titleSmall.withFamily(family),
        bodyLarge = base.bodyLarge.withFamily(family),
        bodyMedium = base.bodyMedium.withFamily(family),
        bodySmall = base.bodySmall.withFamily(family),
        labelLarge = base.labelLarge.withFamily(family),
        labelMedium = base.labelMedium.withFamily(family),
        labelSmall = base.labelSmall.withFamily(family),
    )
}

private val PocketZapShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun PocketZapTheme(
    controller: PocketZapThemeController,
    content: @Composable () -> Unit,
) {
    val state = controller.state
    val dark = when (state.mode) {
        PzThemeMode.System -> isSystemInDarkTheme()
        PzThemeMode.Light -> false
        PzThemeMode.Dark -> true
    }
    val palette = pocketZapPalette(dark = dark, accentHex = state.accentHex)
    val density = LocalDensity.current
    val scaledDensity = Density(
        density = density.density,
        fontScale = density.fontScale * state.textSize.scale,
    )
    androidx.compose.runtime.CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalPocketZapPalette provides palette,
        LocalPocketZapCompact provides state.compact,
        LocalPocketZapThemeController provides controller,
    ) {
        MaterialTheme(
            colorScheme = pocketZapScheme(palette, dark),
            typography = pocketZapTypography(state.font),
            shapes = PocketZapShapes,
            content = content,
        )
    }
}
