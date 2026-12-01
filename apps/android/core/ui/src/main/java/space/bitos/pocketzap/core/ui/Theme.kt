package space.bitos.pocketzap.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import space.bitos.pocketzap.core.designsystem.PocketZapColors

/** Material colors derived from the canonical shared design tokens. */
object PzColors {
    val bg = Color(PocketZapColors.bg)
    val surface = Color(PocketZapColors.surface)
    val surface2 = Color(PocketZapColors.surface2)
    val surface3 = Color(PocketZapColors.surface3)
    val border = Color(PocketZapColors.border)
    val borderSoft = Color(PocketZapColors.borderSoft)
    val text = Color(PocketZapColors.text)
    val text2 = Color(PocketZapColors.text2)
    val muted = Color(PocketZapColors.muted)
    val accent = Color(PocketZapColors.accent)
    val zap = Color(PocketZapColors.zap)
    val income = Color(PocketZapColors.income)
    val expense = Color(PocketZapColors.expense)
}

private val PocketZapColorScheme = darkColorScheme(
    primary = PzColors.accent,
    onPrimary = Color.White,
    primaryContainer = PzColors.surface3,
    onPrimaryContainer = PzColors.text,
    secondary = PzColors.zap,
    onSecondary = PzColors.bg,
    background = PzColors.bg,
    onBackground = PzColors.text,
    surface = PzColors.surface,
    onSurface = PzColors.text,
    surfaceVariant = PzColors.surface2,
    onSurfaceVariant = PzColors.text2,
    outline = PzColors.border,
    error = PzColors.expense,
    onError = Color.White,
)

@Composable
fun PocketZapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PocketZapColorScheme,
        typography = Typography(),
        content = content,
    )
}
