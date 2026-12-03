package space.bitos.pocketzap.feature.transactions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.AdjustmentDirections
import space.bitos.pocketzap.core.rustbridge.Budget
import space.bitos.pocketzap.core.rustbridge.BudgetProgress
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.PriceQuote
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.rustbridge.TxTypes
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzHeaderIconButton
import space.bitos.pocketzap.core.ui.PzPageHeader
import space.bitos.pocketzap.core.ui.PzProfileHeaderButton
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzConfirmDialog
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzDropdown
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzIconChip
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.txTypeColor
import space.bitos.pocketzap.core.ui.txTypeLabel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(
    openCreate: Boolean = false,
    initialCreateType: String? = null,
    openQuickAdd: Boolean = false,
    onConsumed: () -> Unit = {},
    onQuickAddConsumed: () -> Unit = {},
    onManageAccounts: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    viewModel: TransactionsViewModel = viewModel(),
) {
    val state = viewModel.state
    var showEditor by remember { mutableStateOf(false) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Transaction?>(null) }
    var createType by remember { mutableStateOf(initialCreateType) }
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    val visible = viewModel.visibleTransactions()
    val snackbarHostState = remember { SnackbarHostState() }
    val filtersActive = state.filterType != null ||
        state.filterCategory != null ||
        state.query.isNotBlank()
    val groups = remember(visible) {
        visible
            .groupBy { dayKey(it.createdAt) }
            .entries
            .sortedByDescending { entry -> entry.value.first().createdAt }
    }
    val monthTransactions = remember(state.transactions, state.monthAnchor) {
        viewModel.monthTransactions()
    }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(openCreate) {
        if (openCreate) {
            editing = null
            createType = initialCreateType
            showEditor = true
            onConsumed()
        }
    }

    LaunchedEffect(openQuickAdd) {
        if (openQuickAdd) {
            showQuickAdd = true
            onQuickAddConsumed()
        }
    }

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiPrefs = remember(context) {
        context.getSharedPreferences("pocketzap.ui", android.content.Context.MODE_PRIVATE)
    }
    var hideBalances by remember { mutableStateOf(uiPrefs.getBoolean("hide_balances", false)) }
    DisposableEffect(uiPrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "hide_balances") hideBalances = prefs.getBoolean("hide_balances", false)
        }
        uiPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { uiPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    Scaffold(
        containerColor = PzColors.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && state.transactions.isNotEmpty(),
            onRefresh = viewModel::load,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = PocketZapSpacing.lg.dp,
                end = PocketZapSpacing.lg.dp,
                top = PocketZapSpacing.lg.dp,
                bottom = PocketZapSpacing.xxl.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            item {
                PzPageHeader(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "Ledger",
                    subtitle = "${visible.size} transaction${if (visible.size == 1) "" else "s"}",
                    actions = {
                        PzHeaderIconButton(
                            icon = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search ledger",
                            active = showSearch || state.query.isNotBlank(),
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) viewModel.setQuery("")
                            },
                        )
                        PzHeaderIconButton(
                            icon = Icons.Filled.Tune,
                            contentDescription = "Filter transactions",
                            active = showFilters || state.filterType != null || state.filterCategory != null,
                            onClick = { showFilters = !showFilters },
                        )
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

            item {
                MonthNavCard(
                    monthAnchor = state.monthAnchor,
                    onPrevious = { viewModel.shiftMonth(-1) },
                    onNext = { viewModel.shiftMonth(1) },
                )
            }

            if (monthTransactions.isNotEmpty()) {
                val fiatRate = viewModel.fiatRate()
                item {
                    MonthOverview(
                        transactions = monthTransactions,
                        accounts = state.accounts,
                        fiatRate = fiatRate,
                        priceCurrency = state.priceCurrency,
                        hideBalances = hideBalances,
                    )
                }
                item {
                    IncomeSpendingCard(
                        transactions = monthTransactions,
                        accounts = state.accounts,
                    )
                }
                item {
                    SpendingDonutCard(
                        transactions = monthTransactions,
                        categories = state.categories,
                        primary = primaryCurrency(state.accounts),
                    )
                }
                item {
                    BudgetsCard(
                        budgets = state.budgets,
                        progress = state.budgetProgress,
                        categories = state.categories,
                        primary = primaryCurrency(state.accounts),
                    )
                }
            }

            if (!state.coreAvailable) {
                item {
                    PzBanner(
                        message = "Rust core not bundled. Ledger actions are disabled until " +
                            "libpocketzap_ffi.so is packaged.",
                    )
                }
            }
            state.error?.let { message ->
                item {
                    PzBanner(message = message, isError = true)
                }
            }
            if (showSearch || state.query.isNotBlank()) {
                item {
                    PzField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        label = "Search description, category or type",
                        trailingIcon = if (state.query.isBlank()) {
                            null
                        } else {
                            {
                                IconButton(onClick = { viewModel.setQuery("") }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Clear search",
                                        tint = PzColors.muted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            }

            if (showFilters || state.filterType != null || state.filterCategory != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PzFilterChip(
                                selected = state.filterType == null,
                                label = "All",
                                onClick = { viewModel.setFilterType(null) },
                            )
                            TxTypes.all.forEach { type ->
                                PzFilterChip(
                                    selected = state.filterType == type,
                                    label = txTypeLabel(type),
                                    onClick = { viewModel.setFilterType(type) },
                                )
                            }
                            if (filtersActive) {
                                PzFilterChip(
                                    selected = false,
                                    label = "Clear",
                                    onClick = {
                                        viewModel.setQuery("")
                                        viewModel.setFilterType(null)
                                        viewModel.setFilterCategory(null)
                                    },
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        if (state.categories.isNotEmpty()) {
                            val categoryOptions = listOf("" to "All categories") +
                                state.categories.map { it.id to it.name }
                            PzDropdown(
                                label = "Category filter",
                                options = categoryOptions,
                                selectedId = state.filterCategory ?: "",
                                onSelect = { viewModel.setFilterCategory(it.ifBlank { null }) },
                            )
                        }
                    }
                }
            }

            if (state.loading) {
                item { PzLoading() }
            } else if (visible.isEmpty()) {
                val hasAnyData = state.transactions.isNotEmpty()
                val monthIsEmpty = monthTransactions.isEmpty()
                item {
                    PzCard {
                        PzEmpty(
                            icon = Icons.Filled.Edit,
                            title = when {
                                !hasAnyData -> "No transactions yet"
                                monthIsEmpty -> "No transactions in this month"
                                else -> "No matching transactions"
                            },
                            subtitle = when {
                                !hasAnyData ->
                                    "Record income, spending, transfers or investments to start your ledger."
                                monthIsEmpty ->
                                    "Move to another month or add a new entry."
                                else ->
                                    "Try a different search or filter, or add a new entry."
                            },
                            actionLabel = if (!hasAnyData || monthIsEmpty) {
                                "Add transaction"
                            } else {
                                "Clear filters"
                            },
                            onAction = {
                                if (!hasAnyData || monthIsEmpty) {
                                    editing = null
                                    showEditor = true
                                } else {
                                    viewModel.setQuery("")
                                    viewModel.setFilterType(null)
                                    viewModel.setFilterCategory(null)
                                }
                            },
                        )
                    }
                }
            } else {
                val fiatRate = viewModel.fiatRate()
                val displayUnit = if (state.displayUnit == "fiat" && fiatRate > 0) {
                    "fiat"
                } else {
                    "sats"
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (filtersActive) "Filtered transactions" else "All transactions",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        if (fiatRate > 0) {
                            UnitToggle(
                                unit = displayUnit,
                                priceCurrency = state.priceCurrency,
                                onChange = viewModel::setDisplayUnit,
                            )
                        }
                    }
                }
                groups.forEach { (day, dayTransactions) ->
                    stickyHeader(key = "day-$day") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PzColors.bg)
                                .padding(vertical = 4.dp),
                        ) {
                            DayHeader(
                                label = dayLabel(dayTransactions.first().createdAt),
                                count = dayTransactions.size,
                            )
                        }
                    }
                    items(dayTransactions, key = { it.id }) { tx ->
                        val amounts = amountDisplay(
                            tx = tx,
                            displayUnit = displayUnit,
                            fiatRate = fiatRate,
                            priceCurrency = state.priceCurrency,
                            prices = state.prices,
                        )
                        TransactionListItem(
                            tx = tx,
                            accountLabel = viewModel.accountName(tx.accountId),
                            categoryLabel = viewModel.categoryName(tx.category),
                            primaryAmount = if (hideBalances) "••••" else amounts.first,
                            secondaryAmount = if (hideBalances && amounts.second != null) "•••" else amounts.second,
                            onEdit = {
                                editing = tx
                                showEditor = true
                            },
                            onDuplicate = {
                                val now = System.currentTimeMillis()
                                editing = tx.copy(
                                    id = newRecordId("tx"),
                                    createdAt = now,
                                    updatedAt = now,
                                )
                                showEditor = true
                            },
                            onDelete = { pendingDelete = tx },
                        )
                    }
                }
            }
        }
        }
    }

    if (showEditor) {
        TransactionEditorSheet(
            initial = editing,
            initialType = if (editing == null) createType else null,
            accounts = state.accounts,
            assets = state.assets,
            categories = state.categories,
            fiatRate = viewModel.fiatRate(),
            priceCurrency = state.priceCurrency,
            prices = state.prices,
            onEnsureRate = viewModel::ensurePriceCached,
            onDismiss = {
                showEditor = false
                editing = null
                createType = null
            },
            onSave = { tx ->
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                viewModel.saveTransaction(tx)
                showEditor = false
                editing = null
                createType = null
            },
        )
    }

    if (showQuickAdd) {
        QuickAddSheet(
            onDismiss = { showQuickAdd = false },
            onSelect = { type ->
                showQuickAdd = false
                editing = null
                createType = type
                showEditor = true
            },
            onManageAccounts = {
                showQuickAdd = false
                onManageAccounts()
            },
        )
    }

    pendingDelete?.let { tx ->
        PzConfirmDialog(
            title = "Delete transaction?",
            message = "This removes the record from the local ledger and sync outbox.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                viewModel.deleteTransaction(tx.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun MonthNavCard(
    monthAnchor: Long,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month", tint = PzColors.text2)
            }
            Text(
                SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(monthAnchor)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.ChevronRight, contentDescription = "Next month", tint = PzColors.text2)
            }
        }
    }
}

