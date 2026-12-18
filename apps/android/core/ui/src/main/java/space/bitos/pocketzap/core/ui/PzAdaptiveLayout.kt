package space.bitos.pocketzap.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo

/**
 * Adaptive display posture for PocketZap across phones, Flip cover screens,
 * Flip tabletop (half-opened horizontal hinge), and Duo/Book foldables.
 */
enum class PzDisplayPosture {
    CoverCompact,
    PhoneStandard,
    DuoBook,
    FlipTabletop,
}

@Immutable
data class PzWindowPosture(
    val posture: PzDisplayPosture = PzDisplayPosture.PhoneStandard,
    val widthDp: Int = 400,
    val heightDp: Int = 800,
    val hasHinge: Boolean = false,
    val isVerticalHinge: Boolean = false,
    val isHorizontalHinge: Boolean = false,
    val hingeLeftDp: Dp = 0.dp,
    val hingeTopDp: Dp = 0.dp,
    val hingeWidthDp: Dp = 0.dp,
    val hingeHeightDp: Dp = 0.dp,
) {
    val isCoverCompact: Boolean get() = posture == PzDisplayPosture.CoverCompact
    val isTwoPane: Boolean get() = posture == PzDisplayPosture.DuoBook
    val isTabletop: Boolean get() = posture == PzDisplayPosture.FlipTabletop
}

val LocalPzWindowPosture = staticCompositionLocalOf { PzWindowPosture() }

/**
 * Extra bottom spacing scrollable screens should reserve so their last item can
 * scroll clear of the transparent floating bottom bar that overlays content.
 */
val LocalPzBottomBarOverlay = compositionLocalOf { 0.dp }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ProvidePzWindowPosture(content: @Composable () -> Unit) {
    val config = LocalConfiguration.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val activity = remember(context) { context.findActivity() }
    var layoutInfo by remember { mutableStateOf<WindowLayoutInfo?>(null) }

    LaunchedEffect(activity) {
        if (activity == null) return@LaunchedEffect
        WindowInfoTracker.getOrCreate(activity)
            .windowLayoutInfo(activity)
            .collect { info -> layoutInfo = info }
    }

    val widthDp = config.screenWidthDp
    val heightDp = config.screenHeightDp
    val foldingFeature = layoutInfo?.displayFeatures
        ?.filterIsInstance<FoldingFeature>()
        ?.firstOrNull()

    val postureState = remember(widthDp, heightDp, foldingFeature, density.density) {
        val hingeRect = foldingFeature?.bounds
        val isVertical = foldingFeature?.orientation == FoldingFeature.Orientation.VERTICAL
        val isHorizontal = foldingFeature?.orientation == FoldingFeature.Orientation.HORIZONTAL
        val isSeparating = foldingFeature?.isSeparating == true
        val isHalfOpened = foldingFeature?.state == FoldingFeature.State.HALF_OPENED

        val posture = when {
            isHorizontal && isHalfOpened -> PzDisplayPosture.FlipTabletop
            widthDp >= 600 || (isVertical && isSeparating) -> PzDisplayPosture.DuoBook
            widthDp < 340 || heightDp < 420 -> PzDisplayPosture.CoverCompact
            else -> PzDisplayPosture.PhoneStandard
        }

        val leftDp = with(density) { (hingeRect?.left ?: 0).toDp() }
        val topDp = with(density) { (hingeRect?.top ?: 0).toDp() }
        val wDp = with(density) { (hingeRect?.width() ?: 0).toDp() }
        val hDp = with(density) { (hingeRect?.height() ?: 0).toDp() }

        PzWindowPosture(
            posture = posture,
            widthDp = widthDp,
            heightDp = heightDp,
            hasHinge = foldingFeature != null,
            isVerticalHinge = isVertical,
            isHorizontalHinge = isHorizontal,
            hingeLeftDp = leftDp,
            hingeTopDp = topDp,
            hingeWidthDp = wDp,
            hingeHeightDp = hDp,
        )
    }

    val effectiveCompact = LocalPocketZapCompact.current || postureState.isCoverCompact
    CompositionLocalProvider(
        LocalPzWindowPosture provides postureState,
        LocalPocketZapCompact provides effectiveCompact,
    ) {
        content()
    }
}

/**
 * Hinge-aware split container:
 * - On Duo/Book foldables: side-by-side two-pane Row, avoiding the physical hinge occlusion rect.
 * - On Flip tabletop: top/bottom Column split above & below the horizontal hinge.
 * - On standard/cover phones: renders `primaryPane` only.
 */
@Composable
fun PzTwoPaneLayout(
    modifier: Modifier = Modifier,
    primaryWeight: Float = 0.46f,
    primaryPane: @Composable () -> Unit,
    secondaryPane: @Composable () -> Unit,
) {
    val window = LocalPzWindowPosture.current
    when (window.posture) {
        PzDisplayPosture.DuoBook -> {
            val gapDp = if (window.hasHinge && window.isVerticalHinge && window.hingeWidthDp > 0.dp) {
                window.hingeWidthDp
            } else {
                12.dp
            }
            Row(modifier = modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(primaryWeight).fillMaxHeight()) {
                    primaryPane()
                }
                Box(
                    modifier = Modifier
                        .width(gapDp)
                        .fillMaxHeight()
                        .background(PzColors.border.copy(alpha = 0.35f)),
                )
                Box(modifier = Modifier.weight(1f - primaryWeight).fillMaxHeight()) {
                    secondaryPane()
                }
            }
        }
        PzDisplayPosture.FlipTabletop -> {
            val gapDp = if (window.hasHinge && window.isHorizontalHinge && window.hingeHeightDp > 0.dp) {
                window.hingeHeightDp
            } else {
                12.dp
            }
            Column(modifier = modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(0.5f).fillMaxWidth()) {
                    primaryPane()
                }
                Spacer(modifier = Modifier.height(gapDp))
                Box(modifier = Modifier.weight(0.5f).fillMaxWidth()) {
                    secondaryPane()
                }
            }
        }
        else -> {
            Box(modifier = modifier.fillMaxSize()) {
                primaryPane()
            }
        }
    }
}
