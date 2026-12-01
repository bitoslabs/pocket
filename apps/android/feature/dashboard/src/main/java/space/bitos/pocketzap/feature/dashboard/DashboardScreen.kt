package space.bitos.pocketzap.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.AssetPosition
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.CategorySpending
import space.bitos.pocketzap.core.rustbridge.CategoryTrend
import space.bitos.pocketzap.core.rustbridge.DashboardSnapshot
import space.bitos.pocketzap.core.rustbridge.PeriodTotals
import space.bitos.pocketzap.core.rustbridge.SyncStatus
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzGradients
import space.bitos.pocketzap.core.ui.PzHeroCard
import space.bitos.pocketzap.core.ui.PzIconChip
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.LocalPocketZapCompact
import space.bitos.pocketzap.core.ui.LocalPocketZapThemeController
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzQuickAction
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzStatTile
import space.bitos.pocketzap.core.ui.budgetHealthColor
import space.bitos.pocketzap.core.ui.budgetHealthLabel
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.txTypeColor
import space.bitos.pocketzap.core.ui.txTypeLabel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun DashboardScreen(
    onNavigate: (String) -> Unit = {},
    viewModel: DashboardViewModel = viewModel(),
) {
    val state = viewModel.state
    val compact = LocalPocketZapCompact.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        PzColors.accent.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            ),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
            start = PocketZapSpacing.base.dp,
            end = PocketZapSpacing.base.dp,
            top = if (compact) PocketZapSpacing.md.dp else PocketZapSpacing.lg.dp,
            bottom = if (compact) PocketZapSpacing.lg.dp else PocketZapSpacing.xxl.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(
            if (compact) PocketZapSpacing.sm.dp else PocketZapSpacing.md.dp,
        ),
    ) {
        item { DashboardHeader(sync = state.snapshot?.sync, onRefresh = viewModel::load) }

        if (!state.coreAvailable) {
            item {
                PzBanner(
                    message = "Rust core not bundled. Showing fallback data. " +
                        "Add libpocketzap_ffi.so to core/rust-bridge/src/main/jniLibs/<abi>/.",
                )
            }
        }

        if (state.loading && state.snapshot == null) {
            item { PzLoading() }
        }

        state.error?.let { message ->
            item { PzBanner(message = message, isError = true) }
        }

        val snapshot = state.snapshot
        if (snapshot != null) {
            if (snapshot.balancesByCurrency.isEmpty() && state.recentTransactions.isEmpty()) {
                item { GettingStartedCard(onNavigate) }
            }

            item { BalanceHero(snapshot) }

            item { QuickActions(onNavigate) }

            item { WeeklySpendingCard(state.trend) }

            if (state.budgetProgress.isNotEmpty()) {
                item {
                    BudgetGoalCard(
                        progress = state.budgetProgress.first(),
                        nameFor = viewModel::budgetName,
                        onNavigate = onNavigate,
                    )
                }
            }

            item { PeriodTotalsCard(snapshot.periodTotals) }

            if (state.budgetAlerts.isNotEmpty()) {
                item { BudgetAlertsCard(state.budgetAlerts, viewModel::budgetName) }
            }

            if (state.spending.isNotEmpty()) {
                item { SpendingCard(state.spending) }
            }

            item {
                RecentActivityCard(
                    transactions = state.recentTransactions,
                    onNavigate = onNavigate,
                )
            }

                item { AssetsCard(snapshot, viewModel::assetName) }
            }
        }
    }
}