@Composable
private fun MonthOverview(
    transactions: List<Transaction>,
    accounts: List<LedgerAccount>,
    fiatRate: Double,
    priceCurrency: String,
    hideBalances: Boolean = false,
) {
    val primary = primaryCurrency(accounts)
    val isSatsLedger = primary.equals("SATS", ignoreCase = true)
    val scoped = transactions.filter { it.unit.equals(primary, ignoreCase = true) }
    val income = scoped.filter { it.type == TxTypes.INCOME }.sumOf { it.amount }
    val spending = scoped.filter { it.type == TxTypes.EXPENSE }.sumOf { it.amount }
    val invested = scoped.filter { it.type == TxTypes.INVESTMENT }.sumOf { it.amount }
    val net = income - spending

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MonthStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.ArrowDownward,
                label = "in · this month",
                value = if (hideBalances) "••••" else formatAmount(income, primary),
                secondary = if (hideBalances) null else if (isSatsLedger) fiatText(income, fiatRate, priceCurrency) else null,
                tint = PzColors.income,
            )
            MonthStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.ArrowUpward,
                label = "out · this month",
                value = if (hideBalances) "••••" else formatAmount(spending, primary),
                secondary = if (hideBalances) null else if (isSatsLedger) fiatText(spending, fiatRate, priceCurrency) else null,
                tint = PzColors.expense,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MonthStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                label = "invested · this month",
                value = if (hideBalances) "••••" else formatAmount(invested, primary),
                secondary = null,
                tint = PzColors.income,
            )
            MonthStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.SwapHoriz,
                label = "net cash flow",
                value = if (hideBalances) "••••" else "${if (net >= 0) "+" else "-"}${formatAmount(kotlin.math.abs(net), primary)}",
                secondary = null,
                tint = if (net >= 0) PzColors.income else PzColors.expense,
            )
        }
        PzCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${transactions.size}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "transactions",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
            }
        }
    }
}

