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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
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
import space.bitos.pocketzap.core.ui.LocalPzBottomBarOverlay
import space.bitos.pocketzap.core.ui.LocalPzWindowPosture
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzHeaderIconButton
import space.bitos.pocketzap.core.ui.PzPageHeader
import space.bitos.pocketzap.core.ui.PzTwoPaneLayout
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
    onNewJournal: () -> Unit = {},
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
    val windowPosture = LocalPzWindowPosture.current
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
        val horizontalPad = if (windowPosture.isCoverCompact) PocketZapSpacing.md.dp else PocketZapSpacing.lg.dp
        val listPadding = PaddingValues(
            start = horizontalPad,
            end = horizontalPad,
            top = PocketZapSpacing.lg.dp,
            bottom = PocketZapSpacing.xxl.dp + LocalPzBottomBarOverlay.current,
        )
        val renderOverviewItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            item {
                PzPageHeader(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = pzString("nav.ledger"),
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
                item { PzBanner(message = message, isError = true) }
            }
        }
        val renderTransactionListItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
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
                                label = pzString("money.filterAll"),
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
                val displayUnit = if (state.displayUnit == "fiat" && fiatRate > 0) "fiat" else "sats"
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

        if (windowPosture.isTwoPane) {
            PzTwoPaneLayout(
                primaryWeight = 0.46f,
                primaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
                        content = renderOverviewItems,
                    )
                },
                secondaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
                        content = renderTransactionListItems,
                    )
                },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = listPadding,
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            ) {
                renderOverviewItems()
                renderTransactionListItems()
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
            recentTransactions = state.transactions,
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
            onNewJournal = {
                showQuickAdd = false
                onNewJournal()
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

internal fun primaryCurrency(accounts: List<LedgerAccount>): String =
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

internal fun txTypeIcon(type: String): ImageVector = when (type) {
    TxTypes.INCOME -> Icons.Filled.ArrowDownward
    TxTypes.EXPENSE -> Icons.Filled.ArrowUpward
    TxTypes.TRANSFER -> Icons.Filled.SwapHoriz
    TxTypes.INVESTMENT -> Icons.AutoMirrored.Filled.TrendingUp
    TxTypes.INVESTMENT_RETURN -> Icons.AutoMirrored.Filled.TrendingDown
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

internal fun fiatText(sats: Double, rate: Double, currency: String): String? {
    if (rate <= 0 || !sats.isFinite() || sats <= 0) return null
    val value = (sats / 100_000_000.0) * rate
    if (!value.isFinite() || value <= 0) return null
    return "${formatAmount(value, currency)} ${currency.uppercase()}"
}

internal fun rateForCurrency(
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
