package space.bitos.pocketzap.feature.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.AdjustmentDirections
import space.bitos.pocketzap.core.rustbridge.AssetSubtypes
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.rustbridge.TxTypes
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzDropdown
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.txTypeColor
import space.bitos.pocketzap.core.ui.txTypeLabel

@Composable
fun TransactionsScreen(
    openCreate: Boolean = false,
    onConsumed: () -> Unit = {},
    viewModel: TransactionsViewModel = viewModel(),
) {
    val state = viewModel.state
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Transaction?>(null) }
    var showLedgerSetup by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    val visible = viewModel.visibleTransactions()

    LaunchedEffect(openCreate) {
        if (openCreate) {
            editing = null
            showEditor = true
            onConsumed()
        }
    }

    Scaffold(
        containerColor = PzColors.bg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editing = null
                    showEditor = true
                },
                containerColor = PzColors.accent,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add transaction", tint = PzColors.text)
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            "Ledger",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.text,
                        )
                        Text(
                            "${visible.size} transactions",
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.muted,
                        )
                    }
                    TextButton(onClick = { showLedgerSetup = true }) {
                        Text("Accounts & assets", color = PzColors.accent)
                    }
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
                PzField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    label = "Search description, category or type",
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = state.filterType == null,
                            onClick = { viewModel.setFilterType(null) },
                            label = { Text("All") },
                        )
                        TxTypes.all.forEach { type ->
                            FilterChip(
                                selected = state.filterType == type,
                                onClick = { viewModel.setFilterType(type) },
                                label = { Text(txTypeLabel(type)) },
                            )
                        }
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

            if (state.loading) {
                item { PzLoading() }
            } else if (visible.isEmpty()) {
                item {
                    PzCard {
                        PzEmpty(
                            icon = Icons.Filled.Edit,
                            title = "No transactions",
                            subtitle = "Use the + button to record income, expenses, transfers or investments.",
                        )
                    }
                }
            } else {
                items(visible, key = { it.id }) { tx ->
                    TransactionListItem(
                        tx = tx,
                        accountLabel = viewModel.accountName(tx.accountId),
                        categoryLabel = viewModel.categoryName(tx.category),
                        onEdit = {
                            editing = tx
                            showEditor = true
                        },
                        onDelete = { pendingDelete = tx },
                    )
                }
            }
        }
    }

    if (showEditor) {
        TransactionEditorDialog(
            initial = editing,
            accounts = state.accounts,
            assets = state.assets,
            categories = state.categories,
            onDismiss = {
                showEditor = false
                editing = null
            },
            onSave = { tx ->
                viewModel.saveTransaction(tx)
                showEditor = false
                editing = null
            },
        )
    }

    if (showLedgerSetup) {
        AccountsAssetsDialog(
            accounts = state.accounts,
            assets = state.assets,
            onAddAccount = viewModel::saveAccount,
            onDeleteAccount = viewModel::deleteAccount,
            onAddAsset = viewModel::saveAsset,
            onDeleteAsset = viewModel::deleteAsset,
            onDismiss = { showLedgerSetup = false },
        )
    }

    pendingDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete transaction?") },
            text = { Text("This removes the record from the local ledger and sync outbox.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTransaction(tx.id)
                    pendingDelete = null
                }) { Text("Delete", color = PzColors.expense) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun TransactionListItem(
    tx: Transaction,
    accountLabel: String,
    categoryLabel: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    PzCard(modifier = Modifier.clickable(onClick = onEdit)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tx.description?.takeIf { it.isNotBlank() } ?: txTypeLabel(tx.type),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = PzColors.text,
                )
                Text(
                    "${txTypeLabel(tx.type)} · $categoryLabel · $accountLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
                Text(
                    formatDate(tx.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${signFor(tx)}${formatAmount(tx.amount, tx.unit)} ${tx.unit}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = txTypeColor(tx.type),
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = PzColors.expense)
                }
            }
        }
    }
}

private fun signFor(tx: Transaction): String = when (tx.type) {
    TxTypes.INCOME, TxTypes.INVESTMENT_RETURN -> "+"
    TxTypes.EXPENSE, TxTypes.INVESTMENT -> "-"
    TxTypes.ADJUSTMENT -> if (tx.direction == AdjustmentDirections.OUT) "-" else "+"
    else -> ""
}

