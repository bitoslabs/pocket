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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
import space.bitos.pocketzap.core.ui.PzBrandMark
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzGradients
import space.bitos.pocketzap.core.ui.PzHeaderIconButton
import space.bitos.pocketzap.core.ui.PzHeroCard
import space.bitos.pocketzap.core.ui.PzIconChip
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzPageHeader
import space.bitos.pocketzap.core.ui.LocalPocketZapCompact
import space.bitos.pocketzap.core.ui.LocalPocketZapThemeController
import space.bitos.pocketzap.core.ui.LocalPzWindowPosture
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.PzTwoPaneLayout
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzProfileAvatar
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzQuickAction
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzStatTile
import space.bitos.pocketzap.core.ui.pzString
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

@OptIn(ExperimentalMaterial3Api::class)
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
    val windowPosture = LocalPzWindowPosture.current
    val context = LocalContext.current
    val uiPrefs = remember(context) {
        context.getSharedPreferences("pocketzap.ui", android.content.Context.MODE_PRIVATE)
    }
    var hideBalances by remember {
        mutableStateOf(uiPrefs.getBoolean("hide_balances", false))
    }
    var showAlerts by remember { mutableStateOf(false) }
    var overviewTab by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        viewModel.refreshIfStale()
        viewModel.refreshProfile()
    }
    val alertCount = state.budgetAlerts.size + state.upcomingRecurring.size
    PullToRefreshBox(
        isRefreshing = state.loading && state.snapshot != null,
        onRefresh = viewModel::load,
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
        val horizontalPad = if (windowPosture.isCoverCompact) PocketZapSpacing.md.dp else PocketZapSpacing.lg.dp
        val contentPadding = PaddingValues(
            start = horizontalPad,
            end = horizontalPad,
            top = if (compact) PocketZapSpacing.md.dp else PocketZapSpacing.lg.dp,
            bottom = if (compact) PocketZapSpacing.lg.dp else PocketZapSpacing.xxl.dp,
        )
        val verticalSpacing = if (compact) PocketZapSpacing.md.dp else PocketZapSpacing.xl.dp

        if (windowPosture.isTwoPane && !(state.loading && state.snapshot == null)) {
            PzTwoPaneLayout(
                primaryWeight = 0.48f,
                primaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = contentPadding,
                        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                    ) {
                        item(key = "header", contentType = "header") {
                            DashboardHeader(
                                sync = state.snapshot?.sync,
                                alertCount = alertCount,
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
                            item(key = "core_unavailable", contentType = "banner") {
                                PzBanner(
                                    message = "Rust core not bundled. Showing fallback data. " +
                                        "Add libpocketzap_ffi.so to core/rust-bridge/src/main/jniLibs/<abi>/.",
                                )
                            }
                        }
                        state.snapshot?.let { snapshot ->
                            val hasAccount = snapshot.balancesByCurrency.isNotEmpty()
                            val hasEntry = state.recentTransactions.isNotEmpty()
                            val hasSync = snapshot.sync.authenticated
                            if (!hasAccount || !hasEntry) {
                                item(key = "getting_started", contentType = "getting_started") {
                                    GettingStartedCard(
                                        hasAccount = hasAccount,
                                        hasEntry = hasEntry,
                                        hasSync = hasSync,
                                        onNavigate = onNavigate,
                                    )
                                }
                            }
                            item(key = "balance_hero", contentType = "hero") {
                                BalanceHero(
                                    snapshot = snapshot,
                                    netWorth = state.netWorth,
                                    hideBalances = hideBalances,
                                    onToggleHideBalances = {
                                        hideBalances = !hideBalances
                                        uiPrefs.edit().putBoolean("hide_balances", hideBalances).apply()
                                        viewModel.saveHideBalances(hideBalances)
                                    },
                                )
                            }
                            item(key = "quick_actions", contentType = "quick_actions") {
                                QuickActions(
                                    onNewTransaction = onNewTransaction,
                                    onNewJournal = onNewJournal,
                                    onOpenAssistant = onOpenAssistant,
                                )
                            }
                            if (state.budgetAlerts.isNotEmpty()) {
                                item(key = "budget_alerts", contentType = "alerts") {
                                    BudgetAlertsCard(state.budgetAlerts, viewModel::budgetName)
                                }
                            }
                            item(key = "journal_checkin", contentType = "journal_checkin") {
                                JournalCheckInCard(
                                    recent = state.recentJournal,
                                    onMood = onNewJournal,
                                    onOpenJournal = { onNavigate("journal") },
                                )
                            }
                        }
                    }
                },
                secondaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = contentPadding,
                        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                    ) {
                        state.snapshot?.let { snapshot ->
                            item(key = "recent_activity", contentType = "recent_activity") {
                                RecentActivityCard(
                                    transactions = state.recentTransactions,
                                    hideBalances = hideBalances,
                                    onNavigate = onNavigate,
                                )
                            }
                            item(key = "spending_overview", contentType = "analytics") {
                                SpendingOverviewCard(
                                    selectedTab = overviewTab,
                                    onSelectTab = { overviewTab = it },
                                    trend = state.trend,
                                    secondaryLoading = state.secondaryLoading,
                                    totals = snapshot.periodTotals,
                                    hideBalances = hideBalances,
                                )
                            }
                            if (state.budgetProgress.isNotEmpty()) {
                                item(key = "budget_goal", contentType = "budget_goal") {
                                    BudgetGoalCard(
                                        progress = state.budgetProgress.first(),
                                        nameFor = viewModel::budgetName,
                                        hideBalances = hideBalances,
                                        onNavigate = onNavigate,
                                    )
                                }
                            }
                            if (state.spending.isNotEmpty()) {
                                item(key = "spending_by_category", contentType = "spending") {
                                    SpendingCard(state.spending, hideBalances = hideBalances)
                                }
                            }
                            item(key = "assets", contentType = "assets") {
                                AssetsCard(snapshot, viewModel::assetName, hideBalances = hideBalances)
                            }
                        }
                    }
                },
            )
        } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        ) {
        item(key = "header", contentType = "header") {
            DashboardHeader(
                sync = state.snapshot?.sync,
                alertCount = alertCount,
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
            item(key = "core_unavailable", contentType = "banner") {
                PzBanner(
                    message = "Rust core not bundled. Showing fallback data. " +
                        "Add libpocketzap_ffi.so to core/rust-bridge/src/main/jniLibs/<abi>/.",
                )
            }
        }

        if (state.loading && state.snapshot == null) {
            item(key = "dashboard_skeleton", contentType = "skeleton") {
                DashboardSkeletonContent(compact = compact)
            }
        }

        state.error?.let { message ->
            item(key = "error_banner", contentType = "banner") {
                PzBanner(message = message, isError = true)
            }
        }

        val snapshot = state.snapshot
        if (snapshot != null) {
            val hasAccount = snapshot.balancesByCurrency.isNotEmpty()
            val hasEntry = state.recentTransactions.isNotEmpty()
            val hasSync = snapshot.sync.authenticated
            if (!hasAccount || !hasEntry) {
                item(key = "getting_started", contentType = "getting_started") {
                    GettingStartedCard(
                        hasAccount = hasAccount,
                        hasEntry = hasEntry,
                        hasSync = hasSync,
                        onNavigate = onNavigate,
                    )
                }
            }

            item(key = "balance_hero", contentType = "hero") {
                BalanceHero(
                    snapshot = snapshot,
                    netWorth = state.netWorth,
                    hideBalances = hideBalances,
                    onToggleHideBalances = {
                        hideBalances = !hideBalances
                        uiPrefs.edit().putBoolean("hide_balances", hideBalances).apply()
                        viewModel.saveHideBalances(hideBalances)
                    },
                )
            }

            item(key = "quick_actions", contentType = "quick_actions") {
                QuickActions(
                    onNewTransaction = onNewTransaction,
                    onNewJournal = onNewJournal,
                    onOpenAssistant = onOpenAssistant,
                )
            }

            if (state.budgetAlerts.isNotEmpty()) {
                item(key = "budget_alerts", contentType = "alerts") {
                    BudgetAlertsCard(state.budgetAlerts, viewModel::budgetName)
                }
            }

            item(key = "recent_activity", contentType = "recent_activity") {
                RecentActivityCard(
                    transactions = state.recentTransactions,
                    hideBalances = hideBalances,
                    onNavigate = onNavigate,
                )
            }

            item(key = "journal_checkin", contentType = "journal_checkin") {
                JournalCheckInCard(
                    recent = state.recentJournal,
                    onMood = onNewJournal,
                    onOpenJournal = { onNavigate("journal") },
                )
            }

            item(key = "spending_overview", contentType = "analytics") {
                SpendingOverviewCard(
                    selectedTab = overviewTab,
                    onSelectTab = { overviewTab = it },
                    trend = state.trend,
                    secondaryLoading = state.secondaryLoading,
                    totals = snapshot.periodTotals,
                    hideBalances = hideBalances,
                )
            }

            if (state.budgetProgress.isNotEmpty()) {
                item(key = "budget_goal", contentType = "budget_goal") {
                    BudgetGoalCard(
                        progress = state.budgetProgress.first(),
                        nameFor = viewModel::budgetName,
                        hideBalances = hideBalances,
                        onNavigate = onNavigate,
                    )
                }
            }

            if (state.spending.isNotEmpty()) {
                item(key = "spending_by_category", contentType = "spending") {
                    SpendingCard(state.spending, hideBalances = hideBalances)
                }
            }

            item(key = "assets", contentType = "assets") {
                AssetsCard(snapshot, viewModel::assetName, hideBalances = hideBalances)
            }
            }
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
    profileName: String,
    profilePicture: String,
    profileNip05: String,
    onRefresh: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenAssistant: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val compact = LocalPocketZapCompact.current
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val firstName = profileName.trim().substringBefore(' ').takeIf { it.isNotBlank() }
    val greetingLine = if (!compact && firstName != null) "$greeting, $firstName" else greeting
    val dateLabel = remember(compact) {
        SimpleDateFormat(
            if (compact) "EEE, MMM d" else "EEEE, MMMM d",
            Locale.getDefault(),
        ).format(Date())
    }
    val syncLabel = sync?.let {
        when {
            it.pending > 0 -> "${it.pending} pending"
            it.online -> "Synced"
            else -> "Offline"
        }
    }
    val statusLine = buildAnnotatedString {
        append(dateLabel)
        if (syncLabel != null) {
            append("  ")
            withStyle(
                SpanStyle(
                    color = if (sync?.online == true) PzColors.income else PzColors.muted,
                ),
            ) {
                append("●")
            }
            append("  ")
            append(syncLabel)
        }
    }

    PzPageHeader(
        icon = Icons.Filled.Bolt,
        title = greetingLine,
        leadingContent = {
            PzBrandMark(
                modifier = Modifier.size(38.dp, 36.dp),
                accent = PzColors.accent,
                outlineColor = PzColors.text,
                wingColor = PzColors.surface2,
            )
        },
        subtitleContent = {
            Text(
                text = statusLine,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        },
        actions = {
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
                PzHeaderIconButton(
                    icon = Icons.Filled.Notifications,
                    contentDescription = "Notifications",
                    onClick = onOpenAlerts,
                )
            }
            PzHeaderIconButton(
                icon = Icons.Filled.AutoAwesome,
                contentDescription = "AI assistant",
                accentStyle = true,
                onClick = onOpenAssistant,
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "Profile and settings" }
                    .clickable { onNavigate("settings") },
                contentAlignment = Alignment.Center,
            ) {
                PzProfileAvatar(
                    name = profileName.ifBlank {
                        if (sync?.authenticated == true) "Nostr" else "Profile"
                    },
                    pictureUrl = profilePicture,
                    size = 36.dp,
                    statusColor = if (sync?.authenticated == true) PzColors.income else PzColors.accent,
                )
            }
        },
    )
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
private fun BalanceHero(
    snapshot: DashboardSnapshot,
    netWorth: space.bitos.pocketzap.core.rustbridge.NetWorthSnapshot? = null,
    hideBalances: Boolean,
    onToggleHideBalances: () -> Unit,
) {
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
                    text = pzString("dashboard.cashBalance"),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.82f),
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onToggleHideBalances)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (hideBalances) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (hideBalances) pzString("privacy.showBalances") else pzString("privacy.hideBalances"),
                    tint = Color.White.copy(alpha = 0.86f),
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = if (hideBalances) pzString("privacy.hidden") else pzString("privacy.private"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.86f),
                )
            }
        }

        val primaryUnit = snapshot.balancesByCurrency.keys.firstOrNull()
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = if (hideBalances) "••••••" else formatAmount(snapshot.primaryCashBalance, primaryUnit),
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
        val netLabel = if (hideBalances) {
            "•••• this month"
        } else {
            buildString {
                append(if (net >= 0) "+" else "-")
                append(formatAmount(kotlin.math.abs(net), primaryUnit))
                if (primaryUnit != null) {
                    append(' ')
                    append(primaryUnit)
                }
                append(" this month")
            }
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
                            text = if (hideBalances) "••••" else formatAmount(amount, unit),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        if (netWorth != null && netWorth.totalInvestments > 0.0) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.18f)),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = PocketZapSpacing.sm.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = pzString("dashboard.netWorth"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Text(
                        text = if (hideBalances) "••••" else "${formatAmount(netWorth.totalNetWorth, netWorth.currency)} ${netWorth.currency}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = pzString("dashboard.investments"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Text(
                        text = if (hideBalances) "••••" else "${formatAmount(netWorth.totalInvestments, netWorth.currency)} ${netWorth.currency}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActions(
    onNewTransaction: (String) -> Unit,
    onNewJournal: (String) -> Unit,
    onOpenAssistant: () -> Unit,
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
            title = pzString("dashboard.scanBill"),
            icon = Icons.Filled.DocumentScanner,
            tint = PzColors.accent,
            modifier = Modifier.weight(1f),
        ) { onOpenAssistant() }
        PzQuickAction(
            title = pzString("nav.journal"),
            icon = Icons.Filled.EditNote,
            tint = PzColors.zap,
            modifier = Modifier.weight(1f),
        ) { onNewJournal("") }
    }
}

