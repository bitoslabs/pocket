package space.bitos.pocketzap.core.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing

private val SplashTop = Color(0xFF0B0912)
private val SplashBottom = Color(0xFF151020)
private val SplashTertiary = Color(0xFF9CA3AF)
private val SplashQuaternary = Color(0xFF6B7280)

@Composable
fun PzSplashScreen(
    modifier: Modifier = Modifier,
    subtitle: String = "Sovereign ledger & private journal",
    version: String = "",
) {
    val context = LocalContext.current
    val appVersion = remember(context, version) {
        version.ifBlank {
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull().orEmpty().ifBlank { "1.0.0" }
        }
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.4f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "splash-logo-scale",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "splash-content-alpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SplashTop, SplashBottom))),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = PocketZapSpacing.xl.dp, vertical = PocketZapSpacing.xxl.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            Spacer(Modifier.weight(2f))

            Box(
                modifier = Modifier
                    .scale(scale)
                    .size(128.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(PzColors.accent.copy(alpha = 0.28f), Color.Transparent),
                            ),
                            CircleShape,
                        ),
                )
                PzBrandMark(
                    modifier = Modifier.size(112.dp),
                    accent = PzColors.accent,
                )
            }

            Spacer(Modifier.height(PocketZapSpacing.xl.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(contentAlpha),
            ) {
                Text(
                    text = "PocketZap",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1).sp,
                    color = Color.White,
                )
                Spacer(Modifier.height(PocketZapSpacing.xs.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = SplashTertiary,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.weight(2f))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(contentAlpha),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "from",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.5.sp,
                        color = SplashQuaternary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = PzColors.accent.copy(alpha = 0.75f),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "BitOS · Nostr",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        color = SplashTertiary,
                    )
                }
                Spacer(Modifier.height(PocketZapSpacing.sm.dp))
                Text(
                    text = "v$appVersion",
                    fontSize = 12.sp,
                    color = SplashQuaternary,
                )
            }
        }
    }
}