@Composable
private fun MonthStatCard(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    secondary: String?,
    tint: Color,
) {
    PzCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 1,
            )
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = PzColors.muted)
        if (secondary != null) {
            Text(
                secondary,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IncomeSpendingCard(
    transactions: List<Transaction>,
    accounts: List<LedgerAccount>,
) {
    val primary = primaryCurrency(accounts)
    val scoped = transactions.filter { it.unit.equals(primary, ignoreCase = true) }
    val income = scoped.filter { it.type == TxTypes.INCOME }.sumOf { it.amount }
    val spending = scoped.filter { it.type == TxTypes.EXPENSE }.sumOf { it.amount }
    val total = income + spending
    val fraction = if (total > 0) (income / total).toFloat() else 0.5f
    val incomeWeight = fraction.coerceIn(0.001f, 0.999f)

    PzCard {
        Text(
            "Income vs spending",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = PzColors.text,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(PzColors.surface3),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .weight(incomeWeight)
                        .background(PzColors.income),
                )
                Box(
                    Modifier
                        .fillMaxHeight()
                        .weight(1f - incomeWeight)
                        .background(PzColors.expense),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("in", style = MaterialTheme.typography.bodySmall, color = PzColors.muted)
                Text(
                    "+${formatAmount(income, primary)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.income,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("out", style = MaterialTheme.typography.bodySmall, color = PzColors.muted)
                Text(
                    "-${formatAmount(spending, primary)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.expense,
                )
            }
        }
    }
}

private data class DonutSlice(
    val id: String,
    val name: String,
    val color: Color,
    val amount: Double,
)

@Composable
private fun SpendingDonutCard(
    transactions: List<Transaction>,
    categories: List<Category>,
    primary: String,
) {
    val accent = PzColors.accent
    val buckets = transactions
        .filter { it.type == TxTypes.EXPENSE && it.unit.equals(primary, ignoreCase = true) }
        .groupBy { it.category?.takeIf { id -> id.isNotBlank() } ?: "uncategorized" }
        .mapValues { (_, entries) -> entries.sumOf { it.amount } }
    val all = buckets.map { (id, amount) ->
        val category = categories.firstOrNull { it.id == id }
        DonutSlice(
            id = id,
            name = category?.name ?: if (id == "uncategorized") "Uncategorized" else id,
            color = categoryColor(category?.color, accent),
            amount = amount,
        )
    }.sortedByDescending { it.amount }
    val rest = all.drop(5).sumOf { it.amount }
    val slices = if (rest > 0) {
        all.take(5) + DonutSlice("__other", "Other", PzColors.text2, rest)
    } else {
        all.take(5)
    }
    val total = slices.sumOf { it.amount }

    PzCard {
        Text(
            "Where the sats went",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = PzColors.text,
        )
        if (total <= 0) {
            Text(
                "No spending this month yet.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(modifier = Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 16.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        var startAngle = -90f
                        slices.forEach { slice ->
                            val sweep = (slice.amount / total * 360.0).toFloat()
                            drawArc(
                                color = slice.color,
                                startAngle = startAngle,
                                sweepAngle = (sweep - 2f).coerceAtLeast(0.5f),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke),
                            )
                            startAngle += sweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            formatAmount(total, primary),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.text,
                        )
                        Text(
                            "SPENT",
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    slices.forEach { slice ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(slice.color),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                slice.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = PzColors.text2,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                formatAmount(slice.amount, primary),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.text,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${(slice.amount / total * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = PzColors.muted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetsCard(
    budgets: List<Budget>,
    progress: List<BudgetProgress>,
    categories: List<Category>,
    primary: String,
) {
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Budgets",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                "${budgets.size}",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        if (budgets.isEmpty()) {
            Text(
                "No budgets yet. Set monthly limits in Budgets.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            budgets.take(4).forEach { budget ->
                val item = progress.firstOrNull { it.budgetId == budget.id }
                val name = categories.firstOrNull { it.id == budget.categoryId }?.name
                    ?: budget.name
                val limit = item?.limit?.takeIf { it > 0 } ?: budget.amount
                val tint = when (item?.health) {
                    "danger", "over_budget" -> PzColors.expense
                    "warning" -> PzColors.zap
                    else -> PzColors.accent
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            name,
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.text2,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${formatAmount(item?.spent ?: 0.0, primary)} / ${formatAmount(limit, primary)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tint,
                        )
                    }
                    PzProgressBar(
                        progress = ((item?.percentage ?: 0.0) / 100.0).toFloat(),
                        color = tint,
                    )
                }
            }
        }
    }
}

private fun primaryCurrency(accounts: List<LedgerAccount>): String =
    accounts.firstOrNull { it.isDefault }?.currency
        ?: accounts.firstOrNull()?.currency
        ?: "SATS"

private fun categoryColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

@Composable
private fun UnitToggle(
    unit: String,
    priceCurrency: String,
    onChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(PzColors.surface2)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        UnitToggleButton(
            label = "Sats",
            active = unit == "sats",
            onClick = { onChange("sats") },
        )
        UnitToggleButton(
            label = priceCurrency.uppercase(),
            active = unit == "fiat",
            onClick = { onChange("fiat") },
        )
    }
}

@Composable
private fun UnitToggleButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Text(
        label,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) PzColors.accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (active) Color.White else PzColors.muted,
        maxLines = 1,
    )
}

@Composable
private fun DayHeader(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 0.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = PzColors.text2,
        )
        Text(
            "$count ${if (count == 1) "entry" else "entries"}",
            style = MaterialTheme.typography.labelSmall,
            color = PzColors.muted,
        )
    }
}

@Composable
private fun TransactionListItem(
    tx: Transaction,
    accountLabel: String,
    categoryLabel: String,
    primaryAmount: String,
    secondaryAmount: String?,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val tint = txTypeColor(tx.type)
    val title = tx.description?.takeIf { it.isNotBlank() } ?: txTypeLabel(tx.type)
    val subtitleParts = buildList {
        val typeLabel = txTypeLabel(tx.type)
        if (!typeLabel.equals(title, ignoreCase = true)) add(typeLabel)
        if (categoryLabel.isNotBlank() &&
            categoryLabel != "Uncategorized" &&
            !categoryLabel.equals(title, ignoreCase = true)
        ) {
            add(categoryLabel)
        }
        if (accountLabel.isNotBlank() &&
            accountLabel != "No account" &&
            !accountLabel.equals(title, ignoreCase = true)
        ) {
            add(accountLabel)
        }
    }
    val subtitle = (subtitleParts + DateFormat.format("h:mm a", tx.createdAt).toString())
        .joinToString(" · ")

    PzCard(modifier = Modifier.clickable(onClick = onEdit)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PzIconChip(
                icon = txTypeIcon(tx.type),
                tint = tint,
                size = 38,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = PzColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    primaryAmount,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                )
                if (secondaryAmount != null) {
                    val isSatsSecondary = secondaryAmount.contains("sats", ignoreCase = true)
                    Text(
                        secondaryAmount,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSatsSecondary) FontWeight.Medium else FontWeight.Normal,
                        color = if (isSatsSecondary) PzColors.zap else PzColors.muted,
                        maxLines = 1,
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "Transaction actions",
                            tint = PzColors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = {
                                Icon(Icons.Filled.Edit, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = PzColors.expense) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = PzColors.expense,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun txTypeIcon(type: String): ImageVector = when (type) {
    TxTypes.INCOME -> Icons.Filled.ArrowDownward
    TxTypes.EXPENSE -> Icons.Filled.ArrowUpward
    TxTypes.TRANSFER -> Icons.Filled.SwapHoriz
    TxTypes.INVESTMENT -> Icons.Filled.TrendingUp
    TxTypes.INVESTMENT_RETURN -> Icons.Filled.TrendingDown
    else -> Icons.Filled.Edit
}

private fun dayKey(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

private fun dayLabel(ms: Long): String {
    val today = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = ms }
    val sameYear = today.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val sameDay = sameYear &&
        today.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return "Today"
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Yesterday"
    }
    return SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date(ms))
}

private fun signFor(tx: Transaction): String = when (tx.type) {
    TxTypes.INCOME, TxTypes.INVESTMENT_RETURN -> "+"
    TxTypes.EXPENSE, TxTypes.INVESTMENT -> "-"
    TxTypes.ADJUSTMENT -> if (tx.direction == AdjustmentDirections.OUT) "-" else "+"
    else -> ""
}

private fun fiatText(sats: Double, rate: Double, currency: String): String? {
    if (rate <= 0 || !sats.isFinite() || sats <= 0) return null
    val value = (sats / 100_000_000.0) * rate
    if (!value.isFinite() || value <= 0) return null
    return "${formatAmount(value, currency)} ${currency.uppercase()}"
}

private fun rateForCurrency(
    currency: String,
    prices: List<PriceQuote>,
    fallbackCurrency: String,
    fallbackRate: Double,
): Double {
    val direct = prices.firstOrNull {
        it.currency.equals(currency, ignoreCase = true) && it.btcRate > 0
    }?.btcRate
    if (direct != null && direct > 0) return direct
    return if (currency.equals(fallbackCurrency, ignoreCase = true)) fallbackRate else 0.0
}

private fun amountDisplay(
    tx: Transaction,
    displayUnit: String,
    fiatRate: Double,
    priceCurrency: String,
    prices: List<PriceQuote> = emptyList(),
): Pair<String, String?> {
    val sign = signFor(tx)
    val unit = tx.unit.uppercase()
    val amount = kotlin.math.abs(tx.amount)
    val isSatsUnit = unit.isBlank() || unit == "SATS"
    val satsSnapshot = tx.satsAmount
    val unitRate = rateForCurrency(unit, prices, priceCurrency, fiatRate)
    val sats = when {
        isSatsUnit -> amount
        satsSnapshot != null && satsSnapshot > 0 -> satsSnapshot.toDouble()
        unit == "BTC" -> amount * 100_000_000.0
        unitRate > 0 -> fiatToSats(amount, unitRate)
        else -> null
    }
    val satsText = sats?.let { "⚡ ${formatAmount(it, "SATS")} sats" }
    val primarySatsText = sats?.let { "${formatAmount(it, "SATS")} sats" }
    val ownText = if (isSatsUnit) primarySatsText else "${formatAmount(amount, unit)} $unit"
    val fiat = sats?.let { fiatText(it, fiatRate, priceCurrency) }

    if (displayUnit == "fiat") {
        return when {
            isSatsUnit && fiat != null -> "${sign}$fiat" to satsText
            !isSatsUnit && ownText != null -> "${sign}$ownText" to satsText
            fiat != null -> "${sign}$fiat" to satsText
            else -> "${sign}${ownText ?: ""}" to null
        }
    }

    return if (primarySatsText != null) {
        "${sign}$primarySatsText" to if (isSatsUnit) fiat?.let { "≈ $it" } else ownText
    } else {
        "${sign}${ownText ?: ""}" to null
    }
}

private fun fiatToSats(value: Double, rate: Double): Double? {
    if (rate <= 0 || !value.isFinite() || value <= 0) return null
    return (value / rate) * 100_000_000.0
}

private fun formatEditorInput(value: Double, code: String): String {
    val decimals = if (
        code.equals("SATS", ignoreCase = true) ||
        code.equals("LAK", ignoreCase = true) ||
        code.equals("JPY", ignoreCase = true) ||
        code.equals("VND", ignoreCase = true) ||
        code.equals("KHR", ignoreCase = true)
    ) {
        0
    } else {
        2
    }
    return String.format(Locale.US, "%.${decimals}f", value)
}

/** Formats raw numeric input like "1000000.5" as "1,000,000.5" with exact cursor mapping. */
private object ThousandsVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val dotIndex = raw.indexOf('.')
        val intPart = if (dotIndex >= 0) raw.substring(0, dotIndex) else raw
        val fracPart = if (dotIndex >= 0) raw.substring(dotIndex) else ""

        val formattedInt = buildString {
            for (i in intPart.indices) {
                if (i > 0 && (intPart.length - i) % 3 == 0 && intPart[i].isDigit() && intPart[i - 1].isDigit()) {
                    append(',')
                }
                append(intPart[i])
            }
        }
        val out = formattedInt + fracPart

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped <= intPart.length) {
                    var commas = 0
                    for (i in 0 until clamped) {
                        if (i > 0 && (intPart.length - i) % 3 == 0 && intPart[i].isDigit() && intPart[i - 1].isDigit()) {
                            commas++
                        }
                    }
                    return clamped + commas
                }
                val totalCommas = formattedInt.length - intPart.length
                return clamped + totalCommas
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, out.length)
                var commasBefore = 0
                for (i in 0 until clamped) {
                    if (out[i] == ',') commasBefore++
                }
                return (clamped - commasBefore).coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(out), offsetMapping)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionEditorSheet(
    initial: Transaction?,
    initialType: String?,
    accounts: List<LedgerAccount>,
    assets: List<InvestmentAsset>,
    categories: List<Category>,
    fiatRate: Double,
    priceCurrency: String,
    prices: List<PriceQuote> = emptyList(),
    onEnsureRate: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (Transaction) -> Unit,
) {
    var type by remember(initial?.id) {
        mutableStateOf(initial?.type ?: initialType ?: TxTypes.EXPENSE)
    }
    var amount by remember(initial?.id) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var description by remember(initial?.id) { mutableStateOf(initial?.description ?: "") }
    var accountId by remember(initial?.id) {
        mutableStateOf(initial?.accountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id ?: "")
    }
    var fromAccountId by remember(initial?.id) {
        mutableStateOf(initial?.fromAccountId ?: accounts.firstOrNull()?.id ?: "")
    }
    var toAccountId by remember(initial?.id) {
        mutableStateOf(initial?.toAccountId ?: accounts.getOrNull(1)?.id ?: accounts.firstOrNull()?.id ?: "")
    }
    var categoryId by remember(initial?.id) { mutableStateOf(initial?.category ?: "") }
    var assetId by remember(initial?.id) {
        mutableStateOf(initial?.assetId ?: assets.firstOrNull()?.id ?: "")
    }
    var quantity by remember(initial?.id) {
        mutableStateOf(initial?.assetQuantity?.toString() ?: "")
    }
    var direction by remember(initial?.id) {
        mutableStateOf(initial?.direction ?: AdjustmentDirections.IN)
    }
    var dateMillis by remember(initial?.id) {
        mutableStateOf(initial?.createdAt ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val typeOptions = TxTypes.all.map { it to txTypeLabel(it) }
    val accountOptions = accounts.map { it.id to "${it.name} (${it.currency})" }
    val assetOptions = assets.map { it.id to "${it.name} (${it.symbol})" }
    val categoryOptions = listOf("" to "Uncategorized") + categories.map { it.id to it.name }
    val directionOptions = AdjustmentDirections.all.map {
        it to it.replaceFirstChar { c -> c.uppercase() }
    }

    val parsedAmount = amount.toDoubleOrNull() ?: 0.0
    val transferInvalid = type == TxTypes.TRANSFER &&
        (fromAccountId.isBlank() || toAccountId.isBlank() || fromAccountId == toAccountId)
    val canSave = parsedAmount > 0.0 &&
        (type == TxTypes.TRANSFER || accountId.isNotBlank()) &&
        !transferInvalid &&
        (type != TxTypes.INVESTMENT && type != TxTypes.INVESTMENT_RETURN || assets.isNotEmpty()) &&
        accounts.isNotEmpty()
    val selectedAccount = accounts.firstOrNull {
        it.id == if (type == TxTypes.TRANSFER) fromAccountId else accountId
    }
    val currency = selectedAccount?.currency ?: initial?.unit ?: "SATS"
    val fiatCode = if (currency.equals("SATS", ignoreCase = true) || currency.equals("BTC", ignoreCase = true)) {
        priceCurrency.uppercase()
    } else {
        currency.uppercase()
    }
    val effectiveFiatRate = rateForCurrency(fiatCode, prices, priceCurrency, fiatRate)
    LaunchedEffect(fiatCode) {
        onEnsureRate(fiatCode)
    }
    val showUnitToggle = type == TxTypes.INCOME || type == TxTypes.EXPENSE
    val canToggleInput = showUnitToggle && effectiveFiatRate > 0
    var inputInFiat by remember(initial?.id, currency) {
        mutableStateOf(!currency.equals("SATS", ignoreCase = true))
    }
    val storageAmount = if (canToggleInput) {
        when {
            inputInFiat && currency.equals("SATS", ignoreCase = true) ->
                (parsedAmount / effectiveFiatRate * 100_000_000.0).roundToLong().toDouble()
            !inputInFiat && currency.equals(fiatCode, ignoreCase = true) ->
                parsedAmount / 100_000_000.0 * effectiveFiatRate
            else -> parsedAmount
        }
    } else {
        parsedAmount
    }
    val computedSats: Long? = when {
        parsedAmount <= 0.0 -> null
        !inputInFiat -> parsedAmount.roundToLong()
        effectiveFiatRate > 0 -> (parsedAmount / effectiveFiatRate * 100_000_000.0).roundToLong()
        else -> null
    }
    val computedFiat: Double? = when {
        parsedAmount <= 0.0 -> null
        inputInFiat -> parsedAmount
        effectiveFiatRate > 0 -> parsedAmount / 100_000_000.0 * effectiveFiatRate
        else -> null
    }

    fun save() {
        val now = System.currentTimeMillis()
        val unit = selectedAccount?.currency ?: initial?.unit ?: "SATS"
        onSave(
            Transaction(
                id = initial?.id ?: newRecordId("tx"),
                owner = initial?.owner ?: "",
                type = type,
                amount = storageAmount,
                unit = unit,
                fiatAmount = computedFiat,
                fiatCurrency = if (computedFiat != null) fiatCode else null,
                satsAmount = computedSats,
                description = description.takeIf { it.isNotBlank() },
                category = categoryId.takeIf {
                    it.isNotBlank() && (type == TxTypes.INCOME || type == TxTypes.EXPENSE)
                },
                direction = direction.takeIf { type == TxTypes.ADJUSTMENT },
                accountId = accountId.takeIf { type != TxTypes.TRANSFER }?.ifBlank { null },
                fromAccountId = fromAccountId.takeIf { type == TxTypes.TRANSFER }?.ifBlank { null },
                toAccountId = toAccountId.takeIf { type == TxTypes.TRANSFER }?.ifBlank { null },
                assetId = assetId.takeIf {
                    it.isNotBlank() &&
                        (type == TxTypes.INVESTMENT || type == TxTypes.INVESTMENT_RETURN)
                },
                assetQuantity = quantity.toDoubleOrNull(),
                isManual = true,
                createdAt = dateMillis,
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
                        if (initial == null) "Add transaction" else "Edit transaction",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Record spending, income, transfers or investments.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                typeOptions.forEach { (value, label) ->
                    PzFilterChip(
                        selected = type == value,
                        label = label,
                        onClick = {
                            type = value
                            if (value == TxTypes.TRANSFER) {
                                fromAccountId = fromAccountId.ifBlank { accounts.firstOrNull()?.id ?: "" }
                                toAccountId = toAccountId.ifBlank {
                                    accounts.getOrNull(1)?.id ?: accounts.firstOrNull()?.id ?: ""
                                }
                            }
                        },
                    )
                }
            }

            // Unified Dual-Unit Amount Input (inline sats | FIAT pill + live auto-conversion)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val inputShape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .clip(inputShape)
                        .background(PzColors.surface2.copy(alpha = 0.7f))
                        .border(
                            1.25.dp,
                            if (parsedAmount > 0) PzColors.accent.copy(alpha = 0.55f) else PzColors.border,
                            inputShape,
                        )
                        .padding(start = 16.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val amountFocusRequester = remember { FocusRequester() }
                    LaunchedEffect(initial?.id) {
                        if (initial == null) {
                            kotlinx.coroutines.delay(140)
                            runCatching { amountFocusRequester.requestFocus() }
                        }
                    }
                    BasicTextField(
                        value = amount,
                        onValueChange = { raw ->
                            amount = raw.filter { it.isDigit() || it == '.' }
                                .let { if (it.count { c -> c == '.' } <= 1) it else it.dropLast(1) }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(amountFocusRequester),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = PzColors.text,
                        ),
                        cursorBrush = SolidColor(PzColors.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = ThousandsVisualTransformation,
                        decorationBox = { inner ->
                            Box {
                                if (amount.isEmpty()) {
                                    Text(
                                        text = "0",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PzColors.muted.copy(alpha = 0.6f),
                                    )
                                }
                                inner()
                            }
                        },
                    )

                    if (showUnitToggle) {
                        val toggleShape = RoundedCornerShape(999.dp)
                        Row(
                            modifier = Modifier
                                .clip(toggleShape)
                                .background(PzColors.surface)
                                .border(1.dp, PzColors.borderSoft, toggleShape)
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val satsSelected = !inputInFiat
                            Box(
                                modifier = Modifier
                                    .clip(toggleShape)
                                    .background(if (satsSelected) PzColors.zap else Color.Transparent)
                                    .clickable {
                                        if (inputInFiat) {
                                            if (parsedAmount > 0 && effectiveFiatRate > 0) {
                                                amount = (parsedAmount / effectiveFiatRate * 100_000_000.0)
                                                    .roundToLong()
                                                    .toString()
                                            }
                                            inputInFiat = false
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "sats",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (satsSelected) Color.White else PzColors.muted,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(toggleShape)
                                    .background(if (inputInFiat) PzColors.zap else Color.Transparent)
                                    .clickable {
                                        if (!inputInFiat) {
                                            if (parsedAmount > 0 && effectiveFiatRate > 0) {
                                                amount = formatEditorInput(
                                                    parsedAmount / 100_000_000.0 * effectiveFiatRate,
                                                    fiatCode,
                                                )
                                            }
                                            inputInFiat = true
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = fiatCode,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (inputInFiat) Color.White else PzColors.muted,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = currency.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.muted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(PzColors.surface)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                if (showUnitToggle) {
                    val conversionText = when {
                        effectiveFiatRate <= 0.0 -> "Loading $fiatCode rate…"
                        parsedAmount <= 0.0 -> "Tap sats or $fiatCode to auto-convert"
                        computedSats != null && computedFiat != null ->
                            "${formatAmount(computedSats.toDouble(), "SATS")} sats ~ ${formatAmount(computedFiat, fiatCode)} $fiatCode"
                        else -> null
                    }
                    if (conversionText != null) {
                        Text(
                            text = conversionText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            ),
                            fontWeight = FontWeight.Medium,
                            color = if (parsedAmount > 0) PzColors.zap else PzColors.muted,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                        )
                    }
                }

                // Quick-add currency-aware amount chips
                val activeChipUnit = (if (showUnitToggle && inputInFiat) fiatCode else currency).uppercase()
                val amountPresets = remember(activeChipUnit) {
                    when (activeChipUnit) {
                        "SATS" -> listOf("+1k" to 1_000.0, "+5k" to 5_000.0, "+21k" to 21_000.0, "+100k" to 100_000.0)
                        "LAK", "VND" -> listOf("+10k" to 10_000.0, "+50k" to 50_000.0, "+100k" to 100_000.0, "+500k" to 500_000.0)
                        "THB", "JPY" -> listOf("+50" to 50.0, "+100" to 100.0, "+500" to 500.0, "+1,000" to 1_000.0)
                        "BTC" -> listOf("+0.001" to 0.001, "+0.01" to 0.01, "+0.05" to 0.05)
                        else -> listOf("+5" to 5.0, "+10" to 10.0, "+25" to 25.0, "+100" to 100.0)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    amountPresets.forEach { (chipLabel, delta) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(PzColors.accent.copy(alpha = 0.12f))
                                .clickable {
                                    val next = parsedAmount + delta
                                    amount = if (activeChipUnit == "BTC") {
                                        String.format(Locale.US, "%.4f", next)
                                    } else if (next % 1.0 == 0.0) {
                                        next.roundToLong().toString()
                                    } else {
                                        String.format(Locale.US, "%.2f", next)
                                    }
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.accent,
                            )
                        }
                    }
                }
            }

            if (type == TxTypes.TRANSFER) {
                PzDropdown(
                    label = "From account",
                    options = accountOptions,
                    selectedId = fromAccountId,
                    onSelect = { fromAccountId = it },
                )
                PzDropdown(
                    label = "To account",
                    options = accountOptions,
                    selectedId = toAccountId,
                    onSelect = { toAccountId = it },
                )
                if (transferInvalid && accounts.isNotEmpty()) {
                    Text(
                        "Choose two different accounts for the transfer.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.expense,
                    )
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.Filled.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(DateFormat.format("MMM d, yyyy", dateMillis).toString())
                }
            } else {
                // Compact side-by-side Account + Date row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        PzDropdown(
                            label = "Account",
                            options = accountOptions,
                            selectedId = accountId,
                            onSelect = { accountId = it },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PzColors.surface2.copy(alpha = 0.7f))
                            .border(1.dp, PzColors.border, RoundedCornerShape(14.dp))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Filled.CalendarToday,
                            contentDescription = "Pick date",
                            tint = PzColors.accent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = DateFormat.format("MMM d", dateMillis).toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (type == TxTypes.INCOME || type == TxTypes.EXPENSE) {
                val relevantCategories = remember(categories, type) {
                    categories.filter { cat ->
                        cat.type.equals("both", ignoreCase = true) ||
                            cat.type.equals(type, ignoreCase = true)
                    }.ifEmpty { categories }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "CATEGORY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = PzColors.muted,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PzFilterChip(
                            selected = categoryId.isBlank(),
                            label = "None",
                            onClick = { categoryId = "" },
                        )
                        relevantCategories.forEach { cat ->
                            val chipLabel = if (cat.icon.isNotBlank()) "${cat.icon} ${cat.name}" else cat.name
                            PzFilterChip(
                                selected = categoryId == cat.id,
                                label = chipLabel,
                                onClick = { categoryId = cat.id },
                            )
                        }
                    }
                }
            }
            if (type == TxTypes.INVESTMENT || type == TxTypes.INVESTMENT_RETURN) {
                PzDropdown(
                    label = "Asset",
                    options = assetOptions,
                    selectedId = assetId,
                    onSelect = { assetId = it },
                )
                PzField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = "Asset quantity (optional)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            if (type == TxTypes.ADJUSTMENT) {
                PzDropdown(
                    label = "Direction",
                    options = directionOptions,
                    selectedId = direction,
                    onSelect = { direction = it },
                )
            }

            PzField(
                value = description,
                onValueChange = { description = it },
                label = "Description",
                singleLine = false,
                minLines = 2,
            )

            if (accounts.isEmpty()) {
                Text(
                    "Create an account from Accounts & assets before saving.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.zap,
                )
            }
            if ((type == TxTypes.INVESTMENT || type == TxTypes.INVESTMENT_RETURN) && assets.isEmpty()) {
                Text(
                    "Create an asset from Accounts & assets before saving an investment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.zap,
                )
            }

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

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { dateMillis = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private data class QuickAddOption(
    val type: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddSheet(
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onManageAccounts: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = listOf(
        QuickAddOption(
            TxTypes.EXPENSE,
            "Expense",
            "Money going out",
            Icons.Filled.ArrowUpward,
            PzColors.expense,
        ),
        QuickAddOption(
            TxTypes.INCOME,
            "Income",
            "Money coming in",
            Icons.Filled.ArrowDownward,
            PzColors.income,
        ),
        QuickAddOption(
            TxTypes.INVESTMENT,
            "Investment",
            "Buy or add to an asset",
            Icons.Filled.TrendingUp,
            PzColors.zap,
        ),
        QuickAddOption(
            TxTypes.TRANSFER,
            "Transfer",
            "Move money between accounts",
            Icons.Filled.SwapHoriz,
            PzColors.accent,
        ),
        QuickAddOption(
            TxTypes.ADJUSTMENT,
            "Adjustment",
            "Correct an account balance",
            Icons.Filled.Edit,
            PzColors.text2,
        ),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PzColors.surface,
        contentColor = PzColors.text,
        dragHandle = { BottomSheetDefaults.DragHandle(color = PzColors.border) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Add to ledger",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Choose what you want to record.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            options.forEachIndexed { index, option ->
                QuickAddRow(
                    icon = option.icon,
                    tint = option.tint,
                    title = option.title,
                    subtitle = option.subtitle,
                    onClick = { onSelect(option.type) },
                )
                if (index < options.lastIndex) PzDivider()
            }

            PzDivider()
            QuickAddRow(
                icon = Icons.Filled.AccountBalanceWallet,
                tint = PzColors.accent,
                title = "Manage accounts & assets",
                subtitle = "Edit cash accounts, currencies and holdings",
                onClick = onManageAccounts,
            )
        }
    }
}

@Composable
private fun QuickAddRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        PzIconChip(icon = icon, tint = tint, size = 38)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = PzColors.muted,
            modifier = Modifier.size(18.dp),
        )
    }
}
