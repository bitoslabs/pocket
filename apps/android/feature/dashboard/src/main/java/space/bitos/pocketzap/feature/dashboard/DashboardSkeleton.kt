package space.bitos.pocketzap.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Savings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzHeroCard
import space.bitos.pocketzap.core.ui.PzShapes
import space.bitos.pocketzap.core.ui.PzSkeletonBox
import space.bitos.pocketzap.core.ui.PzSkeletonCircle
import space.bitos.pocketzap.core.ui.PzSkeletonLine
import space.bitos.pocketzap.core.ui.rememberPzShimmerBrush

/**
 * Full Home Dashboard skeleton layout shown during initial load while the
 * Rust core initializes and computes the first snapshot.
 */
@Composable
internal fun DashboardSkeletonContent(compact: Boolean) {
    val surfaceShimmer = rememberPzShimmerBrush(onAccent = false)
    val heroShimmer = rememberPzShimmerBrush(onAccent = true)
    val spacing = if (compact) PocketZapSpacing.md.dp else PocketZapSpacing.xl.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Loading home dashboard" },
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        BalanceHeroSkeleton(heroShimmer)
        QuickActionsSkeleton(surfaceShimmer)
        JournalCheckInSkeleton(surfaceShimmer)
        AnalyticsSkeletonCard(surfaceShimmer)
        PeriodTotalsSkeletonCard(surfaceShimmer)
        RecentActivitySkeletonCard(surfaceShimmer)
    }
}

/**
 * Inline skeleton for the weekly spending analytics card while secondary
 * analytics queries finish after the hero balance has already rendered.
 */
@Composable
internal fun DashboardAnalyticsSkeletonCard() {
    val shimmer = rememberPzShimmerBrush(onAccent = false)
    AnalyticsSkeletonCard(shimmer)
}

@Composable
private fun BalanceHeroSkeleton(brush: Brush) {
    PzHeroCard(watermark = Icons.Filled.Savings) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PzSkeletonLine(widthFraction = 0.32f, height = 12.dp, brush = brush)
            PzSkeletonBox(
                modifier = Modifier
                    .width(44.dp)
                    .height(12.dp),
                shape = RoundedCornerShape(6.dp),
                brush = brush,
            )
        }
        Spacer(Modifier.height(4.dp))
        PzSkeletonLine(widthFraction = 0.62f, height = 34.dp, brush = brush)
        Spacer(Modifier.height(2.dp))
        PzSkeletonLine(widthFraction = 0.44f, height = 12.dp, brush = brush)
    }
}

@Composable
private fun QuickActionsSkeleton(brush: Brush) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        repeat(3) {
            PzSkeletonBox(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .border(1.dp, PzColors.borderSoft, PzShapes.control),
                shape = PzShapes.control,
                brush = brush,
            )
        }
    }
}

@Composable
private fun JournalCheckInSkeleton(brush: Brush) {
    PzCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            PzSkeletonLine(widthFraction = 0.42f, height = 16.dp, brush = brush)
            PzSkeletonLine(widthFraction = 0.68f, height = 12.dp, brush = brush)
            Row(
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(5) {
                    PzSkeletonBox(
                        modifier = Modifier.size(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        brush = brush,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsSkeletonCard(brush: Brush) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PzSkeletonLine(widthFraction = 0.28f, height = 10.dp, brush = brush)
                PzSkeletonLine(widthFraction = 0.56f, height = 16.dp, brush = brush)
                PzSkeletonLine(widthFraction = 0.46f, height = 12.dp, brush = brush)
            }
            PzSkeletonBox(
                modifier = Modifier
                    .width(56.dp)
                    .height(22.dp),
                shape = RoundedCornerShape(11.dp),
                brush = brush,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val heights = listOf(42.dp, 74.dp, 56.dp, 84.dp)
            heights.forEach { barHeight ->
                PzSkeletonBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(barHeight),
                    shape = RoundedCornerShape(8.dp),
                    brush = brush,
                )
            }
        }
    }
}

@Composable
private fun PeriodTotalsSkeletonCard(brush: Brush) {
    PzCard {
        PzSkeletonLine(widthFraction = 0.26f, height = 10.dp, brush = brush)
        PzSkeletonLine(widthFraction = 0.38f, height = 16.dp, brush = brush)
        Spacer(Modifier.height(2.dp))
        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                repeat(2) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(PzShapes.tile)
                            .background(PzColors.surface2.copy(alpha = 0.55f))
                            .border(1.dp, PzColors.borderSoft, PzShapes.tile)
                            .padding(PocketZapSpacing.md.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                    ) {
                        PzSkeletonCircle(size = 32.dp, brush = brush)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PzSkeletonLine(widthFraction = 0.65f, height = 10.dp, brush = brush)
                            PzSkeletonLine(widthFraction = 0.90f, height = 14.dp, brush = brush)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentActivitySkeletonCard(brush: Brush) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PzSkeletonLine(widthFraction = 0.22f, height = 10.dp, brush = brush)
                PzSkeletonLine(widthFraction = 0.44f, height = 16.dp, brush = brush)
            }
            PzSkeletonBox(
                modifier = Modifier
                    .width(52.dp)
                    .height(14.dp),
                shape = RoundedCornerShape(7.dp),
                brush = brush,
            )
        }
        Spacer(Modifier.height(2.dp))
        repeat(3) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzSkeletonBox(
                    modifier = Modifier.size(34.dp),
                    shape = RoundedCornerShape(11.dp),
                    brush = brush,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PzSkeletonLine(widthFraction = 0.62f, height = 13.dp, brush = brush)
                    PzSkeletonLine(widthFraction = 0.38f, height = 10.dp, brush = brush)
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    PzSkeletonBox(
                        modifier = Modifier
                            .width(64.dp)
                            .height(13.dp),
                        shape = RoundedCornerShape(6.dp),
                        brush = brush,
                    )
                    PzSkeletonBox(
                        modifier = Modifier
                            .width(34.dp)
                            .height(10.dp),
                        shape = RoundedCornerShape(5.dp),
                        brush = brush,
                    )
                }
            }
            if (index < 2) {
                PzDivider()
            }
        }
    }
}
