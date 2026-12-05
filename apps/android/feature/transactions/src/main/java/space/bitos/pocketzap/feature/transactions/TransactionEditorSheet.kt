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
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzFilterChip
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
import space.bitos.pocketzap.core.ui.PzIconChip
import space.bitos.pocketzap.core.ui.pzString
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDate
import space.bitos.pocketzap.core.ui.txTypeColor
import space.bitos.pocketzap.core.ui.txTypeLabel

internal fun fiatToSats(value: Double, rate: Double): Double? {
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
internal fun TransactionEditorSheet(
    initial: Transaction?,
    initialType: String?,
    accounts: List<LedgerAccount>,
    assets: List<InvestmentAsset>,
    categories: List<Category>,
    recentTransactions: List<Transaction> = emptyList(),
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
        mutableStateOf(
            initial?.accountId
                ?: initial?.fromAccountId
                ?: initial?.toAccountId
                ?: accounts.firstOrNull { it.isDefault }?.id
                ?: accounts.firstOrNull()?.id
                ?: "",
        )
    }
    var fromAccountId by remember(initial?.id) {
        mutableStateOf(initial?.fromAccountId ?: accounts.firstOrNull()?.id ?: "")
    }
    var toAccountId by remember(initial?.id) {
        mutableStateOf(initial?.toAccountId ?: accounts.getOrNull(1)?.id ?: accounts.firstOrNull()?.id ?: "")
    }
    var targetAmount by remember(initial?.id) {
        mutableStateOf(initial?.targetAmount?.toString() ?: "")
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
    val assetOptions = assets.map {
        val label = if (it.symbol.isBlank()) it.name else "${it.name} (${it.symbol})"
        it.id to label
    }
    val categoryOptions = listOf("" to "Uncategorized") + categories.map { it.id to it.name }
    val directionOptions = AdjustmentDirections.all.map {
        it to it.replaceFirstChar { c -> c.uppercase() }
    }

    val parsedAmount = amount.toDoubleOrNull() ?: 0.0
    val fromAccountObj = accounts.firstOrNull { it.id == fromAccountId }
    val toAccountObj = accounts.firstOrNull { it.id == toAccountId }
    val isCrossCurrencyTransfer = type == TxTypes.TRANSFER &&
        fromAccountObj != null && toAccountObj != null &&
        fromAccountObj.currency != toAccountObj.currency
    val parsedTargetAmount = targetAmount.toDoubleOrNull()
    val transferInvalid = type == TxTypes.TRANSFER && (
        fromAccountId.isBlank() ||
            toAccountId.isBlank() ||
            fromAccountId == toAccountId ||
            (isCrossCurrencyTransfer && (parsedTargetAmount ?: 0.0) <= 0.0)
        )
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
                fromAccountId = when (type) {
                    TxTypes.TRANSFER -> fromAccountId.ifBlank { null }
                    TxTypes.INVESTMENT -> accountId.ifBlank { null }
                    else -> null
                },
                toAccountId = when (type) {
                    TxTypes.TRANSFER -> toAccountId.ifBlank { null }
                    TxTypes.INVESTMENT_RETURN -> accountId.ifBlank { null }
                    else -> null
                },
                targetAmount = parsedTargetAmount?.takeIf { isCrossCurrencyTransfer && it > 0.0 },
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
                        if (initial == null) pzString("tx.logTitle") else pzString("tx.editTitle"),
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

            // 1-tap "Repeat recent" presets for fast daily logging
            val recentPresets = remember(recentTransactions, type, initial?.id) {
                if (initial != null || (type != TxTypes.EXPENSE && type != TxTypes.INCOME)) {
                    emptyList()
                } else {
                    val seen = HashSet<String>()
                    buildList {
                        for (tx in recentTransactions) {
                            if (tx.type != type || tx.amount <= 0.0) continue
                            val desc = tx.description?.trim().orEmpty()
                            val cat = tx.category.orEmpty()
                            if (desc.isEmpty() && cat.isEmpty()) continue
                            val key = "${desc.lowercase()}|$cat|${tx.amount.toLong()}|${tx.unit.uppercase()}"
                            if (seen.add(key)) {
                                add(tx)
                                if (size == 4) break
                            }
                        }
                    }
                }
            }
            if (recentPresets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    recentPresets.forEach { preset ->
                        val catName = categories.firstOrNull { it.id == preset.category }?.name
                        val title = preset.description?.takeIf { it.isNotBlank() } ?: catName ?: txTypeLabel(preset.type)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(PzColors.surface2)
                                .border(1.dp, PzColors.borderSoft, RoundedCornerShape(999.dp))
                                .clickable {
                                    preset.accountId?.takeIf { it.isNotBlank() }?.let { accountId = it }
                                    categoryId = preset.category.orEmpty()
                                    description = preset.description.orEmpty()
                                    inputInFiat = !preset.unit.equals("SATS", ignoreCase = true)
                                    amount = if (preset.amount % 1.0 == 0.0) {
                                        preset.amount.roundToLong().toString()
                                    } else {
                                        preset.amount.toString()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelSmall,
                                color = PzColors.muted,
                            )
                            Text(
                                text = "${formatAmount(preset.amount, preset.unit)} ${preset.unit}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PzColors.accent,
                                maxLines = 1,
                            )
                        }
                    }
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
                if (isCrossCurrencyTransfer && toAccountObj != null) {
                    PzField(
                        value = targetAmount,
                        onValueChange = { targetAmount = it },
                        label = "Amount received (${toAccountObj.currency})",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                if (transferInvalid && accounts.isNotEmpty()) {
                    Text(
                        if (isCrossCurrencyTransfer && (parsedTargetAmount ?: 0.0) <= 0.0) {
                            "Enter the amount received in ${toAccountObj?.currency.orEmpty()}."
                        } else {
                            "Choose two different accounts for the transfer."
                        },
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
internal fun QuickAddSheet(
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onNewJournal: () -> Unit = {},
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
            Icons.AutoMirrored.Filled.TrendingUp,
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
                icon = Icons.AutoMirrored.Filled.MenuBook,
                tint = PzColors.accent,
                title = pzString("quickAdd.journalTitle"),
                subtitle = pzString("quickAdd.journalSub"),
                onClick = onNewJournal,
            )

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
