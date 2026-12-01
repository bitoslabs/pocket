package space.bitos.pocketzap.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.CategorySpending
import space.bitos.pocketzap.core.rustbridge.PeriodTotals
import space.bitos.pocketzap.core.rustbridge.SyncStatus
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.budgetHealthColor
import space.bitos.pocketzap.core.ui.budgetHealthLabel
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.txTypeColor
import space.bitos.pocketzap.core.ui.txTypeLabel

@Composable
fun DashboardScreen(viewModel: DashboardViewModel = viewModel()) {
    val state = viewModel.state
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PocketZapSpacing.base.dp,
            end = PocketZapSpacing.base.dp,
            top = PocketZapSpacing.lg.dp,
            bottom = PocketZapSpacing.xxl.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Dashboard",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        text = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()),
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = { viewModel.load() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = PzColors.accent)
                }
            }
        }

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
            item {
                PzCard {
                    Text(
                        "Cash balance",
                        style = MaterialTheme.typography.labelMedium,
                        color = PzColors.muted,
                    )
                    val primaryUnit = snapshot.balancesByCurrency.keys.firstOrNull()
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            formatAmount(snapshot.primaryCashBalance, primaryUnit),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.text,
                        )
                        if (primaryUnit != null) {
                            Spacer(Modifier.padding(start = 6.dp))
                            Text(
                                primaryUnit,
                                style = MaterialTheme.typography.bodyMedium,
                                color = PzColors.muted,
                            )
                        }
                    }
                    if (snapshot.balancesByCurrency.isNotEmpty()) {
                        PzDivider()
                        snapshot.balancesByCurrency.forEach { (currency, amount) ->
                            PzKeyValueRow(
                                label = currency,
                                value = formatAmount(amount, currency),
                                valueColor = PzColors.text,
                            )
                        }
                    }
                    Text(
                        "Owner: ${snapshot.owner}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
            }

            item { PeriodTotalsCard(snapshot.periodTotals) }

            if (state.spending.isNotEmpty()) {
                item { SpendingCard(state.spending) }
            }

            item {
                PzCard {
                    PzSectionTitle("Asset positions")
                    if (snapshot.assetPositions.isEmpty()) {
                        Text(
                            "No investment positions yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.muted,
                        )
                    } else {
                        snapshot.assetPositions.forEach { (assetId, position) ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        viewModel.assetName(assetId),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PzColors.text,
                                    )
                                    Text(
                                        "${formatAmount(position.quantity)} units",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PzColors.text2,
                                    )
                                }
                                Text(
                                    "Cost basis ${formatAmount(position.costBasis)} · " +
                                        "Invested ${formatAmount(position.invested)} · " +
                                        "Returned ${formatAmount(position.returned)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PzColors.muted,
                                )
                            }
                        }
                    }
                }
            }

            item { SyncStatusCard(snapshot.sync) }
        }

        item { BudgetAlertsCard(state.budgetAlerts, viewModel::budgetName) }

        item {
            PzCard {
                PzSectionTitle("Recent activity")
                if (state.recentTransactions.isEmpty()) {
                    PzEmpty(
                        icon = Icons.Filled.Sync,
                        title = "Nothing recorded yet",
                        subtitle = "Add a transaction from the Ledger tab to see it here.",
                    )
                } else {
                    state.recentTransactions.forEach { tx ->
                        TransactionRow(tx)
                        PzDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodTotalsCard(totals: PeriodTotals) {
    PzCard {
        PzSectionTitle("This month")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Metric("Income", totals.income, PzColors.income)
            Metric("Expenses", totals.expenses, PzColors.expense)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Metric("Invested", totals.invested, PzColors.zap)
            Metric("Returned", totals.returned, PzColors.income)
        }
        PzDivider()
        PzKeyValueRow(
            label = "Net cash flow",
            value = formatAmount(totals.netCashFlow),
            valueColor = if (totals.netCashFlow >= 0) PzColors.income else PzColors.expense,
        )
        if (totals.adjustments != 0.0) {
            PzKeyValueRow(label = "Adjustments", value = formatAmount(totals.adjustments))
        }
    }
}

@Composable
private fun Metric(label: String, value: Double, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = PzColors.muted)
        Text(
            formatAmount(value),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

@Composable
private fun SyncStatusCard(sync: SyncStatus) {
    PzCard {
        PzSectionTitle("Sync")
        PzKeyValueRow(label = "Status", value = sync.status)
        PzKeyValueRow(label = "Online", value = if (sync.online) "Yes" else "No")
        PzKeyValueRow(label = "Pending", value = sync.pending.toString())
        PzKeyValueRow(label = "Last synced", value = formatDate(sync.lastSyncedAt))
        if (sync.error.isNotBlank()) {
            Text(sync.error, style = MaterialTheme.typography.bodySmall, color = PzColors.expense)
        }
    }
}

@Composable
private fun BudgetAlertsCard(alerts: List<BudgetProgress>, nameFor: (String) -> String) {
    PzCard {
        PzSectionTitle("Budget alerts")
        if (alerts.isEmpty()) {
            Text(
                "All budgets are on track.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            alerts.forEach { progress ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Warning,
                                contentDescription = null,
                                tint = budgetHealthColor(progress.health),
                            )
                            Text(
                                " ${nameFor(progress.budgetId)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PzColors.text,
                            )
                        }
                        Text(
                            "${progress.percentage.toInt()}% · ${budgetHealthLabel(progress.health)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = budgetHealthColor(progress.health),
                        )
                    }
                    PzProgressBar(
                        progress = (progress.percentage / 100.0).toFloat(),
                        color = budgetHealthColor(progress.health),
                    )
                    Text(
                        "${formatAmount(progress.spent)} of ${formatAmount(progress.limit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionRow(tx: Transaction) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tx.description?.takeIf { it.isNotBlank() } ?: txTypeLabel(tx.type),
                style = MaterialTheme.typography.bodyMedium,
                color = PzColors.text,
            )
            Text(
                "${txTypeLabel(tx.type)} · ${formatDate(tx.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        }
        Text(
            displayAmount(tx),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = txTypeColor(tx.type),
        )
    }
}

private fun displayAmount(tx: Transaction): String {
    val sign = when (tx.type) {
        "income", "investment_return" -> "+"
        "expense", "investment" -> "-"
        "adjustment" -> if (tx.direction == "out") "-" else "+"
        else -> ""
    }
    return "$sign${formatAmount(tx.amount, tx.unit)} ${tx.unit}"
}


@Composable
private fun SpendingCard(spending: List<CategorySpending>) {
    PzCard {
        PzSectionTitle("Spending by category", actionLabel = null)
        Text(
            "Last 30 days",
            style = MaterialTheme.typography.labelSmall,
            color = PzColors.muted,
        )
        spending.take(6).forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${item.icon} ${item.name}",
                        modifier = Modifier.weight(1f),
                        color = PzColors.text,
                    )
                    Text(
                        formatAmount(item.amount),
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.text2,
                    )
                    Text(
                        "${item.percentage.toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                PzProgressBar(
                    progress = (item.percentage / 100.0).toFloat(),
                    color = categoryColor(item.color),
                )
            }
        }
    }
}

private fun categoryColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(PzColors.accent)
