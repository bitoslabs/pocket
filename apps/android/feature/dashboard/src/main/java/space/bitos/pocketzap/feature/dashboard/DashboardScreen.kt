package space.bitos.pocketzap.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import space.bitos.pocketzap.core.rustbridge.JournalEntry
import space.bitos.pocketzap.core.rustbridge.JournalMoods
import space.bitos.pocketzap.core.rustbridge.PeriodTotals
import space.bitos.pocketzap.core.rustbridge.RecurringRule
import space.bitos.pocketzap.core.rustbridge.SyncStatus
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.ui.PzAssistantButton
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
import space.bitos.pocketzap.core.ui.PzProfileAvatar
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzQuickAction
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzStatTile
import space.bitos.pocketzap.core.ui.budgetHealthColor
import space.bitos.pocketzap.core.ui.budgetHealthLabel
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.formatDateTime
import space.bitos.pocketzap.core.ui.formatJournalDate
import space.bitos.pocketzap.core.ui.journalMoodEmoji
import space.bitos.pocketzap.core.ui.journalMoodLabel
import space.bitos.pocketzap.core.ui.txTypeColor
import space.bitos.pocketzap.core.ui.txTypeLabel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    onNavigate: (String) -> Unit = {},
    onNewTransaction: (String) -> Unit = {},
    onNewJournal: (String) -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    viewModel: DashboardViewModel = viewModel(),
) {
    val state = viewModel.state
    val compact = LocalPocketZapCompact.current
    var showAlerts by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refreshProfile() }
    val alertCount = state.budgetAlerts.size + state.upcomingRecurring.size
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
            if (compact) PocketZapSpacing.md.dp else PocketZapSpacing.base.dp,
        ),
    ) {
        item {
            DashboardHeader(
                sync = state.snapshot?.sync,
                alertCount = alertCount,
                initial = state.snapshot?.owner?.take(1)?.uppercase() ?: "G",
                profileName = state.profileName,
                profilePicture = state.profilePicture,
                profileNip05 = state.profileNip05,
                onRefresh = viewModel::load,
                onOpenAlerts = { showAlerts = true },
                onOpenAssistant = onOpenAssistant,
                onNavigate = onNavigate,
            )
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
            val hasAccount = snapshot.balancesByCurrency.isNotEmpty()
            val hasEntry = state.recentTransactions.isNotEmpty()
            val hasSync = snapshot.sync.authenticated
            if (!hasAccount || !hasEntry) {
                item {
                    GettingStartedCard(
                        hasAccount = hasAccount,
                        hasEntry = hasEntry,
                        hasSync = hasSync,
                        onNavigate = onNavigate,
                    )
                }
            }

            item { BalanceHero(snapshot) }

            item { QuickActions(onNavigate, onNewTransaction) }

            item {
                JournalCheckInCard(
                    recent = state.recentJournal,
                    onMood = onNewJournal,
                    onOpenJournal = { onNavigate("journal") },
                )
            }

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

        if (showAlerts) {
            AlertsSheet(
                alerts = state.budgetAlerts,
                upcoming = state.upcomingRecurring,
                budgetNameFor = viewModel::budgetName,
                sync = state.snapshot?.sync,
                onDismiss = { showAlerts = false },
                onNavigate = { route ->
                    showAlerts = false
                    onNavigate(route)
                },
            )
        }
    }
}