@Composable
private fun TransactionEditorDialog(
    initial: Transaction?,
    accounts: List<LedgerAccount>,
    assets: List<InvestmentAsset>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (Transaction) -> Unit,
) {
    var type by remember(initial?.id) { mutableStateOf(initial?.type ?: TxTypes.EXPENSE) }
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

    val typeOptions = TxTypes.all.map { it to txTypeLabel(it) }
    val accountOptions = accounts.map { it.id to "${it.name} (${it.currency})" }
    val assetOptions = assets.map { it.id to "${it.name} (${it.symbol})" }
    val categoryOptions = listOf("" to "Uncategorized") + categories.map { it.id to it.name }
    val directionOptions = AdjustmentDirections.all.map {
        it to it.replaceFirstChar { c -> c.uppercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add transaction" else "Edit transaction") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzDropdown(
                    label = "Type",
                    options = typeOptions,
                    selectedId = type,
                    onSelect = { type = it },
                )
                PzField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = "Amount",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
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
                } else {
                    PzDropdown(
                        label = "Account",
                        options = accountOptions,
                        selectedId = accountId,
                        onSelect = { accountId = it },
                    )
                }
                if (type == TxTypes.INCOME || type == TxTypes.EXPENSE) {
                    PzDropdown(
                        label = "Category",
                        options = categoryOptions,
                        selectedId = categoryId,
                        onSelect = { categoryId = it },
                    )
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
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val now = System.currentTimeMillis()
                val selectedAccount = accounts.firstOrNull {
                    it.id == if (type == TxTypes.TRANSFER) fromAccountId else accountId
                }
                val unit = selectedAccount?.currency ?: initial?.unit ?: "SATS"
                onSave(
                    Transaction(
                        id = initial?.id ?: newRecordId("tx"),
                        owner = initial?.owner ?: "",
                        type = type,
                        amount = amount.toDoubleOrNull() ?: 0.0,
                        unit = unit,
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
private fun AccountsAssetsDialog(
    accounts: List<LedgerAccount>,
    assets: List<InvestmentAsset>,
    onAddAccount: (LedgerAccount) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onAddAsset: (InvestmentAsset) -> Unit,
    onDeleteAsset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var accountName by remember { mutableStateOf("") }
    var accountCurrency by remember { mutableStateOf("SATS") }
    var openingBalance by remember { mutableStateOf("0") }

    var assetName by remember { mutableStateOf("") }
    var assetSubtype by remember { mutableStateOf(AssetSubtypes.CRYPTO) }
    var assetSymbol by remember { mutableStateOf("") }
    var confirmAccountId by remember { mutableStateOf<String?>(null) }
    var confirmAssetId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Accounts & assets") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzSectionTitle("Accounts")
                accounts.forEach { account ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(account.name, color = PzColors.text)
                            Text(
                                "${account.currency} · opening ${formatAmount(account.openingBalance)}" +
                                    if (account.isDefault) " · default" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = PzColors.muted,
                            )
                        }
                        if (confirmAccountId == account.id) {
                            TextButton(onClick = { confirmAccountId = null }) { Text("Cancel") }
                            TextButton(onClick = {
                                onDeleteAccount(account.id)
                                confirmAccountId = null
                            }) {
                                Text("Delete", color = PzColors.expense)
                            }
                        } else {
                            IconButton(onClick = { confirmAccountId = account.id }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Delete account",
                                    tint = PzColors.expense,
                                )
                            }
                        }
                    }
                }
                PzField(accountName, { accountName = it }, "Account name")
                Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                    PzField(
                        value = accountCurrency,
                        onValueChange = { accountCurrency = it.uppercase() },
                        label = "Currency",
                        modifier = Modifier.weight(1f),
                    )
                    PzField(
                        value = openingBalance,
                        onValueChange = { openingBalance = it },
                        label = "Opening balance",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                PzPrimaryButton(
                    text = "Add account",
                    onClick = {
                        if (accountName.isNotBlank()) {
                            val now = System.currentTimeMillis()
                            onAddAccount(
                                LedgerAccount(
                                    id = newRecordId("acc"),
                                    name = accountName.trim(),
                                    currency = accountCurrency.ifBlank { "SATS" },
                                    openingBalance = openingBalance.toDoubleOrNull() ?: 0.0,
                                    isDefault = accounts.isEmpty(),
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                            accountName = ""
                            openingBalance = "0"
                        }
                    },
                )

                PzDivider()
                PzSectionTitle("Assets")
                assets.forEach { asset ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(asset.name, color = PzColors.text)
                            Text(
                                "${asset.symbol} · ${asset.subtype}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PzColors.muted,
                            )
                        }
                        if (confirmAssetId == asset.id) {
                            TextButton(onClick = { confirmAssetId = null }) { Text("Cancel") }
                            TextButton(onClick = {
                                onDeleteAsset(asset.id)
                                confirmAssetId = null
                            }) {
                                Text("Delete", color = PzColors.expense)
                            }
                        } else {
                            IconButton(onClick = { confirmAssetId = asset.id }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Delete asset",
                                    tint = PzColors.expense,
                                )
                            }
                        }
                    }
                }
                PzField(assetName, { assetName = it }, "Asset name")
                PzDropdown(
                    label = "Subtype",
                    options = AssetSubtypes.all.map {
                        it to it.replaceFirstChar { c -> c.uppercase() }
                    },
                    selectedId = assetSubtype,
                    onSelect = { assetSubtype = it },
                )
                PzField(assetSymbol, { assetSymbol = it.uppercase() }, "Symbol")
                PzPrimaryButton(
                    text = "Add asset",
                    onClick = {
                        if (assetName.isNotBlank()) {
                            val now = System.currentTimeMillis()
                            onAddAsset(
                                InvestmentAsset(
                                    id = newRecordId("ast"),
                                    name = assetName.trim(),
                                    subtype = assetSubtype,
                                    symbol = assetSymbol.trim().uppercase(),
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                            assetName = ""
                            assetSymbol = ""
                        }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
