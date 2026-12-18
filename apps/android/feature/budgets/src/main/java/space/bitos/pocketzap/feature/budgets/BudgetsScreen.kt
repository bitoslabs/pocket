package space.bitos.pocketzap.feature.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.Budget
import space.bitos.pocketzap.core.rustbridge.BudgetPeriods
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.RecurringFrequencies
import space.bitos.pocketzap.core.rustbridge.RecurringRule
import space.bitos.pocketzap.core.rustbridge.SavingsGoal
import space.bitos.pocketzap.core.rustbridge.TxTypes
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.LocalPzBottomBarOverlay
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzHeaderIconButton
import space.bitos.pocketzap.core.ui.PzPageHeader
import space.bitos.pocketzap.core.ui.pzString
import space.bitos.pocketzap.core.ui.PzProfileHeaderButton
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzConfirmDialog
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzDropdown
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzShapes
import space.bitos.pocketzap.core.ui.budgetHealthColor
import space.bitos.pocketzap.core.ui.budgetHealthLabel
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.txTypeLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsScreen(
    openCreate: Boolean = false,
    onConsumed: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    viewModel: BudgetsViewModel = viewModel(),
) {
    val state = viewModel.state
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showBudgetEditor by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<Budget?>(null) }
    var showRecurringEditor by remember { mutableStateOf(false) }
    var editingRecurring by remember { mutableStateOf<RecurringRule?>(null) }
    var showGoalEditor by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var pendingBudgetDelete by remember { mutableStateOf<Budget?>(null) }
    var pendingRecurringDelete by remember { mutableStateOf<RecurringRule?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(openCreate) {
        if (openCreate) {
            if (tab == 0) {
                editingBudget = null
                showBudgetEditor = true
            } else {
                editingRecurring = null
                showRecurringEditor = true
            }
            onConsumed()
        }
    }

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    Scaffold(
        containerColor = PzColors.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && (state.budgets.isNotEmpty() || state.recurring.isNotEmpty()),
            onRefresh = viewModel::load,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = PocketZapSpacing.lg.dp,
                end = PocketZapSpacing.lg.dp,
                top = PocketZapSpacing.lg.dp,
                bottom = PocketZapSpacing.xxl.dp + LocalPzBottomBarOverlay.current,
            ),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            item {
                PzPageHeader(
                    icon = Icons.Filled.Savings,
                    title = pzString("nav.goals"),
                    subtitle = when (tab) {
                        0 -> "Category spending limits"
                        1 -> "Personal savings targets"
                        else -> "Scheduled recurring rules"
                    },
                    actions = {
                        PzHeaderIconButton(
                            icon = Icons.Filled.AutoAwesome,
                            contentDescription = "AI assistant",
                            accentStyle = true,
                            onClick = onOpenAssistant,
                        )
                        PzProfileHeaderButton(
                            onClick = onOpenProfile,
                            size = 36.dp,
                        )
                    },
                )
            }

            if (!state.coreAvailable) {
                item {
                    PzBanner(
                        message = "Rust core not bundled. Budget progress is unavailable until " +
                            "libpocketzap_ffi.so is packaged.",
                    )
                }
            }
            state.error?.let { message ->
                item { PzBanner(message = message, isError = true) }
            }
            item {
                BudgetTabSwitch(
                    selectedTab = tab,
                    onSelect = { tab = it },
                )
            }

            if (state.loading) {
                item { PzLoading() }
            } else if (tab == 0) {
                if (state.budgets.isNotEmpty()) {
                    item { BudgetOverview(state.progress) }
                }
                item { BudgetAlerts(state.alerts, viewModel::budgetName) }
                if (state.budgets.isEmpty()) {
                    item {
                        PzCard {
                            PzEmpty(
                                icon = Icons.Filled.Edit,
                                title = "No budgets yet",
                                subtitle = "Set a spending limit for a category and get an alert before you overspend.",
                                actionLabel = "Create budget",
                                onAction = {
                                    editingBudget = null
                                    showBudgetEditor = true
                                },
                            )
                        }
                    }
                } else {
                    items(state.budgets, key = { it.id }) { budget ->
                        BudgetCard(
                            budget = budget,
                            progress = viewModel.progressFor(budget.id),
                            categoryLabel = viewModel.categoryName(budget.categoryId),
                            onEdit = {
                                editingBudget = budget
                                showBudgetEditor = true
                            },
                            onDelete = { pendingBudgetDelete = budget },
                        )
                    }
                }
            } else if (tab == 1) {
                if (state.goals.isEmpty()) {
                    item {
                        PzCard {
                            PzEmpty(
                                icon = Icons.Filled.Savings,
                                title = "No savings goals yet",
                                subtitle = "Set a savings target like stacking 1,000,000 sats or an emergency fund.",
                                actionLabel = "Add goal",
                                onAction = {
                                    editingGoal = null
                                    showGoalEditor = true
                                },
                            )
                        }
                    }
                } else {
                    item {
                        PzSecondaryButton(
                            text = "Add goal",
                            onClick = {
                                editingGoal = null
                                showGoalEditor = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    items(state.goals, key = { it.id }) { goal ->
                        SavingsGoalCard(
                            goal = goal,
                            progress = viewModel.goalProgressFor(goal.id),
                            onEdit = {
                                editingGoal = goal
                                showGoalEditor = true
                            },
                            onDelete = { viewModel.deleteGoal(goal.id) },
                        )
                    }
                }
            } else {
                item {
                    PzCard {
                        PzSectionTitle("Recurring overview")
                        PzKeyValueRow("Total rules", state.recurringStats.total.toString())
                        PzKeyValueRow("Active", state.recurringStats.active.toString())
                        PzKeyValueRow("Upcoming in 30 days", state.recurringStats.upcoming30Days.toString())
                        PzKeyValueRow("Generated", state.recurringStats.totalGenerated.toString())
                        PzKeyValueRow("Monthly total", formatAmount(state.recurringStats.monthlyTotal))
                        PzKeyValueRow("Yearly total", formatAmount(state.recurringStats.yearlyTotal))
                        PzPrimaryButton(
                            text = "Generate due transactions",
                            onClick = viewModel::generateDue,
                        )
                    }
                }
                item {
                    PzCard {
                        PzSectionTitle("Upcoming")
                        if (state.upcoming.isEmpty()) {
                            Text(
                                "Nothing due in the next 30 days.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PzColors.muted,
                            )
                        } else {
                            state.upcoming.forEach { rule ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column {
                                        Text(rule.name, color = PzColors.text)
                                        Text(
                                            formatDate(rule.nextDue),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PzColors.muted,
                                        )
                                    }
                                    Text(
                                        "${formatAmount(rule.amount)} ${rule.type}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PzColors.text2,
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    PzCard {
                        PzSectionTitle("All recurring rules")
                        if (state.recurring.isEmpty()) {
                            PzEmpty(
                                icon = Icons.Filled.PlayArrow,
                                title = "No recurring rules",
                                subtitle = "Add rent, salary or other repeating entries.",
                                actionLabel = "Add rule",
                                onAction = {
                                    editingRecurring = null
                                    showRecurringEditor = true
                                },
                            )
                        } else {
                            state.recurring.forEach { rule ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rule.name, color = PzColors.text)
                                        Text(
                                            "${txTypeLabel(rule.type)} · ${rule.frequency} every " +
                                                "${rule.interval} · next ${formatDate(rule.nextDue)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PzColors.muted,
                                        )
                                    }
                                    Text(
                                        formatAmount(rule.amount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (rule.type == TxTypes.INCOME) PzColors.income else PzColors.expense,
                                    )
                                    IconButton(onClick = {
                                        editingRecurring = rule
                                        showRecurringEditor = true
                                    }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = PzColors.accent)
                                    }
                                    IconButton(onClick = { pendingRecurringDelete = rule }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = PzColors.expense)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showGoalEditor) {
        SavingsGoalEditorSheet(
            initial = editingGoal,
            onDismiss = {
                showGoalEditor = false
                editingGoal = null
            },
            onSave = { goal ->
                viewModel.saveGoal(goal)
                showGoalEditor = false
                editingGoal = null
            },
        )
    }

    if (showBudgetEditor) {
        BudgetEditorSheet(
            initial = editingBudget,
            categories = state.categories,
            onDismiss = {
                showBudgetEditor = false
                editingBudget = null
            },
            onSave = { budget ->
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                viewModel.saveBudget(budget)
                showBudgetEditor = false
                editingBudget = null
            },
        )
    }

    if (showRecurringEditor) {
        RecurringEditorSheet(
            initial = editingRecurring,
            categories = state.categories,
            onDismiss = {
                showRecurringEditor = false
                editingRecurring = null
            },
            onSave = { rule ->
                viewModel.saveRecurring(rule)
                showRecurringEditor = false
                editingRecurring = null
            },
        )
    }

    pendingBudgetDelete?.let { budget ->
        PzConfirmDialog(
            title = "Delete budget?",
            message = "Delete ${budget.name}?",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                viewModel.deleteBudget(budget.id)
                pendingBudgetDelete = null
            },
            onDismiss = { pendingBudgetDelete = null },
        )
    }

    pendingRecurringDelete?.let { rule ->
        PzConfirmDialog(
            title = "Delete recurring rule?",
            message = "Delete ${rule.name}?",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                viewModel.deleteRecurring(rule.id)
                pendingRecurringDelete = null
            },
            onDismiss = { pendingRecurringDelete = null },
        )
    }
}

@Composable
private fun BudgetTabSwitch(selectedTab: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        BudgetTab(
            label = "Budgets",
            selected = selectedTab == 0,
            modifier = Modifier.weight(1f),
        ) { onSelect(0) }
        BudgetTab(
            label = "Savings",
            selected = selectedTab == 1,
            modifier = Modifier.weight(1f),
        ) { onSelect(1) }
        BudgetTab(
            label = "Recurring",
            selected = selectedTab == 2,
            modifier = Modifier.weight(1f),
        ) { onSelect(2) }
    }
}

@Composable
private fun BudgetTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = PzShapes.control
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) PzColors.accent.copy(alpha = 0.16f) else PzColors.surface)
            .border(
                width = 1.dp,
                color = if (selected) PzColors.accent.copy(alpha = 0.55f) else PzColors.borderSoft,
                shape = shape,
            )
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) PzColors.accent else PzColors.text2,
        )
    }
}

