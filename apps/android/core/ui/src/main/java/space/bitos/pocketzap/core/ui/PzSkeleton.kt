package space.bitos.pocketzap.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Animated diagonal shimmer brush aligned with PocketZap's light/dark surface
 * tokens. Pass [onAccent] = true when rendering skeleton placeholders on top
 * of the accent hero gradient card.
 */
@Composable
fun rememberPzShimmerBrush(onAccent: Boolean = false): Brush {
    val transition = rememberInfiniteTransition(label = "pzShimmer")
    val translate by transition.animateFloat(
        initialValue = -320f,
        targetValue = 960f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pzShimmerOffset",
    )

    val colors = if (onAccent) {
        listOf(
            Color.White.copy(alpha = 0.16f),
            Color.White.copy(alpha = 0.34f),
            Color.White.copy(alpha = 0.16f),
        )
    } else {
        listOf(
            PzColors.surface2,
            PzColors.surface3.copy(alpha = 0.92f),
            PzColors.surface2,
        )
    }

    return Brush.linearGradient(
        colors = colors,
        start = Offset(translate, 0f),
        end = Offset(translate + 280f, 140f),
    )
}

@Composable
fun PzSkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    brush: Brush = rememberPzShimmerBrush(),
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

@Composable
fun PzSkeletonLine(
    widthFraction: Float = 1f,
    height: Dp = 14.dp,
    modifier: Modifier = Modifier,
    brush: Brush = rememberPzShimmerBrush(),
) {
    PzSkeletonBox(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height),
        shape = RoundedCornerShape(height / 2),
        brush = brush,
    )
}

@Composable
fun PzSkeletonCircle(
    size: Dp,
    modifier: Modifier = Modifier,
    brush: Brush = rememberPzShimmerBrush(),
) {
    PzSkeletonBox(
        modifier = modifier.size(size),
        shape = CircleShape,
        brush = brush,
    )
}
