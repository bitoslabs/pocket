package space.bitos.pocketzap.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    val accentBright = Color(0xFFA97CFF)
    val accentDeep = Color(0xFF5A31C8)
}

/** Layered gradients that give native surfaces depth on top of the base tokens. */
object PzGradients {
    val card = Brush.linearGradient(listOf(PzColors.surface, PzColors.surface2))
    val hero = Brush.linearGradient(listOf(Color(0xFF8152F0), PzColors.accentDeep))
    val accent = Brush.linearGradient(listOf(PzColors.accentBright, PzColors.accent))
}

object PzShapes {
    val control = RoundedCornerShape(14.dp)
    val tile = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(20.dp)
    val hero = RoundedCornerShape(24.dp)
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

private val PocketZapShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val PocketZapTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        ),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun PocketZapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PocketZapColorScheme,
        typography = PocketZapTypography,
        shapes = PocketZapShapes,
        content = content,
    )
}