private fun isJournalEntryToday(entry: JournalEntry): Boolean {
    val millis = if (entry.createdAt > 1_000_000_000_000L) entry.createdAt else entry.createdAt * 1000L
    val entryCal = Calendar.getInstance().apply { timeInMillis = millis }
    val nowCal = Calendar.getInstance()
    return entryCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
        entryCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalCheckInCard(
    recent: JournalEntry?,
    onMood: (String) -> Unit,
    onOpenJournal: () -> Unit,
) {
    if (recent != null && isJournalEntryToday(recent)) {
        PzCard(modifier = Modifier.clickable(onClick = onOpenJournal)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = PzColors.income,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pzString("dashboard.loggedToday"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (recent.title.isNotBlank()) {
                        Text(
                            text = recent.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = pzString("dashboard.readInJournal"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.accent,
                )
            }
        }
        return
    }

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
private fun SpendingOverviewCard(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    trend: CategoryTrend?,
    secondaryLoading: Boolean,
    totals: PeriodTotals,
    hideBalances: Boolean = false,
) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            Text(
                text = if (selectedTab == 0) "Spending this month" else pzString("dashboard.netCashFlow"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(PzColors.surface2)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OverviewSegmentPill(
                    label = pzString("dashboard.overviewTrend"),
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                )
                OverviewSegmentPill(
                    label = pzString("dashboard.overviewSummary"),
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                )
            }
        }

        if (selectedTab == 0) {
            if (secondaryLoading && trend == null) {
                DashboardAnalyticsSkeletonCard()
            } else {
                WeeklySpendingContent(trend = trend, hideBalances = hideBalances)
            }
        } else {
            PeriodTotalsContent(totals = totals, hideBalances = hideBalances)
        }
    }
}

@Composable
private fun OverviewSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) Color.White else PzColors.text2,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) PzColors.accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun PeriodTotalsContent(totals: PeriodTotals, hideBalances: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        PzStatTile(
            title = pzString("dashboard.incomeMonth"),
            value = if (hideBalances) "••••" else formatAmount(totals.income),
            tint = PzColors.income,
            icon = Icons.Filled.ArrowDownward,
            modifier = Modifier.weight(1f),
        )
        PzStatTile(
            title = pzString("dashboard.expensesMonth"),
            value = if (hideBalances) "••••" else formatAmount(totals.expenses),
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
            title = pzString("dashboard.invested"),
            value = if (hideBalances) "••••" else formatAmount(totals.invested),
            tint = PzColors.zap,
            icon = Icons.AutoMirrored.Filled.ShowChart,
            modifier = Modifier.weight(1f),
        )
        PzStatTile(
            title = "Net flow",
            value = if (hideBalances) "••••" else formatAmount(totals.netCashFlow),
            tint = if (totals.netCashFlow >= 0) PzColors.income else PzColors.expense,
            icon = Icons.Filled.AccountBalanceWallet,
            modifier = Modifier.weight(1f),
        )
    }
    PzDivider()
    PzKeyValueRow(label = "Returned", value = if (hideBalances) "••••" else formatAmount(totals.returned), valueColor = PzColors.income)
    if (totals.adjustments != 0.0) {
        PzKeyValueRow(label = "Adjustments", value = if (hideBalances) "••••" else formatAmount(totals.adjustments))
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
private fun WeeklySpendingContent(trend: CategoryTrend?, hideBalances: Boolean = false) {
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        Text(
            text = "Last 4 weeks · ${if (hideBalances) "••••" else formatAmount(total)}",
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.muted,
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
                "Daily avg ${if (hideBalances) "••••" else formatAmount(trend?.dailyAverage ?: 0.0)}",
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

@Composable
private fun BudgetGoalCard(
    progress: BudgetProgress,
    nameFor: (String) -> String,
    hideBalances: Boolean = false,
    onNavigate: (String) -> Unit,
) {
    val tint = budgetHealthColor(progress.health)
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.lg.dp),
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
                    if (hideBalances) "•••• of ••••" else "${formatAmount(progress.spent)} of ${formatAmount(progress.limit)}",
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
private fun SpendingCard(spending: List<CategorySpending>, hideBalances: Boolean = false) {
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
                            text = if (hideBalances) "••••" else formatAmount(item.amount),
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
    hideBalances: Boolean = false,
    onNavigate: (String) -> Unit,
) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PzSectionTitle(
                title = pzString("dashboard.recentActivity"),
                eyebrow = pzString("nav.ledger"),
                subtitle = "Newest first",
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onNavigate("ledger") }) {
                Text(pzString("dashboard.viewAll"), color = PzColors.accent, style = MaterialTheme.typography.labelLarge)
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
                TransactionRow(tx, hideBalances = hideBalances)
                if (index != transactions.lastIndex) {
                    PzDivider()
                }
            }
        }
    }
}

@Composable
private fun TransactionRow(tx: Transaction, hideBalances: Boolean = false) {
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
                text = if (hideBalances) "••••" else signedValue(tx),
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
private fun AssetsCard(
    snapshot: DashboardSnapshot,
    nameFor: (String) -> String,
    hideBalances: Boolean = false,
) {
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
                AssetRow(assetId, position, nameFor, hideBalances = hideBalances)
            }
        }
    }
}

@Composable
private fun AssetRow(
    assetId: String,
    position: AssetPosition,
    nameFor: (String) -> String,
    hideBalances: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PzIconChip(icon = Icons.AutoMirrored.Filled.TrendingUp, tint = PzColors.zap, size = 34)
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
                text = if (hideBalances) "•••• units" else "${formatAmount(position.quantity)} units",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = PzColors.text,
            )
            Text(
                text = if (hideBalances) "Cost ••••" else "Cost ${formatAmount(position.costBasis)}",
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