@Composable
private fun BudgetOverview(progress: List<BudgetProgress>) {
    if (progress.isEmpty()) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiPrefs = remember(context) {
        context.getSharedPreferences("pocketzap.ui", android.content.Context.MODE_PRIVATE)
    }
    var hideBalances by remember { mutableStateOf(uiPrefs.getBoolean("hide_balances", false)) }
    androidx.compose.runtime.DisposableEffect(uiPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "hide_balances") hideBalances = prefs.getBoolean("hide_balances", false)
        }
        uiPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { uiPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val budgeted = progress.sumOf { it.limit }
    val spent = progress.sumOf { it.spent }
    val remaining = (budgeted - spent).coerceAtLeast(0.0)
    val used = if (budgeted > 0.0) (spent / budgeted).coerceIn(0.0, 1.0) else 0.0
    val tint = when {
        used >= 1.0 -> PzColors.expense
        used >= 0.8 -> PzColors.zap
        else -> PzColors.income
    }
    PzCard {
        PzSectionTitle(
            title = "Overview",
            subtitle = "Across ${progress.size} budget${if (progress.size == 1) "" else "s"}",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            OverviewMetric("Budgeted", if (hideBalances) "••••" else formatAmount(budgeted), PzColors.accent, Modifier.weight(1f))
            OverviewMetric("Spent", if (hideBalances) "••••" else formatAmount(spent), PzColors.expense, Modifier.weight(1f))
            OverviewMetric("Remaining", if (hideBalances) "••••" else formatAmount(remaining), tint, Modifier.weight(1f))
        }
        PzProgressBar(progress = used.toFloat(), color = tint)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${(used * 100).toInt()}% used",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
            Text(
                if (hideBalances) "of ••••" else "of ${formatAmount(budgeted)}",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.text2,
            )
        }
        val cal = remember { java.util.Calendar.getInstance() }
        val daysLeft = remember {
            val today = cal.get(java.util.Calendar.DAY_OF_MONTH)
            val total = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
            (total - today + 1).coerceAtLeast(1)
        }
        val dailySafe = remaining / daysLeft.toDouble()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(PzColors.surface2)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = pzString("privacy.safeToSpend", "amount" to if (hideBalances) "••••" else formatAmount(dailySafe)),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                text = pzString("privacy.daysLeft", "n" to daysLeft),
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
    }
}