@Composable
private fun DashboardHeader(sync: SyncStatus?, onRefresh: () -> Unit) {
    val themeController = LocalPocketZapThemeController.current
    val dark = when (themeController?.state?.mode) {
        PzThemeMode.System -> isSystemInDarkTheme()
        PzThemeMode.Light -> false
        PzThemeMode.Dark, null -> true
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .shadow(10.dp, RoundedCornerShape(13.dp))
                    .clip(RoundedCornerShape(13.dp))
                    .background(PzGradients.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column {
                Text(
                    text = "PocketZap",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${
                            when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                                in 5..11 -> "Good morning"
                                in 12..17 -> "Good afternoon"
                                else -> "Good evening"
                            }
                        } · ${SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                    if (sync != null) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    if (sync.online) PzColors.income else PzColors.muted,
                                    CircleShape,
                                ),
                        )
                        Text(
                            text = when {
                                sync.pending > 0 -> "${sync.pending} pending"
                                sync.online -> "Synced"
                                else -> "Offline"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.text2,
                        )
                    }
                }
            }
        }
        if (themeController != null) {
            IconButton(
                onClick = {
                    themeController.setMode(if (dark) PzThemeMode.Light else PzThemeMode.Dark)
                },
            ) {
                Icon(
                    imageVector = if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = if (dark) "Switch to light mode" else "Switch to dark mode",
                    tint = PzColors.accent,
                )
            }
        }
        IconButton(onClick = onRefresh) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = PzColors.accent)
        }
    }
}

@Composable
private fun BalanceHero(snapshot: DashboardSnapshot) {
    PzHeroCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Cash balance",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.82f),
                )
            }
            Text(
                text = "Private",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
            )
        }

        val primaryUnit = snapshot.balancesByCurrency.keys.firstOrNull()
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = formatAmount(snapshot.primaryCashBalance, primaryUnit),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (primaryUnit != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = primaryUnit,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }

        val others = snapshot.balancesByCurrency
            .filterKeys { it != primaryUnit }
            .filterValues { kotlin.math.abs(it) > 0.0000001 }
        if (others.isNotEmpty()) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.18f)),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                others.forEach { (unit, amount) ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = PocketZapSpacing.sm.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = unit,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.70f),
                        )
                        Text(
                            text = formatAmount(amount, unit),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActions(onNavigate: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        PzQuickAction(
            title = "Expense",
            icon = Icons.Filled.ArrowUpward,
            tint = PzColors.expense,
            modifier = Modifier.weight(1f),
        ) { onNavigate("ledger") }
        PzQuickAction(
            title = "Income",
            icon = Icons.Filled.ArrowDownward,
            tint = PzColors.income,
            modifier = Modifier.weight(1f),
        ) { onNavigate("ledger") }
        PzQuickAction(
            title = "Journal",
            icon = Icons.Filled.EditNote,
            tint = PzColors.zap,
            modifier = Modifier.weight(1f),
        ) { onNavigate("journal") }
    }
}

