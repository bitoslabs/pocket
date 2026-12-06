package space.bitos.pocketzap.feature.settings

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Locale
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.AssetPosition
import space.bitos.pocketzap.core.rustbridge.AssetSubtypes
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.security.BiometricGate
import space.bitos.pocketzap.core.ui.LocalPocketZapPalette
import space.bitos.pocketzap.core.ui.LocalPocketZapThemeController
import space.bitos.pocketzap.core.ui.LocalPzLocalization
import space.bitos.pocketzap.core.ui.PzLanguage
import space.bitos.pocketzap.core.ui.pzString
import space.bitos.pocketzap.core.ui.PzAccentPreset
import space.bitos.pocketzap.core.ui.PzAccents
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzConfirmDialog
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzDropdown
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzFontStyle
import space.bitos.pocketzap.core.ui.PzIconChip
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzProfileAvatar
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzTextSize
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDateTime


internal val categoryIconChoices = listOf(
    "🍔", "☕", "🛒", "🚗", "⛽", "🏠", "💡", "📱", "🎮", "🎬",
    "🎵", "✈️", "🏥", "💊", "📚", "🎓", "👕", "💄", "🐶", "🎁",
    "💼", "💰", "📈", "💻", "❤️", "🌱", "🔧", "📌", "⚡", "🏦",
)

internal val fiatCurrencies = listOf(
    "USD", "EUR", "GBP", "JPY", "CNY", "KRW", "INR", "SGD", "MYR",
    "THB", "LAK", "VND", "PHP", "IDR", "AUD", "CAD", "BRL", "NGN", "ZAR",
    "RUB", "TRY", "AED", "CHF", "SEK", "MXN",
)

internal val categoryColorChoices = listOf(
    "#FF6B6B", "#F97316", "#F59E0B", "#EAB308", "#22C55E", "#10B981",
    "#14B8A6", "#06B6D4", "#3B82F6", "#6366F1", "#8B5CF6", "#A855F7",
    "#EC4899", "#F43F5E", "#8C8C8C",
)

internal val categoryFilters = listOf(
    "all" to "All",
    "expense" to "Expense",
    "income" to "Income",
    "both" to "Both",
)

internal fun categoryColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }
        .getOrDefault(Color(0xFF8C8C8C))


