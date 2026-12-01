package space.bitos.pocketzap.feature.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.Budget
import space.bitos.pocketzap.core.rustbridge.BudgetPeriods
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.RecurringFrequencies
import space.bitos.pocketzap.core.rustbridge.RecurringRule
import space.bitos.pocketzap.core.rustbridge.TxTypes
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzDropdown
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.budgetHealthColor
import space.bitos.pocketzap.core.ui.budgetHealthLabel
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.txTypeLabel

@Composable
fun BudgetsScreen(viewModel: BudgetsViewModel = viewModel()) {
    val state = viewModel.state
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showBudgetEditor by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<Budget?>(null) }
    var showRecurringEditor by remember { mutableStateOf(false) }
    var editingRecurring by remember { mutableStateOf<RecurringRule?>(null) }
    var pendingBudgetDelete by remember { mutableStateOf<Budget?>(null) }
    var pendingRecurringDelete by remember { mutableStateOf<RecurringRule?>(null) }

    Scaffold(
        containerColor = PzColors.bg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (tab == 0) {
                        editingBudget = null
                        showBudgetEditor = true
                    } else {
                        editingRecurring = null
                        showRecurringEditor = true
                    }
                },
                containerColor = PzColors.accent,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add", tint = PzColors.text)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = PocketZapSpacing.base.dp,
                end = PocketZapSpacing.base.dp,
                top = PocketZapSpacing.lg.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            item {
                Column {
                    Text(
                        "Budgets",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Track spending limits and recurring rules.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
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
            state.message?.let { message ->
                item {
                    PzCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(message, style = MaterialTheme.typography.bodySmall, color = PzColors.income)
                            TextButton(onClick = viewModel::clearMessage) {
                                Text("Dismiss", color = PzColors.accent)
                            }
                        }
                    }
                }
            }

            item {
                TabRow(
                    selectedTabIndex = tab,
                    containerColor = PzColors.surface,
                    contentColor = PzColors.accent,
                ) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Budgets") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Recurring") })
                }
            }

            if (state.loading) {
                item { PzLoading() }
            } else if (tab == 0) {
                item { BudgetAlerts(state.alerts, viewModel::budgetName) }
                if (state.budgets.isEmpty()) {
                    item {
                        PzCard {
                            PzEmpty(
                                icon = Icons.Filled.Edit,
                                title = "No budgets",
                                subtitle = "Create a budget to unlock progress alerts.",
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

    if (showBudgetEditor) {
        BudgetEditorDialog(
            initial = editingBudget,
            categories = state.categories,
            onDismiss = {
                showBudgetEditor = false
                editingBudget = null
            },
            onSave = { budget ->
                viewModel.saveBudget(budget)
                showBudgetEditor = false
                editingBudget = null
            },
        )
    }

    if (showRecurringEditor) {
        RecurringEditorDialog(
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
        AlertDialog(
            onDismissRequest = { pendingBudgetDelete = null },
            title = { Text("Delete budget?") },
            text = { Text("Delete ${budget.name}?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteBudget(budget.id)
                    pendingBudgetDelete = null
                }) { Text("Delete", color = PzColors.expense) }
            },
            dismissButton = {
                TextButton(onClick = { pendingBudgetDelete = null }) { Text("Cancel") }
            },
        )
    }

    pendingRecurringDelete?.let { rule ->
        AlertDialog(
            onDismissRequest = { pendingRecurringDelete = null },
            title = { Text("Delete recurring rule?") },
            text = { Text("Delete ${rule.name}?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRecurring(rule.id)
                    pendingRecurringDelete = null
                }) { Text("Delete", color = PzColors.expense) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRecurringDelete = null }) { Text("Cancel") }
            },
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

@Composable
private fun BudgetEditorDialog(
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
    var period by remember(initial?.id) {
        mutableStateOf(initial?.period ?: BudgetPeriods.MONTHLY)
    }
    var threshold by remember(initial?.id) {
        mutableStateOf((initial?.alertThreshold ?: 0.7).toString())
    }
    var rollover by remember(initial?.id) { mutableStateOf(initial?.rollover ?: false) }
    var active by remember(initial?.id) { mutableStateOf(initial?.isActive ?: true) }

    val categoryOptions = categories.map { it.id to it.name }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New budget" else "Edit budget") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzField(name, { name = it }, "Budget name")
                PzDropdown(
                    label = "Category",
                    options = categoryOptions,
                    selectedId = categoryId,
                    onSelect = { categoryId = it },
                )
                PzField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = "Amount",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                ToggleRow("Rollover", rollover) { rollover = it }
                ToggleRow("Active", active) { active = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val now = System.currentTimeMillis()
                onSave(
                    Budget(
                        id = initial?.id ?: newRecordId("budget"),
                        owner = initial?.owner ?: "",
                        name = name.trim(),
                        categoryId = categoryId,
                        amount = amount.toDoubleOrNull() ?: 0.0,
                        period = period,
                        startDate = initial?.startDate?.takeIf { it > 0 } ?: now,
                        endDate = initial?.endDate,
                        alertThreshold = threshold.toDoubleOrNull() ?: 0.7,
                        rollover = rollover,
                        isActive = active,
                        createdAt = initial?.createdAt ?: now,
                        updatedAt = now,
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun RecurringEditorDialog(
    initial: RecurringRule?,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (RecurringRule) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var description by remember(initial?.id) { mutableStateOf(initial?.description ?: "") }
    var amount by remember(initial?.id) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var type by remember(initial?.id) { mutableStateOf(initial?.type ?: TxTypes.EXPENSE) }
    var categoryId by remember(initial?.id) { mutableStateOf(initial?.categoryId ?: "") }
    var frequency by remember(initial?.id) {
        mutableStateOf(initial?.frequency ?: RecurringFrequencies.MONTHLY)
    }
    var interval by remember(initial?.id) { mutableStateOf((initial?.interval ?: 1).toString()) }
    var count by remember(initial?.id) { mutableStateOf(initial?.count?.toString() ?: "") }
    var active by remember(initial?.id) { mutableStateOf(initial?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New recurring rule" else "Edit recurring rule") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzField(name, { name = it }, "Name")
                PzField(description, { description = it }, "Description")
                PzField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = "Amount",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                    onValueChange = { interval = it },
                    label = "Every N periods",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                PzField(
                    value = count,
                    onValueChange = { count = it },
                    label = "Occurrences (optional)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                ToggleRow("Active", active) { active = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val now = System.currentTimeMillis()
                onSave(
                    RecurringRule(
                        id = initial?.id ?: newRecordId("recurring"),
                        owner = initial?.owner ?: "",
                        name = name.trim(),
                        description = description.trim(),
                        amount = amount.toDoubleOrNull() ?: 0.0,
                        type = type,
                        categoryId = categoryId.ifBlank { null },
                        frequency = frequency,
                        interval = interval.toIntOrNull()?.coerceAtLeast(1) ?: 1,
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
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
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