@Composable
private fun PeriodTotalsCard(totals: PeriodTotals) {
    PzCard {
        PzSectionTitle(
            title = "Cash flow",
            eyebrow = "This month",
            subtitle = "Operating totals from the Rust ledger",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            PzStatTile(
                title = "Income",
                value = formatAmount(totals.income),
                tint = PzColors.income,
                icon = Icons.Filled.ArrowDownward,
                modifier = Modifier.weight(1f),
            )
            PzStatTile(
                title = "Expenses",
                value = formatAmount(totals.expenses),
                tint = PzColors.expense,
                icon = Icons.Filled.ArrowUpward,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            PzStatTile(
                title = "Invested",
                value = formatAmount(totals.invested),
                tint = PzColors.zap,
                icon = Icons.Filled.ShowChart,
                modifier = Modifier.weight(1f),
            )
            PzStatTile(
                title = "Net flow",
                value = formatAmount(totals.netCashFlow),
                tint = if (totals.netCashFlow >= 0) PzColors.income else PzColors.expense,
                icon = Icons.Filled.AccountBalanceWallet,
                modifier = Modifier.weight(1f),
            )
        }
        PzDivider()
        PzKeyValueRow(label = "Returned", value = formatAmount(totals.returned), valueColor = PzColors.income)
        if (totals.adjustments != 0.0) {
            PzKeyValueRow(label = "Adjustments", value = formatAmount(totals.adjustments))
        }
    }
}

@Composable
private fun BudgetAlertsCard(alerts: List<BudgetProgress>, nameFor: (String) -> String) {
    PzCard {
        PzSectionTitle(
            title = "Budget alerts",
            eyebrow = "Guardrails",
            subtitle = "Approaching or over limit",
        )
        alerts.take(4).forEach { progress ->
            val tint = budgetHealthColor(progress.health)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzIconChip(icon = Icons.Filled.Warning, tint = tint, size = 32)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = nameFor(progress.budgetId),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = PzColors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${progress.percentage.toInt()}% · ${budgetHealthLabel(progress.health)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    PzProgressBar(
                        progress = (progress.percentage / 100.0).toFloat(),
                        color = tint,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${formatAmount(progress.spent)} of ${formatAmount(progress.limit)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
            }
        }
    }
}

private data class WeeklyBar(val day: Long, val label: String, val value: Double)

@Composable
private fun WeeklySpendingCard(trend: CategoryTrend?) {
    val today = System.currentTimeMillis() / 86_400_000L
    val values = trend?.dailySpending ?: emptyMap()
    val formatter = SimpleDateFormat("EEE", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val bars = (0 until 7).map { index ->
        val day = today - 6 + index
        WeeklyBar(
            day = day,
            label = formatter.format(Date(day * 86_400_000L)),
            value = values[day.toString()] ?: 0.0,
        )
    }
    val maxValue = bars.maxOfOrNull { it.value }?.coerceAtLeast(1.0) ?: 1.0
    val total = bars.sumOf { it.value }
    val trendKey = trend?.trend ?: "stable"
    val trendTint = when (trendKey) {
        "increasing" -> PzColors.expense
        "decreasing" -> PzColors.income
        else -> PzColors.muted
    }
    val trendLabel = when (trendKey) {
        "increasing" -> "Rising"
        "decreasing" -> "Falling"
        else -> "Stable"
    }

    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            PzSectionTitle(
                title = "Weekly spending",
                eyebrow = "Analytics",
                subtitle = "Last 7 days · ${formatAmount(total)}",
                modifier = Modifier.weight(1f),
            )
            Text(
                trendLabel,
                style = MaterialTheme.typography.labelSmall,
                color = trendTint,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(trendTint.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        if (total <= 0.0) {
            Text(
                "No spending in the last 7 days.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(108.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEach { bar ->
                    val fraction = (bar.value / maxValue).toFloat()
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.58f)
                                .height((84.0 * fraction).coerceAtLeast(4.0).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(PzGradients.accent),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            bar.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Daily avg ${formatAmount(trend?.dailyAverage ?: 0.0)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
                Text(
                    "${trend?.transactionCount ?: 0} expenses",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
            }
        }
    }
}

@Composable
private fun BudgetGoalCard(
    progress: BudgetProgress,
    nameFor: (String) -> String,
    onNavigate: (String) -> Unit,
) {
    val tint = budgetHealthColor(progress.health)
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.base.dp),
        ) {
            Box(modifier = Modifier.size(74.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { (progress.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize(),
                    color = tint,
                    trackColor = PzColors.surface3,
                    strokeWidth = 9.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${progress.percentage.toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                    )
                    Text(
                        "used",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "GOAL",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = PzColors.accent,
                )
                Text(
                    nameFor(progress.budgetId),
                    style = MaterialTheme.typography.titleSmall,
                    color = PzColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${formatAmount(progress.spent)} of ${formatAmount(progress.limit)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.text2,
                )
                TextButton(onClick = { onNavigate("budgets") }) {
                    Text(
                        "View budgets",
                        style = MaterialTheme.typography.labelLarge,
                        color = PzColors.accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpendingCard(spending: List<CategorySpending>) {
    PzCard {
        PzSectionTitle(
            title = "Spending by category",
            eyebrow = "Insights",
            subtitle = "Last 30 days",
        )
        spending.take(6).forEach { item ->
            val tint = categoryColor(item.color)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = item.icon, fontSize = 15.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PzColors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatAmount(item.amount),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text2,
                        )
                        Text(
                            text = "${item.percentage.toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    PzProgressBar(
                        progress = (item.percentage / 100.0).toFloat(),
                        color = tint,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentActivityCard(
    transactions: List<Transaction>,
    onNavigate: (String) -> Unit,
) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PzSectionTitle(
                title = "Recent activity",
                eyebrow = "Ledger",
                subtitle = "Newest first",
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onNavigate("ledger") }) {
                Text("View all", color = PzColors.accent, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (transactions.isEmpty()) {
            PzEmpty(
                icon = Icons.Filled.History,
                title = "Nothing recorded yet",
                subtitle = "Add income or expenses from the Ledger to see them here.",
                actionLabel = "Open ledger",
                onAction = { onNavigate("ledger") },
            )
        } else {
            transactions.forEachIndexed { index, tx ->
                TransactionRow(tx)
                if (index != transactions.lastIndex) {
                    PzDivider()
                }
            }
        }
    }
}

@Composable
private fun TransactionRow(tx: Transaction) {
    val tint = txTypeColor(tx.type)
    Row(
        modifier = Modifier.fillMaxWidth().padding(
            vertical = if (LocalPocketZapCompact.current) 2.dp else 4.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PzIconChip(icon = txIcon(tx.type), tint = tint, size = 34)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tx.description?.takeIf { it.isNotBlank() } ?: txTypeLabel(tx.type),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${txTypeLabel(tx.type)} · ${formatDate(tx.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = signedValue(tx),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = tint,
            )
            Text(
                text = tx.unit,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
    }
}

private fun signedValue(tx: Transaction): String {
    val sign = when (tx.type) {
        "income", "investment_return" -> "+"
        "expense", "investment" -> "-"
        "adjustment" -> if (tx.direction == "out") "-" else "+"
        else -> ""
    }
    return "$sign${formatAmount(tx.amount, tx.unit)}"
}

private fun txIcon(type: String): ImageVector = when (type) {
    "income", "investment_return" -> Icons.Filled.ArrowDownward
    "expense", "investment" -> Icons.Filled.ArrowUpward
    "transfer" -> Icons.Filled.SwapHoriz
    else -> Icons.Filled.AccountBalanceWallet
}

@Composable
private fun AssetsCard(snapshot: DashboardSnapshot, nameFor: (String) -> String) {
    PzCard {
        PzSectionTitle(
            title = "Asset positions",
            eyebrow = "Portfolio",
            subtitle = "Quantity and cost basis",
        )
        if (snapshot.assetPositions.isEmpty()) {
            Text(
                "No investment positions yet.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            snapshot.assetPositions.forEach { (assetId, position) ->
                AssetRow(assetId, position, nameFor)
            }
        }
    }
}

@Composable
private fun AssetRow(assetId: String, position: AssetPosition, nameFor: (String) -> String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PzIconChip(icon = Icons.Filled.TrendingUp, tint = PzColors.zap, size = 34)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = nameFor(assetId),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = assetId,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${formatAmount(position.quantity)} units",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = PzColors.text,
            )
            Text(
                text = "Cost ${formatAmount(position.costBasis)}",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
    }
}

@Composable
private fun categoryColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(PzColors.accent)

@Composable
private fun GettingStartedCard(onNavigate: (String) -> Unit) {
    PzCard {
        PzSectionTitle(
            title = "Set up in three steps",
            eyebrow = "Welcome",
            subtitle = "Your local-first zap ledger is ready",
        )
        StepRow(
            number = 1,
            title = "Add a cash account",
            detail = "SATS, LAK, THB, or any currency you use",
            action = "Open ledger",
        ) { onNavigate("ledger") }
        StepRow(
            number = 2,
            title = "Record your first entry",
            detail = "Income, expense, transfer, or investment",
            action = "Add entry",
        ) { onNavigate("ledger") }
        StepRow(
            number = 3,
            title = "Connect Nostr",
            detail = "Optional end-to-end encrypted sync",
            action = "Open settings",
        ) { onNavigate("settings") }
    }
}

@Composable
private fun StepRow(
    number: Int,
    title: String,
    detail: String,
    action: String,
    onTap: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onTap)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(PzGradients.accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$number",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = PzColors.text,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = PzColors.muted)
        }
        Text(
            action,
            style = MaterialTheme.typography.labelLarge,
            color = PzColors.accent,
        )
        Text("›", style = MaterialTheme.typography.titleMedium, color = PzColors.muted)
    }
}