@Composable
internal fun CategoriesSection(
    state: SettingsUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: String,
    onFilterChange: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Category) -> Unit,
    onDelete: (String) -> Unit,
) {
    val normalizedQuery = query.trim().lowercase()
    val visible = state.categories
        .filter { filter == "all" || it.type == filter }
        .filter { normalizedQuery.isEmpty() || it.name.lowercase().contains(normalizedQuery) }
        .sortedBy { it.name.lowercase() }
    val groups = listOf("expense", "income", "both").mapNotNull { type ->
        val items = visible.filter { it.type == type }
        if (items.isEmpty()) null else type to items
    }

    PzCard {
        PzSectionTitle(
            title = "Categories",
            eyebrow = "Labels",
            subtitle = "Built-ins are read-only; custom labels sync",
            actionLabel = "Add",
            onAction = onAdd,
        )
        PzField(
            value = query,
            onValueChange = onQueryChange,
            label = "Search categories",
            trailingIcon = {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = PzColors.muted,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            categoryFilters.forEach { (value, label) ->
                PzFilterChip(
                    selected = filter == value,
                    label = label,
                    onClick = { onFilterChange(value) },
                )
            }
        }

        if (visible.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = PocketZapSpacing.lg.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.xs.dp),
            ) {
                Text(
                    "No categories match",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text,
                )
                Text(
                    "Try another word or filter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
            }
        }

        groups.forEach { (type, items) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = PocketZapSpacing.xs.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    type.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.muted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${items.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text2,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(PzColors.surface2)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            items.forEach { category ->
                CategoryRow(
                    category = category,
                    onEdit = { onEdit(category) },
                    onDelete = { onDelete(category.id) },
                )
                if (category.id != items.last().id) PzDivider()
            }
        }
    }
}

@Composable
private fun CategoryRow(
    category: Category,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val tint = categoryColor(category.color)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (category.isCustom) Modifier.clickable(onClick = onEdit) else Modifier,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(category.icon.ifBlank { "🏷️" }, fontSize = 19.sp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                category.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (category.isCustom) {
                    "${category.type.replaceFirstChar { it.uppercase() }} · Custom"
                } else {
                    category.type.replaceFirstChar { it.uppercase() }
                },
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (category.isCustom) {
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "Edit category",
                    tint = PzColors.text2,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Delete category",
                    tint = PzColors.expense,
                )
            }
        } else {
            Text(
                "Built-in",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CategoryEditorSheet(
    initial: Category?,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: String, color: String, type: String) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var icon by remember(initial?.id) {
        mutableStateOf(initial?.icon?.ifBlank { "📌" } ?: "📌")
    }
    var color by remember(initial?.id) {
        mutableStateOf(initial?.color?.ifBlank { "#8C8C8C" } ?: "#8C8C8C")
    }
    var type by remember(initial?.id) { mutableStateOf(initial?.type ?: "expense") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tint = categoryColor(color)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (initial == null) "New category" else "Edit category",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Name it, pick an icon and color.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PzColors.surface2)
                    .border(1.dp, PzColors.borderSoft, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(icon, fontSize = 22.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        name.ifBlank { "Category name" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${type.replaceFirstChar { it.uppercase() }} · Preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
            }

            PzField(name, { name = it }, "Category name")

            Text(
                "TYPE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = PzColors.muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                categoryFilters.drop(1).forEach { (value, label) ->
                    PzFilterChip(
                        selected = type == value,
                        label = label,
                        onClick = { type = value },
                    )
                }
            }

            Text(
                "ICON",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = PzColors.muted,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                categoryIconChoices.forEach { emoji ->
                    val selected = icon == emoji
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) PzColors.accent.copy(alpha = 0.16f)
                                else PzColors.surface2,
                            )
                            .border(
                                1.dp,
                                if (selected) PzColors.accent else PzColors.borderSoft,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { icon = emoji },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(emoji, fontSize = 19.sp)
                    }
                }
            }

            Text(
                "COLOR",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = PzColors.muted,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                categoryColorChoices.forEach { hex ->
                    val selected = color.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(categoryColor(hex))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) PzColors.text else PzColors.borderSoft,
                                shape = CircleShape,
                            )
                            .clickable { color = hex },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.size(4.dp))
            PzPrimaryButton(
                text = if (initial == null) "Add category" else "Save changes",
                onClick = { onSave(name, icon, color, type) },
                modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountsSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    var editorVisible by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LedgerAccount?>(null) }
    val totals = state.accounts
        .groupBy { it.currency }
        .mapValues { (_, accounts) ->
            accounts.sumOf { state.accountBalances[it.id] ?: it.openingBalance }
        }
        .toSortedMap()

    PzCard {
        PzSectionTitle(
            title = "Accounts",
            eyebrow = "Ledger",
            subtitle = "Cash balances by account and currency",
            actionLabel = "Add",
            onAction = {
                editing = null
                editorVisible = true
            },
        )

        if (state.accounts.isEmpty()) {
            PzEmpty(
                icon = Icons.Filled.AccountBalanceWallet,
                title = "No accounts yet",
                subtitle = "Add a cash account to separate balances, currencies and transfers.",
                actionLabel = "Add first account",
                onAction = {
                    editing = null
                    editorVisible = true
                },
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                totals.forEach { (currency, total) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PzColors.surface2)
                            .border(1.dp, PzColors.borderSoft, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "${formatAmount(total, currency)} $currency",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                    }
                }
            }

            state.accounts.forEachIndexed { index, account ->
                val balance = state.accountBalances[account.id] ?: account.openingBalance
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            editing = account
                            editorVisible = true
                        }
                        .padding(vertical = 10.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                ) {
                    PzIconChip(
                        icon = Icons.Filled.AccountBalanceWallet,
                        tint = PzColors.accent,
                        size = 38,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                account.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (account.isDefault) {
                                Text(
                                    "Default",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PzColors.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(PzColors.accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            "${account.currency} · opening ${formatAmount(account.openingBalance, account.currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            formatAmount(balance, account.currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.income,
                        )
                        Text(
                            "balance",
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                        )
                    }
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = "Edit ${account.name}",
                        tint = PzColors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (index < state.accounts.lastIndex) PzDivider()
            }

            Text(
                "Tap an account to edit. Transfers require matching currencies.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "QUICK ADD",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.muted,
            )
            val quickPresets = remember {
                listOf(
                    Triple("+ ⚡ Sats", "Lightning Sats", "SATS"),
                    Triple("+ 🇱🇦 Kip", "Kip Cash", "LAK"),
                    Triple("+ 🇹🇭 Baht", "Baht Cash", "THB"),
                    Triple("+ 🇺🇸 USD", "USD Cash", "USD"),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                quickPresets.forEach { (label, name, currency) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(PzColors.accent.copy(alpha = 0.12f))
                            .clickable {
                                viewModel.saveAccount(
                                    existing = null,
                                    name = name,
                                    currency = currency,
                                    openingBalance = "0",
                                    makeDefault = state.accounts.isEmpty(),
                                )
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.accent,
                        )
                    }
                }
            }
        }
    }

    if (editorVisible) {
        AccountEditorSheet(
            initial = editing,
            balance = editing?.let { state.accountBalances[it.id] ?: it.openingBalance },
            isFirstAccount = state.accounts.isEmpty(),
            onDismiss = {
                editorVisible = false
                editing = null
            },
            onSave = { name, currency, opening, makeDefault ->
                viewModel.saveAccount(editing, name, currency, opening, makeDefault)
                editorVisible = false
                editing = null
            },
            onDelete = editing?.let { account ->
                {
                    viewModel.deleteAccount(account.id)
                    editorVisible = false
                    editing = null
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssetsSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    var editorVisible by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<InvestmentAsset?>(null) }
    val totalCost = state.assetPositions.values.sumOf { it.costBasis }

    PzCard {
        PzSectionTitle(
            title = "Assets",
            eyebrow = "Portfolio",
            subtitle = "Holdings, quantity and cost basis",
            actionLabel = "Add",
            onAction = {
                editing = null
                editorVisible = true
            },
        )

        if (state.assets.isEmpty()) {
            PzEmpty(
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                title = "No assets yet",
                subtitle = "Add an asset before recording an investment or return.",
                actionLabel = "Add first asset",
                onAction = {
                    editing = null
                    editorVisible = true
                },
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PzColors.zap.copy(alpha = 0.12f))
                        .border(1.dp, PzColors.zap.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        "${state.assets.size} holding${if (state.assets.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.zap,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PzColors.surface2)
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        "Cost basis ${formatAmount(totalCost)} sats",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                }
            }

            state.assets.forEachIndexed { index, asset ->
                val position = state.assetPositions[asset.id]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            editing = asset
                            editorVisible = true
                        }
                        .padding(vertical = 10.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                ) {
                    PzIconChip(
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        tint = PzColors.zap,
                        size = 38,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            asset.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            buildString {
                                append(asset.subtype.replaceFirstChar { it.uppercase() })
                                if (asset.symbol.isNotBlank()) append(" · ${asset.symbol}")
                                if (position != null && position.quantity != 0.0) {
                                    append(" · ${formatAmount(position.quantity)} units")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                        )
                    }
                    if (position != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                formatAmount(position.costBasis),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PzColors.zap,
                            )
                            Text(
                                "cost basis",
                                style = MaterialTheme.typography.labelSmall,
                                color = PzColors.muted,
                            )
                        }
                    }
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = "Edit ${asset.name}",
                        tint = PzColors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (index < state.assets.lastIndex) PzDivider()
            }

            Text(
                "Tap an asset to edit. Investment entries update quantity and cost basis.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
    }

    if (editorVisible) {
        AssetEditorSheet(
            initial = editing,
            position = editing?.let { state.assetPositions[it.id] },
            onDismiss = {
                editorVisible = false
                editing = null
            },
            onSave = { name, subtype, symbol ->
                viewModel.saveAsset(editing, name, subtype, symbol)
                editorVisible = false
                editing = null
            },
            onDelete = editing?.let { asset ->
                {
                    viewModel.deleteAsset(asset.id)
                    editorVisible = false
                    editing = null
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountEditorSheet(
    initial: LedgerAccount?,
    balance: Double?,
    isFirstAccount: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, currency: String, opening: String, makeDefault: Boolean) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var currency by remember(initial?.id) { mutableStateOf(initial?.currency ?: "SATS") }
    var opening by remember(initial?.id) {
        mutableStateOf(initial?.openingBalance?.toString() ?: "0")
    }
    var makeDefault by remember(initial?.id) {
        mutableStateOf(initial?.isDefault == true || (initial == null && isFirstAccount))
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accountCurrencies = listOf("SATS", "BTC") + fiatCurrencies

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xxl.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (initial == null) "New account" else "Edit account",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Separate cash by currency. The first account becomes the default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            PzField(
                value = name,
                onValueChange = { name = it },
                label = "Account name",
            )
            PzDropdown(
                label = "Currency",
                options = accountCurrencies.map { it to it },
                selectedId = currency,
                onSelect = { currency = it },
            )
            PzField(
                value = opening,
                onValueChange = { opening = it },
                label = "Opening balance",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Text(
                "Opening balance is the starting amount before transactions.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
            if (balance != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PzColors.surface2)
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Current balance",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                    Text(
                        formatAmount(balance, currency),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.income,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Default account",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Text(
                        "Unassigned entries and new transactions use this account.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
                Switch(
                    checked = makeDefault,
                    onCheckedChange = { makeDefault = it },
                    enabled = initial?.isDefault != true &&
                        !(initial == null && isFirstAccount),
                    colors = SwitchDefaults.colors(checkedTrackColor = PzColors.accent),
                )
            }

            PzPrimaryButton(
                text = if (initial == null) "Add account" else "Save changes",
                onClick = { onSave(name, currency, opening, makeDefault) },
                modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank(),
            )
            if (onDelete != null) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete account", color = PzColors.expense)
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete account?") },
            text = {
                Text(
                    "Transactions keep their history but this account will no longer be available " +
                        "for new entries.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text("Delete", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssetEditorSheet(
    initial: InvestmentAsset?,
    position: AssetPosition?,
    onDismiss: () -> Unit,
    onSave: (name: String, subtype: String, symbol: String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var subtype by remember(initial?.id) {
        mutableStateOf(initial?.subtype ?: AssetSubtypes.CRYPTO)
    }
    var symbol by remember(initial?.id) { mutableStateOf(initial?.symbol.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xxl.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (initial == null) "New asset" else "Edit asset",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Used by investment and investment-return entries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            PzField(
                value = name,
                onValueChange = { name = it },
                label = "Asset name",
            )
            PzDropdown(
                label = "Subtype",
                options = AssetSubtypes.all.map {
                    it to it.replaceFirstChar { c -> c.uppercase() }
                },
                selectedId = subtype,
                onSelect = { subtype = it },
            )
            PzField(
                value = symbol,
                onValueChange = { symbol = it.uppercase() },
                label = "Symbol",
            )
            if (position != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PzColors.surface2)
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            "Position",
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.muted,
                        )
                        Text(
                            "${formatAmount(position.quantity)} units",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "Cost basis",
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.muted,
                        )
                        Text(
                            formatAmount(position.costBasis),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.zap,
                        )
                    }
                }
            }

            PzPrimaryButton(
                text = if (initial == null) "Add asset" else "Save changes",
                onClick = { onSave(name, subtype, symbol) },
                modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank(),
            )
            if (onDelete != null) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Delete asset", color = PzColors.expense)
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete asset?") },
            text = { Text("Investment entries keep their history but this asset will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text("Delete", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
internal fun BackupSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    PzCard {
        PzSectionTitle(
            title = "Encrypted backup",
            eyebrow = "Data",
            subtitle = "NIP-04 document encrypted to your Nostr key",
            actionLabel = "Export",
            onAction = viewModel::exportBackup,
        )
        Text(
            "Exports every owned record as a NIP-04 document. Paste a backup document below " +
                "to restore it.",
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.muted,
        )
        if (state.backupText.isNotBlank()) {
            PzField(
                value = state.backupText,
                onValueChange = viewModel::setBackupText,
                label = "Backup document",
                singleLine = false,
                minLines = 4,
            )
        }
        PzField(
            value = state.restoreText,
            onValueChange = viewModel::setRestoreText,
            label = "Restore document",
            singleLine = false,
            minLines = 3,
        )
        PzPrimaryButton(
            text = "Restore backup",
            onClick = viewModel::importBackup,
            enabled = state.restoreText.isNotBlank(),
        )
    }
}