@Composable
private fun OverviewMetric(label: String, value: String, tint: Color, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 0.7.sp,
            color = PzColors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BudgetAlerts(alerts: List<BudgetProgress>, categoryName: (String) -> String) {
    if (alerts.isEmpty()) return
    PzCard {
        PzSectionTitle("Alerts")
        alerts.forEach { progress ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        categoryName(progress.budgetId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PzColors.text,
                    )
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
            }
        }
    }
}

@Composable
private fun BudgetCard(
    budget: Budget,
    progress: BudgetProgress?,
    categoryLabel: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    budget.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text,
                )
                Text(
                    "$categoryLabel · ${budget.period} · threshold ${(budget.alertThreshold * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = PzColors.accent)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = PzColors.expense)
            }
        }
        if (progress == null) {
            Text(
                if (budget.isActive) "No progress reported yet." else "Inactive budget.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${formatAmount(progress.spent)} of ${formatAmount(progress.limit)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.text2,
                )
                Text(
                    budgetHealthLabel(progress.health),
                    style = MaterialTheme.typography.bodySmall,
                    color = budgetHealthColor(progress.health),
                )
            }
            PzProgressBar(
                progress = (progress.percentage / 100.0).toFloat(),
                color = budgetHealthColor(progress.health),
            )
            Text(
                "Remaining ${formatAmount(progress.remaining)}",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetEditorSheet(
    initial: Budget?,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (Budget) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var categoryId by remember(initial?.id) {
        mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id ?: "")
    }
    var amount by remember(initial?.id) {
        mutableStateOf(initial?.amount?.toString() ?: "")
    }
    var currency by remember(initial?.id) {
        mutableStateOf(initial?.currency ?: "")
    }
    var period by remember(initial?.id) {
        mutableStateOf(initial?.period ?: BudgetPeriods.MONTHLY)
    }
    var threshold by remember(initial?.id) {
        mutableStateOf((initial?.alertThreshold ?: 0.7).toString())
    }
    var rollover by remember(initial?.id) { mutableStateOf(initial?.rollover ?: false) }
    var active by remember(initial?.id) { mutableStateOf(initial?.isActive ?: true) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val categoryOptions = categories.map { it.id to it.name }
    val parsedAmount = amount.toDoubleOrNull() ?: 0.0
    val canSave = name.isNotBlank() && parsedAmount > 0 && categoryId.isNotBlank()

    fun save() {
        val now = System.currentTimeMillis()
        onSave(
            Budget(
                id = initial?.id ?: newRecordId("budget"),
                owner = initial?.owner ?: "",
                name = name.trim(),
                categoryId = categoryId,
                amount = parsedAmount,
                currency = currency.ifBlank { null },
                period = period,
                startDate = initial?.startDate?.takeIf { it > 0 } ?: now,
                endDate = initial?.endDate,
                alertThreshold = (threshold.toDoubleOrNull() ?: 0.7).coerceIn(0.0, 1.0),
                rollover = rollover,
                isActive = active,
                createdAt = initial?.createdAt ?: now,
                updatedAt = now,
            ),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PzColors.surface,
        contentColor = PzColors.text,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = PzColors.border) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (initial == null) "New budget" else "Edit budget",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Set a monthly limit and an alert threshold.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            PzField(name, { name = it }, "Budget name")
            PzDropdown(
                label = "Category",
                options = categoryOptions,
                selectedId = categoryId,
                onSelect = { categoryId = it },
            )
            if (categories.isEmpty()) {
                Text(
                    "Create a category in Settings → Categories before adding a budget.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.zap,
                )
            }
            PzField(
                value = amount,
                onValueChange = { amount = it },
                label = "Amount",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            PzDropdown(
                label = "Currency",
                options = listOf("" to "Any currency") +
                    listOf("SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY").map { it to it },
                selectedId = currency,
                onSelect = { currency = it },
            )
            PzDropdown(
                label = "Period",
                options = BudgetPeriods.all.map {
                    it to it.replaceFirstChar { c -> c.uppercase() }
                },
                selectedId = period,
                onSelect = { period = it },
            )
            PzField(
                value = threshold,
                onValueChange = { threshold = it },
                label = "Alert threshold (0.0 - 1.0)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            ToggleRow("Rollover unused budget", rollover) { rollover = it }
            ToggleRow("Active", active) { active = it }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PzSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PzPrimaryButton(
                    text = "Save",
                    onClick = { save() },
                    modifier = Modifier.weight(1f),
                    enabled = canSave,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringEditorSheet(
    initial: RecurringRule?,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (RecurringRule) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var description by remember(initial?.id) { mutableStateOf(initial?.description ?: "") }
    var amount by remember(initial?.id) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var unit by remember(initial?.id) { mutableStateOf(initial?.unit ?: "SATS") }
    var type by remember(initial?.id) { mutableStateOf(initial?.type ?: TxTypes.EXPENSE) }
    var categoryId by remember(initial?.id) { mutableStateOf(initial?.categoryId ?: "") }
    var frequency by remember(initial?.id) {
        mutableStateOf(initial?.frequency ?: RecurringFrequencies.MONTHLY)
    }
    var interval by remember(initial?.id) { mutableStateOf((initial?.interval ?: 1).toString()) }
    var count by remember(initial?.id) { mutableStateOf(initial?.count?.toString() ?: "") }
    var active by remember(initial?.id) { mutableStateOf(initial?.isActive ?: true) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val parsedAmount = amount.toDoubleOrNull() ?: 0.0
    val intervalValue = interval.toIntOrNull() ?: 0
    val canSave = name.isNotBlank() && parsedAmount > 0 && intervalValue >= 1

    fun save() {
        val now = System.currentTimeMillis()
        onSave(
            RecurringRule(
                id = initial?.id ?: newRecordId("recurring"),
                owner = initial?.owner ?: "",
                name = name.trim(),
                description = description.trim(),
                amount = parsedAmount,
                unit = unit,
                type = type,
                categoryId = categoryId.ifBlank { null },
                frequency = frequency,
                interval = intervalValue.coerceAtLeast(1),
                startDate = initial?.startDate?.takeIf { it > 0 } ?: now,
                endDate = initial?.endDate,
                count = count.toIntOrNull(),
                isActive = active,
                lastGenerated = initial?.lastGenerated,
                nextDue = initial?.nextDue ?: 0L,
                generatedCount = initial?.generatedCount ?: 0,
                createdAt = initial?.createdAt ?: now,
                updatedAt = now,
            ),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PzColors.surface,
        contentColor = PzColors.text,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = PzColors.border) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (initial == null) "New recurring rule" else "Edit recurring rule",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Schedule rent, salary or other repeating entries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            PzField(name, { name = it }, "Name")
            PzField(description, { description = it }, "Description (optional)")
            PzField(
                value = amount,
                onValueChange = { amount = it },
                label = "Amount",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            PzDropdown(
                label = "Currency",
                options = listOf("SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY").map { it to it },
                selectedId = unit,
                onSelect = { unit = it },
            )
            PzDropdown(
                label = "Type",
                options = listOf(TxTypes.EXPENSE to "Expense", TxTypes.INCOME to "Income"),
                selectedId = type,
                onSelect = { type = it },
            )
            PzDropdown(
                label = "Category",
                options = listOf("" to "None") + categories.map { it.id to it.name },
                selectedId = categoryId,
                onSelect = { categoryId = it },
            )
            PzDropdown(
                label = "Frequency",
                options = RecurringFrequencies.all.map {
                    it to it.replaceFirstChar { c -> c.uppercase() }
                },
                selectedId = frequency,
                onSelect = { frequency = it },
            )
            PzField(
                value = interval,
                onValueChange = { interval = it.filter { c -> c.isDigit() } },
                label = "Every N periods",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            PzField(
                value = count,
                onValueChange = { count = it.filter { c -> c.isDigit() } },
                label = "Occurrences (optional)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            ToggleRow("Active", active) { active = it }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PzSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PzPrimaryButton(
                    text = "Save",
                    onClick = { save() },
                    modifier = Modifier.weight(1f),
                    enabled = canSave,
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = PzColors.text)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