@Composable
private fun DashboardHeader(
    sync: SyncStatus?,
    alertCount: Int,
    initial: String,
    profileName: String,
    profilePicture: String,
    profileNip05: String,
    onRefresh: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenAssistant: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val themeController = LocalPocketZapThemeController.current
    val dark = when (themeController?.state?.mode) {
        PzThemeMode.System -> isSystemInDarkTheme()
        PzThemeMode.Light -> false
        PzThemeMode.Dark, null -> true
    }
    var menuOpen by remember { mutableStateOf(false) }
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val dateLabel = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())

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
                    text = greeting,
                    style = MaterialTheme.typography.labelMedium,
                    color = PzColors.muted,
                )
                Text(
                    text = "Your financial journey",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (sync != null) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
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

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.xs.dp),
        ) {
            PzAssistantButton(onClick = onOpenAssistant)

            IconButton(onClick = onOpenAlerts) {
                BadgedBox(
                    badge = {
                        if (alertCount > 0) {
                            Badge(
                                containerColor = PzColors.expense,
                                contentColor = Color.White,
                            ) {
                                Text("$alertCount")
                            }
                        }
                    },
                ) {
                    Icon(
                        Icons.Filled.Notifications,
                        contentDescription = "Notifications",
                        tint = PzColors.text2,
                    )
                }
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    PzProfileAvatar(
                        name = profileName.ifBlank { initial },
                        pictureUrl = profilePicture,
                        size = 40.dp,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (profileName.isNotBlank()) {
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        profileName,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (profileNip05.isNotBlank()) {
                                        Text(
                                            profileNip05,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PzColors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            },
                            onClick = {
                                menuOpen = false
                                onNavigate("settings")
                            },
                        )
                        Divider(color = PzColors.borderSoft)
                    }
                    DropdownMenuItem(
                        text = { Text("AI assistant") },
                        onClick = {
                            menuOpen = false
                            onOpenAssistant()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Alerts") },
                        onClick = {
                            menuOpen = false
                            onOpenAlerts()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Refresh") },
                        onClick = {
                            menuOpen = false
                            onRefresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (dark) "Light mode" else "Dark mode") },
                        onClick = {
                            menuOpen = false
                            themeController?.setMode(
                                if (dark) PzThemeMode.Light else PzThemeMode.Dark,
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        onClick = {
                            menuOpen = false
                            onNavigate("settings")
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertsSheet(
    alerts: List<BudgetProgress>,
    upcoming: List<RecurringRule>,
    budgetNameFor: (String) -> String,
    sync: SyncStatus?,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PzColors.surface,
        contentColor = PzColors.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            Text(
                "Notifications",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )

            if (alerts.isEmpty() && upcoming.isEmpty()) {
                Text(
                    "You're all caught up.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PzColors.muted,
                )
            }

            if (alerts.isNotEmpty()) {
                Text(
                    "BUDGET ALERTS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = PzColors.accent,
                )
                alerts.forEach { progress ->
                    val tint = budgetHealthColor(progress.health)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PzIconChip(Icons.Filled.Warning, tint, 32)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                budgetNameFor(progress.budgetId),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = PzColors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${formatAmount(progress.spent)} of ${formatAmount(progress.limit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PzColors.muted,
                            )
                            Spacer(Modifier.height(4.dp))
                            PzProgressBar(
                                progress = (progress.percentage / 100.0).toFloat(),
                                color = tint,
                            )
                        }
                        Text(
                            "${progress.percentage.toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                        )
                    }
                }
            }

            if (upcoming.isNotEmpty()) {
                Text(
                    "UPCOMING",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = PzColors.accent,
                )
                upcoming.take(6).forEach { rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PzIconChip(Icons.Filled.Sync, PzColors.zap, 32)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                rule.name.ifBlank { txTypeLabel(rule.type) },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = PzColors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                formatDateTime(rule.nextDue),
                                style = MaterialTheme.typography.labelSmall,
                                color = PzColors.muted,
                            )
                        }
                        Text(
                            formatAmount(rule.amount, null),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text2,
                        )
                    }
                }
            }

            if (sync != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (sync.online) PzColors.income else PzColors.muted,
                                CircleShape,
                            ),
                    )
                    Text(
                        if (sync.online) "Nostr online" else "Nostr offline",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PzColors.text,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${sync.pending} pending",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onNavigate("budgets") }) {
                    Text("Open budgets", color = PzColors.accent)
                }
                TextButton(onClick = { onNavigate("settings") }) {
                    Text("Settings", color = PzColors.accent)
                }
            }
        }
    }
}

@Composable
private fun BalanceHero(snapshot: DashboardSnapshot) {
    PzHeroCard(watermark = Icons.Filled.Savings) {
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

        val net = snapshot.periodTotals.netCashFlow
        val netLabel = buildString {
            append(if (net >= 0) "+" else "-")
            append(formatAmount(kotlin.math.abs(net), primaryUnit))
            if (primaryUnit != null) {
                append(' ')
                append(primaryUnit)
            }
            append(" this month")
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (net >= 0) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = netLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f),
            )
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
private fun QuickActions(
    onNavigate: (String) -> Unit,
    onNewTransaction: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        PzQuickAction(
            title = "Expense",
            icon = Icons.Filled.ArrowUpward,
            tint = PzColors.expense,
            modifier = Modifier.weight(1f),
        ) { onNewTransaction("expense") }
        PzQuickAction(
            title = "Income",
            icon = Icons.Filled.ArrowDownward,
            tint = PzColors.income,
            modifier = Modifier.weight(1f),
        ) { onNewTransaction("income") }
        PzQuickAction(
            title = "Journal",
            icon = Icons.Filled.EditNote,
            tint = PzColors.zap,
            modifier = Modifier.weight(1f),
        ) { onNavigate("journal") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalCheckInCard(
    recent: JournalEntry?,
    onMood: (String) -> Unit,
    onOpenJournal: () -> Unit,
) {
    PzCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            Text(
                "How was today?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
                textAlign = TextAlign.Center,
            )
            Text(
                "Pick a mood to start a private journal entry.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
                textAlign = TextAlign.Center,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    PocketZapSpacing.sm.dp,
                    Alignment.CenterHorizontally,
                ),
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                JournalMoods.all.forEach { mood ->
                    val label = journalMoodLabel(mood)
                    Surface(
                        onClick = { onMood(mood) },
                        modifier = Modifier
                            .size(48.dp)
                            .semantics { contentDescription = "New journal: $label" },
                        shape = RoundedCornerShape(14.dp),
                        color = PzColors.surface2,
                        border = BorderStroke(1.dp, PzColors.borderSoft),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                journalMoodEmoji(mood),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                    }
                }
            }
        }

        if (recent != null) {
            PzDivider()
            Text(
                "LAST ENTRY",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = PzColors.accent,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    recent.mood?.let(::journalMoodEmoji) ?: "📝",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        recent.title.ifBlank { "Untitled entry" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatJournalDate(recent.createdAt) +
                            (recent.mood?.let { " · ${journalMoodLabel(it)}" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                    Text(
                        recent.text.ifBlank { recent.title },
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.text2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TextButton(
                onClick = onOpenJournal,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Read in journal →", color = PzColors.accent)
            }
        }
    }
}

@Composable
private fun PeriodTotalsCard(totals: PeriodTotals) {
    PzCard {
        PzSectionTitle(
            title = "Cash flow",
            eyebrow = "This month",
            subtitle = "Income, spending and investing at a glance",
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
    val bars = (0 until 4).map { week ->
        val start = today - 27 + week * 7
        val value = (start until start + 7).sumOf { day ->
            values[day.toString()] ?: 0.0
        }
        WeeklyBar(
            day = week.toLong(),
            label = "W${week + 1}",
            value = value,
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
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            PzSectionTitle(
                title = "Spending this month",
                eyebrow = "Analytics",
                subtitle = "Last 4 weeks · ${formatAmount(total)}",
                modifier = Modifier.weight(1f),
            )
            Text(
                trendLabel,
                style = MaterialTheme.typography.labelSmall,
                color = trendTint,
                modifier = Modifier
                    .padding(top = PocketZapSpacing.lg.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(trendTint.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        if (total <= 0.0) {
            Text(
                "No spending in the last 4 weeks.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(108.dp),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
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
                                .fillMaxWidth(0.66f)
                                .height((84.0 * fraction).coerceAtLeast(6.0).dp)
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
                val count = trend?.transactionCount ?: 0
                Text(
                    "Daily avg ${formatAmount(trend?.dailyAverage ?: 0.0)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
                Text(
                    "$count ${if (count == 1) "expense" else "expenses"}",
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Filled.Eco,
                        contentDescription = null,
                        tint = PzColors.accent,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        "GOAL",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = PzColors.accent,
                    )
                }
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
                        "View goal",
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
private fun GettingStartedCard(
    hasAccount: Boolean,
    hasEntry: Boolean,
    hasSync: Boolean,
    onNavigate: (String) -> Unit,
) {
    val completed = listOf(hasAccount, hasEntry).count { it }
    PzCard {
        PzSectionTitle(
            title = when (completed) {
                0 -> "Get started"
                1 -> "One step left"
                else -> "Finish setup"
            },
            eyebrow = "Welcome",
            subtitle = "$completed of 2 required steps complete",
        )
        StepRow(
            number = 1,
            title = "Add a cash account",
            detail = "SATS, LAK, THB, or any currency you use",
            action = "Open ledger",
            completed = hasAccount,
        ) { onNavigate("ledger") }
        StepRow(
            number = 2,
            title = "Record your first entry",
            detail = "Income, expense, transfer, or investment",
            action = "Add entry",
            completed = hasEntry,
        ) { onNavigate("ledger") }
        StepRow(
            number = 3,
            title = "Connect Nostr",
            detail = "Optional end-to-end encrypted sync",
            action = "Open settings",
            completed = hasSync,
        ) { onNavigate("settings") }
    }
}

@Composable
private fun StepRow(
    number: Int,
    title: String,
    detail: String,
    action: String,
    completed: Boolean,
    onTap: () -> Unit,
) {
    val tint = if (completed) PzColors.income else PzColors.accent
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
                .background(
                    if (completed) PzColors.income.copy(alpha = 0.16f) else PzColors.accent,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (completed) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Completed",
                    tint = PzColors.income,
                    modifier = Modifier.size(14.dp),
                )
            } else {
                Text(
                    "$number",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (completed) PzColors.text2 else PzColors.text,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = PzColors.muted)
        }
        Text(
            if (completed) "Done" else action,
            style = MaterialTheme.typography.labelLarge,
            color = tint,
        )
        if (!completed) {
            Text("›", style = MaterialTheme.typography.titleMedium, color = PzColors.muted)
        }
    }
}
