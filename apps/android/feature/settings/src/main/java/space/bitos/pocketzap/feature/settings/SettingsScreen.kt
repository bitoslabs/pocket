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

private val categoryIconChoices = listOf(
    "🍔", "☕", "🛒", "🚗", "⛽", "🏠", "💡", "📱", "🎮", "🎬",
    "🎵", "✈️", "🏥", "💊", "📚", "🎓", "👕", "💄", "🐶", "🎁",
    "💼", "💰", "📈", "💻", "❤️", "🌱", "🔧", "📌", "⚡", "🏦",
)

private val fiatCurrencies = listOf(
    "USD", "EUR", "GBP", "JPY", "CNY", "KRW", "INR", "SGD", "MYR",
    "THB", "LAK", "VND", "PHP", "IDR", "AUD", "CAD", "BRL", "NGN", "ZAR",
    "RUB", "TRY", "AED", "CHF", "SEK", "MXN",
)

private val categoryColorChoices = listOf(
    "#FF6B6B", "#F97316", "#F59E0B", "#EAB308", "#22C55E", "#10B981",
    "#14B8A6", "#06B6D4", "#3B82F6", "#6366F1", "#8B5CF6", "#A855F7",
    "#EC4899", "#F43F5E", "#8C8C8C",
)

private val categoryFilters = listOf(
    "all" to "All",
    "expense" to "Expense",
    "income" to "Income",
    "both" to "Both",
)

private fun categoryColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }
        .getOrDefault(Color(0xFF8C8C8C))

private enum class SettingsPage(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val lightTint: Long,
    val darkTint: Long,
) {
    Appearance(
        "appearance", "Appearance", "Theme, accent, font and density",
        Icons.Filled.Palette, 0xFFAF52DEL, 0xFFBF5AF2L,
    ),
    Language(
        "language", "Language", "Lao, Thai or English",
        Icons.Filled.Language, 0xFF007AFFL, 0xFF0A84FFL,
    ),
    Identity(
        "identity", "Identity & security", "Account, keys and sign-in",
        Icons.Filled.Person, 0xFF34C759L, 0xFF30D158L,
    ),
    Relays(
        "relays", "Relays", "Nostr connections and health",
        Icons.Filled.Wifi, 0xFF007AFFL, 0xFF0A84FFL,
    ),
    Price(
        "price", "BTC price", "Quotes and fiat conversion",
        Icons.Filled.AttachMoney, 0xFFFF9500L, 0xFFFF9F0AL,
    ),
    Sync(
        "sync", "Sync", "Nostr sync state and recovery",
        Icons.Filled.Sync, 0xFF30B0C7L, 0xFF40C8E0L,
    ),
    Categories(
        "categories", "Categories", "Income and expense labels",
        Icons.Filled.Category, 0xFFFF2D55L, 0xFFFF375FL,
    ),
    Accounts(
        "accounts", "Accounts", "Balances and default account",
        Icons.Filled.AccountBalanceWallet, 0xFF34C759L, 0xFF30D158L,
    ),
    Assets(
        "assets", "Assets", "Investment holdings and cost basis",
        Icons.AutoMirrored.Filled.TrendingUp, 0xFF5856D6L, 0xFF5E5CE6L,
    ),
    Backup(
        "backup", "Encrypted backup", "Export and restore your data",
        Icons.Filled.Backup, 0xFF5856D6L, 0xFF5E5CE6L,
    ),
    About(
        "about", "About PocketZap", "Version, source code, contributor & donate",
        Icons.Filled.Info, 0xFFFF9500L, 0xFFFF9F0AL,
    ),
}

@Composable
private fun SettingsPage.iconTint(): Color =
    Color(if (LocalPocketZapPalette.current.dark) darkTint else lightTint)

@Composable
fun SettingsScreen(
    onLoggedOut: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    initialPage: String? = null,
    onInitialPageConsumed: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(),
) {
    val state = viewModel.state
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.0.0" }
    }
    val clipboard = LocalClipboardManager.current
    val gate = remember(context) { BiometricGate.from(context) }
    var pageKey by rememberSaveable { mutableStateOf<String?>(initialPage) }
    LaunchedEffect(initialPage) {
        if (initialPage != null) {
            pageKey = initialPage
            onInitialPageConsumed()
        }
    }
    var nsecInput by remember { mutableStateOf("") }
    var relayInput by remember { mutableStateOf("") }
    var confirmCategoryId by remember { mutableStateOf<String?>(null) }
    var categoryQuery by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf("all") }
    var categorySheetVisible by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmErase by remember { mutableStateOf(false) }
    var backupNsec by remember { mutableStateOf<String?>(null) }
    var backupRevealed by remember { mutableStateOf(false) }
    var generatedRevealed by remember(state.generatedNsec) { mutableStateOf(false) }
    var backupToSave by remember { mutableStateOf<String?>(null) }
    val page = SettingsPage.entries.firstOrNull { it.key == pageKey }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val nsec = backupToSave
        if (uri != null && !nsec.isNullOrBlank()) {
            runCatching {
                val document = JSONObject()
                    .put("type", "nostr-identity-backup")
                    .put("app", "PocketZap")
                    .put("npub", viewModel.state.authInfo.npub.orEmpty())
                    .put("nsec", nsec)
                    .toString(2)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(document)
                } ?: error("Could not open the selected file")
            }.onSuccess {
                backupNsec = null
                backupRevealed = false
                viewModel.showMessage("Secret key backup saved")
            }.onFailure { error ->
                viewModel.setError(error.message ?: "Could not save the backup file")
            }
        }
        backupToSave = null
    }

    val requestBackup: () -> Unit = {
        gate.authenticate(
            title = "Back up secret key",
            subtitle = "Authenticate to reveal your nsec",
            allowFallback = false,
            onSuccess = {
                val nsec = viewModel.storedSecret()
                if (nsec.isNullOrBlank()) {
                    viewModel.setError("No stored nsec found on this device")
                } else {
                    backupNsec = nsec
                    backupRevealed = false
                }
            },
            onFailure = viewModel::setError,
        )
    }

    BackHandler(enabled = page != null) { pageKey = null }

    LaunchedEffect(state.loggedOut) {
        if (state.loggedOut) {
            viewModel.consumeLogout()
            onLoggedOut()
        }
    }

    LaunchedEffect(state.dataErased) {
        if (state.dataErased) {
            viewModel.consumeDataErased()
            onLoggedOut()
        }
    }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(2600)
            viewModel.clearMessage()
        }
    }

    if (page == null) {
        SettingsHome(
            state = state,
            appVersion = appVersion,
            onOpen = { pageKey = it.key },
            onOpenAssistant = onOpenAssistant,
            onBack = onBack,
        )
    } else {
        SettingsDetail(
            page = page,
            state = state,
            onBack = { pageKey = null },
            appearance = { AppearanceSection() },
            language = { LanguageSection(onSelected = { pageKey = null }) },
            identity = {
                IdentitySection(
                    state = state,
                    viewModel = viewModel,
                    clipboard = clipboard,
                    nsecInput = nsecInput,
                    onNsecInput = { nsecInput = it },
                    requireUnlock = state.requireUnlock,
                    onToggleUnlock = viewModel::setRequireUnlock,
                    onRequestBackup = requestBackup,
                    onRequestLogout = { confirmLogout = true },
                    onRequestErase = { confirmErase = true },
                )
            },
            relays = {
                RelaysSection(
                    state = state,
                    viewModel = viewModel,
                    relayInput = relayInput,
                    onRelayInput = { relayInput = it },
                )
            },
            price = { PriceSection(state = state, viewModel = viewModel) },
            sync = { SyncSection(state = state, viewModel = viewModel) },
            categories = {
                CategoriesSection(
                    state = state,
                    query = categoryQuery,
                    onQueryChange = { categoryQuery = it },
                    filter = categoryFilter,
                    onFilterChange = { categoryFilter = it },
                    onAdd = {
                        editingCategory = null
                        categorySheetVisible = true
                    },
                    onEdit = {
                        editingCategory = it
                        categorySheetVisible = true
                    },
                    onDelete = { confirmCategoryId = it },
                )
            },
            accounts = { AccountsSection(state = state, viewModel = viewModel) },
            assets = { AssetsSection(state = state, viewModel = viewModel) },
            backup = { BackupSection(state = state, viewModel = viewModel) },
            about = {
                AboutSection(
                    appVersion = appVersion,
                    clipboard = clipboard,
                    onMessage = viewModel::showMessage,
                )
            },
        )
    }

    confirmLogout.takeIf { it }?.let {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log out and remove key?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                    Text(
                        "This removes the signing key and nsec from this device. Your local " +
                            "ledger stays here, but without a backup you cannot sign in again.",
                    )
                    if (!state.remoteSessionAvailable) {
                        TextButton(
                            onClick = {
                                confirmLogout = false
                                requestBackup()
                            },
                        ) {
                            Text("Back up key first", color = PzColors.accent)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    viewModel.logout()
                }) {
                    Text("Remove key", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Cancel") }
            },
        )
    }

    confirmErase.takeIf { it }?.let {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("Erase all data?") },
            text = {
                Text(
                    "This permanently deletes every account, transaction, journal entry, budget, " +
                        "recurring rule, category, cached rate, relay override, and the signing key " +
                        "on this device. Export a backup first if you want to keep anything. " +
                        "This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmErase = false
                    viewModel.eraseAllData()
                }) {
                    Text("Erase everything", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmErase = false }) { Text("Cancel") }
            },
        )
    }

    backupNsec?.let { nsec ->
        AlertDialog(
            onDismissRequest = {
                backupNsec = null
                backupRevealed = false
            },
            title = { Text("Back up secret key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                    Text(
                        "Anyone with this key controls your identity. Store the backup offline " +
                            "and never share it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.zap,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PzColors.surface2)
                            .padding(12.dp),
                    ) {
                        Text(
                            if (backupRevealed) nsec else "••••••••••••••••••••••••",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = PzColors.text,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.xs.dp)) {
                        TextButton(onClick = { backupRevealed = !backupRevealed }) {
                            Icon(
                                if (backupRevealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (backupRevealed) "Hide" else "Reveal")
                        }
                        TextButton(onClick = {
                            copySensitiveSecret(context, nsec)
                            viewModel.showMessage("Secret key copied. Clear your clipboard when done.")
                        }) {
                            Text("Copy")
                        }
                        TextButton(onClick = {
                            backupToSave = nsec
                            backupLauncher.launch("pocketzap-identity-backup.json")
                        }) {
                            Text("Save file")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    backupNsec = null
                    backupRevealed = false
                }) { Text("Done") }
            },
        )
    }

    if (categorySheetVisible) {
        CategoryEditorSheet(
            initial = editingCategory,
            onDismiss = {
                categorySheetVisible = false
                editingCategory = null
            },
            onSave = { name, icon, color, type ->
                viewModel.saveCategory(editingCategory, name, icon, color, type)
                categorySheetVisible = false
                editingCategory = null
            },
        )
    }

    confirmCategoryId?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmCategoryId = null },
            title = { Text("Delete category?") },
            text = { Text("Transactions keep their history but become uncategorized.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCategory(id)
                    confirmCategoryId = null
                }) {
                    Text("Delete", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCategoryId = null }) { Text("Cancel") }
            },
        )
    }

    state.generatedNsec?.let { nsec ->
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Save your nsec now") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                    Text(
                        "This secret is shown once and is stored in the Android Keystore vault. " +
                            "Anyone with it controls this identity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.zap,
                    )
                    Text(
                        if (generatedRevealed) nsec else "••••••••••••••••••••••••",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = PzColors.text,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.xs.dp)) {
                        TextButton(onClick = { generatedRevealed = !generatedRevealed }) {
                            Icon(
                                if (generatedRevealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (generatedRevealed) "Hide" else "Reveal")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { clipboard.setText(AnnotatedString(nsec)) }) {
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    generatedRevealed = false
                    viewModel.dismissGeneratedNsec()
                }) { Text("I saved it") }
            },
        )
    }
}

@Composable
private fun SettingsHome(
    state: SettingsUiState,
    appVersion: String,
    onOpen: (SettingsPage) -> Unit,
    onOpenAssistant: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val identity = state.authInfo.npub ?: state.authInfo.owner
    val initial = identity.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
    val themeController = LocalPocketZapThemeController.current
    val themeState = themeController?.state

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PocketZapSpacing.lg.dp,
            end = PocketZapSpacing.lg.dp,
            top = PocketZapSpacing.lg.dp,
            bottom = PocketZapSpacing.xxl.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = PzColors.text,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Profile & Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Your account, preferences and network.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                PzAssistantButton(onClick = onOpenAssistant)
            }
        }

        item {
            val identityTint = SettingsPage.Identity.iconTint()
            val signedIn = state.authInfo.authenticated
            PzCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(SettingsPage.Identity) }
                        .padding(vertical = PocketZapSpacing.xs.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (signedIn) identityTint else PzColors.surface2)
                            .border(
                                1.dp,
                                if (signedIn) Color.Transparent else PzColors.border,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            initial,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (signedIn) Color.White else PzColors.muted,
                        )
                    }
                    Spacer(Modifier.width(PocketZapSpacing.md.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (state.authInfo.authenticated) "Signed in" else "Guest workspace",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            shortKey(identity.ifBlank { "No identity yet" }),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = PzColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (state.authInfo.authenticated) {
                                    PzColors.income.copy(alpha = 0.14f)
                                } else {
                                    PzColors.surface2
                                },
                            )
                            .padding(horizontal = PocketZapSpacing.sm.dp, vertical = PocketZapSpacing.xs.dp),
                    ) {
                        Text(
                            if (state.authInfo.authenticated) "Nostr" else "Local",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.authInfo.authenticated) PzColors.income else PzColors.muted,
                        )
                    }
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = PzColors.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        item { SettingsStatus(state) }

        themeController?.let { controller ->
            item {
                val activeMode = controller.state.mode
                PzCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PzThemeMode.entries.forEach { mode ->
                            val selected = activeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) PzColors.accent else PzColors.surface2)
                                    .clickable { controller.setMode(mode) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else PzColors.text2,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.loading) {
            item { PzLoading() }
        }

        item {
            val localization = LocalPzLocalization.current
            SettingsGroup("Preferences") {
                SettingsRow(
                    icon = SettingsPage.Appearance.icon,
                    iconTint = SettingsPage.Appearance.iconTint(),
                    title = pzString("profile.appearance"),
                    subtitle = themeState?.let { "Theme: ${it.mode.label} · ${it.accentHex}" }
                        ?: "Theme, accent, font and density",
                    onClick = { onOpen(SettingsPage.Appearance) },
                )
                SettingsDivider()
                SettingsRow(
                    icon = SettingsPage.Language.icon,
                    iconTint = SettingsPage.Language.iconTint(),
                    title = pzString("profile.language"),
                    subtitle = "${localization.language.flag} ${localization.language.nativeLabel}",
                    onClick = { onOpen(SettingsPage.Language) },
                )
                SettingsDivider()
                SettingsRow(
                    icon = SettingsPage.Identity.icon,
                    iconTint = SettingsPage.Identity.iconTint(),
                    title = "${pzString("profile.account")} & ${pzString("profile.security")}",
                    subtitle = if (state.authInfo.authenticated) {
                        "${pzString("profile.signedInNostr")} · key ${if (state.storedKeyAvailable) "stored" else "not stored"}"
                    } else {
                        "Import or generate an identity"
                    },
                    onClick = { onOpen(SettingsPage.Identity) },
                )
            }
        }

        item {
            PzCard(modifier = Modifier.clickable(onClick = onOpenAssistant)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PzColors.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("AI assistant", fontWeight = FontWeight.SemiBold, color = PzColors.text)
                        Text(
                            state.aiBalance?.let { "${formatAmount(it.toDoubleOrNull() ?: 0.0)} credits · tap to open & top up" }
                                ?: "Tap to open Assistant & check credits",
                            fontSize = 11.sp,
                            color = PzColors.muted,
                        )
                        Text(
                            "Zero-retention: only tool aggregates leave the device.",
                            fontSize = 10.sp,
                            color = PzColors.muted,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = PzColors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item {
            SettingsGroup("Network") {
                SettingsRow(
                    icon = SettingsPage.Relays.icon,
                    iconTint = SettingsPage.Relays.iconTint(),
                    title = pzString("profile.relays"),
                    subtitle = "${state.relays.size} relay${if (state.relays.size == 1) "" else "s"}",
                    onClick = { onOpen(SettingsPage.Relays) },
                )
                SettingsDivider()
                SettingsRow(
                    icon = SettingsPage.Price.icon,
                    iconTint = SettingsPage.Price.iconTint(),
                    title = pzString("profile.moneyRate"),
                    subtitle = "${state.priceCurrency} · ${state.quotes.size} cached quote${if (state.quotes.size == 1) "" else "s"}",
                    onClick = { onOpen(SettingsPage.Price) },
                )
                SettingsDivider()
                SettingsRow(
                    icon = SettingsPage.Sync.icon,
                    iconTint = SettingsPage.Sync.iconTint(),
                    title = pzString("profile.sync"),
                    subtitle = when {
                        state.syncStatus.pending > 0 -> "${state.syncStatus.pending} pending"
                        state.syncStatus.online -> "Online · ${state.syncStatus.status}"
                        else -> state.syncStatus.status
                    },
                    onClick = { onOpen(SettingsPage.Sync) },
                )
            }
        }

        item {
            SettingsGroup(pzString("profile.data")) {
                SettingsRow(
                    icon = SettingsPage.Categories.icon,
                    iconTint = SettingsPage.Categories.iconTint(),
                    title = pzString("profile.categories"),
                    subtitle = "${state.categories.size} labels",
                    onClick = { onOpen(SettingsPage.Categories) },
                )
                SettingsDivider()
                SettingsRow(
                    icon = SettingsPage.Accounts.icon,
                    iconTint = SettingsPage.Accounts.iconTint(),
                    title = pzString("profile.accounts"),
                    subtitle = "${state.accounts.size} account${if (state.accounts.size == 1) "" else "s"}",
                    onClick = { onOpen(SettingsPage.Accounts) },
                )
                SettingsDivider()
                SettingsRow(
                    icon = SettingsPage.Assets.icon,
                    iconTint = SettingsPage.Assets.iconTint(),
                    title = pzString("profile.assets"),
                    subtitle = "${state.assets.size} asset${if (state.assets.size == 1) "" else "s"}",
                    onClick = { onOpen(SettingsPage.Assets) },
                )
                SettingsDivider()
                SettingsRow(
                    icon = SettingsPage.Backup.icon,
                    iconTint = SettingsPage.Backup.iconTint(),
                    title = pzString("profile.export"),
                    subtitle = "NIP-04 encrypted export and restore",
                    onClick = { onOpen(SettingsPage.Backup) },
                )
            }
        }

        item {
            SettingsGroup(pzString("nav.about")) {
                SettingsRow(
                    icon = SettingsPage.About.icon,
                    iconTint = SettingsPage.About.iconTint(),
                    title = pzString("profile.aboutApp"),
                    subtitle = "v$appVersion · bitOS · Source & Donate",
                    onClick = { onOpen(SettingsPage.About) },
                )
            }
        }
    }
}

@Composable
private fun SettingsDetail(
    page: SettingsPage,
    state: SettingsUiState,
    onBack: () -> Unit,
    appearance: @Composable () -> Unit,
    language: @Composable () -> Unit,
    identity: @Composable () -> Unit,
    relays: @Composable () -> Unit,
    price: @Composable () -> Unit,
    sync: @Composable () -> Unit,
    categories: @Composable () -> Unit,
    accounts: @Composable () -> Unit,
    assets: @Composable () -> Unit,
    backup: @Composable () -> Unit,
    about: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PocketZapSpacing.sm.dp, vertical = PocketZapSpacing.xs.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PzColors.text,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when (page) {
                        SettingsPage.Appearance -> pzString("profile.appearance")
                        SettingsPage.Language -> pzString("profile.language")
                        SettingsPage.Identity -> "${pzString("profile.account")} & ${pzString("profile.security")}"
                        SettingsPage.Relays -> pzString("profile.relays")
                        SettingsPage.Price -> pzString("profile.moneyRate")
                        SettingsPage.Sync -> pzString("profile.sync")
                        SettingsPage.Categories -> pzString("profile.categories")
                        SettingsPage.Accounts -> pzString("profile.accounts")
                        SettingsPage.Assets -> pzString("profile.assets")
                        SettingsPage.Backup -> pzString("profile.export")
                        SettingsPage.About -> pzString("profile.aboutApp")
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Text(
                    if (page == SettingsPage.Language) pzString("profile.languageSub") else page.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = PocketZapSpacing.lg.dp,
                end = PocketZapSpacing.lg.dp,
                top = PocketZapSpacing.xs.dp,
                bottom = PocketZapSpacing.xxl.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            item { SettingsStatus(state) }
            item {
                when (page) {
                    SettingsPage.Appearance -> appearance()
                    SettingsPage.Language -> language()
                    SettingsPage.Identity -> identity()
                    SettingsPage.Relays -> relays()
                    SettingsPage.Price -> price()
                    SettingsPage.Sync -> sync()
                    SettingsPage.Categories -> categories()
                    SettingsPage.Accounts -> accounts()
                    SettingsPage.Assets -> assets()
                    SettingsPage.Backup -> backup()
                    SettingsPage.About -> about()
                }
            }
        }
    }
}

@Composable
private fun SettingsStatus(state: SettingsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
        if (!state.coreAvailable) {
            PzBanner(
                message = "Rust core not bundled. Settings actions are limited until " +
                    "libpocketzap_ffi.so is packaged.",
            )
        }
        if (!state.encryptedStorageAvailable) {
            PzBanner(
                message = "Encrypted Keystore storage is unavailable on this device. The nsec " +
                    "is kept in process memory only.",
                isError = true,
            )
        }
        state.error?.let { PzBanner(message = it, isError = true) }
        state.message?.let { PzBanner(message = it) }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = PzColors.muted,
            modifier = Modifier.padding(
                start = PocketZapSpacing.sm.dp,
                top = PocketZapSpacing.sm.dp,
                bottom = 2.dp,
            ),
        )
        PzCard(contentSpacing = 0.dp) { content() }
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 44.dp + PocketZapSpacing.md.dp),
    ) {
        PzDivider()
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = PocketZapSpacing.sm.dp + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconTint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(PocketZapSpacing.md.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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

@Composable
private fun LanguageSection(onSelected: () -> Unit) {
    val localization = LocalPzLocalization.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    PzCard {
        PzSectionTitle(
            title = pzString("profile.language"),
            eyebrow = pzString("profile.languageSub"),
            subtitle = "${localization.language.flag} ${localization.language.nativeLabel}",
        )
        PzLanguage.entries.forEachIndexed { index, lang ->
            val selected = localization.language == lang
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) PzColors.accent.copy(alpha = 0.12f) else PzColors.surface2)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) PzColors.accent else PzColors.borderSoft,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable {
                        haptic.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove,
                        )
                        if (!selected) {
                            localization.setLanguage(lang)
                        }
                        onSelected()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = lang.flag, style = MaterialTheme.typography.titleMedium)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = lang.nativeLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Text(
                        text = lang.bcp47,
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = PzColors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (index < PzLanguage.entries.lastIndex) {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSection() {
    val controller = LocalPocketZapThemeController.current ?: return
    val state = controller.state
    var showCustomPicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.lg.dp)) {
        SettingsGroup(pzString("profile.appearance")) {
            PzThemeMode.entries.forEachIndexed { index, mode ->
                ThemeModeRow(
                    icon = when (mode) {
                        PzThemeMode.System -> Icons.Filled.PhoneAndroid
                        PzThemeMode.Light -> Icons.Filled.LightMode
                        PzThemeMode.Dark -> Icons.Filled.DarkMode
                    },
                    title = mode.label,
                    subtitle = when (mode) {
                        PzThemeMode.System -> "Follow system setting"
                        PzThemeMode.Light -> "Always light theme"
                        PzThemeMode.Dark -> "Always dark theme"
                    },
                    selected = state.mode == mode,
                    onClick = { controller.setMode(mode) },
                )
                if (index < PzThemeMode.entries.lastIndex) PzDivider()
            }
        }

        SettingsGroup(pzString("profile.accentColor")) {
            val selectedName = PzAccents.presets.firstOrNull {
                it.hex.equals(state.accentHex, ignoreCase = true)
            }?.name
            val accentPreview = runCatching {
                Color(android.graphics.Color.parseColor(state.accentHex))
            }.getOrDefault(PzColors.accent)

            Column(
                modifier = Modifier.padding(vertical = PocketZapSpacing.xs.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Accent color",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${selectedName ?: "Custom"} · ${state.accentHex.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = PzColors.accent,
                        maxLines = 1,
                    )
                }

                Text(
                    "Used for buttons, selected tabs, switches, and highlights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PzAccents.presets.forEach { preset ->
                        AccentSwatch(
                            preset = preset,
                            selected = state.accentHex.equals(preset.hex, ignoreCase = true),
                            onClick = { controller.setAccent(preset.hex) },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PzColors.surface2)
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(12.dp))
                        .clickable { showCustomPicker = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(accentPreview)
                            .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
                    )
                    Spacer(Modifier.width(PocketZapSpacing.sm.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Custom color",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            state.accentHex.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = PzColors.muted,
                        )
                    }
                    Icon(
                        Icons.Filled.Palette,
                        contentDescription = null,
                        tint = PzColors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                TextButton(
                    onClick = {
                        controller.setMode(PzThemeMode.Light)
                        controller.setAccent(PzAccents.DEFAULT_HEX)
                        controller.setFont(PzFontStyle.System)
                        controller.setTextSize(PzTextSize.Default)
                        controller.setCompact(false)
                    },
                ) {
                    Text("Reset to reference", color = PzColors.accent)
                }
            }
        }

        SettingsGroup("Display") {
            SettingsControlRow(
                icon = Icons.Filled.FormatSize,
                title = "Font Size",
                subtitle = "Adjust text size across the app",
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PzColors.surface2)
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PzTextSize.entries.forEach { size ->
                        val selected = state.textSize == size
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) PzColors.accent.copy(alpha = 0.16f) else Color.Transparent,
                                )
                                .clickable { controller.setTextSize(size) }
                                .heightIn(min = 44.dp)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                size.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PzColors.accent else PzColors.text2,
                            )
                        }
                    }
                }
            }
            PzDivider()
            SettingsControlRow(
                icon = Icons.Filled.SpaceDashboard,
                title = "Compact Mode",
                subtitle = "Reduce spacing for denser screens.",
            ) {
                Switch(
                    checked = state.compact,
                    onCheckedChange = controller::setCompact,
                    colors = SwitchDefaults.colors(checkedTrackColor = PzColors.accent),
                )
            }
            PzDivider()
            Column(
                modifier = Modifier.padding(vertical = PocketZapSpacing.sm.dp + 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconChip(Icons.Filled.TextFormat)
                    Spacer(Modifier.width(PocketZapSpacing.md.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Typeface",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            "System, Chanthavong, Serif, Mono, Playful",
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PzFontStyle.entries.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            row.forEach { font ->
                                AppearanceChoice(
                                    text = font.label,
                                    selected = state.font == font,
                                    modifier = Modifier.weight(1f),
                                ) { controller.setFont(font) }
                            }
                            repeat(3 - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomPicker) {
        CustomAccentSheet(
            initialHex = state.accentHex,
            onDismiss = { showCustomPicker = false },
            onApply = { hex ->
                controller.setAccent(hex)
                showCustomPicker = false
            },
        )
    }
}

@Composable
private fun ThemeModeRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = PocketZapSpacing.sm.dp + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(icon)
        Spacer(Modifier.width(PocketZapSpacing.md.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = PzColors.accent,
                unselectedColor = PzColors.muted,
            ),
        )
    }
}

@Composable
private fun SettingsControlRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = PocketZapSpacing.sm.dp + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(icon)
        Spacer(Modifier.width(PocketZapSpacing.md.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        Spacer(Modifier.width(PocketZapSpacing.sm.dp))
        control()
    }
}

@Composable
private fun IconChip(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(PzColors.accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = PzColors.accent, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun AccentSwatch(
    preset: PzAccentPreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = runCatching {
        Color(android.graphics.Color.parseColor(preset.hex))
    }.getOrDefault(PzColors.accent)
    val checkColor = if (color.luminance() > 0.45f) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        Color.White
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = "${preset.name} accent" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
        )
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = checkColor,
                modifier = Modifier.size(18.dp),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .border(2.dp, PzColors.text, CircleShape),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomAccentSheet(
    initialHex: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialColor = remember(initialHex) {
        parseAccentColor(initialHex) ?: Color(0xFF22D3EE)
    }
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember(initialHex) { mutableStateOf(initialHsv[0]) }
    var saturation by remember(initialHex) { mutableStateOf(initialHsv[1]) }
    var brightness by remember(initialHex) { mutableStateOf(initialHsv[2]) }
    var hexInput by remember(initialHex) { mutableStateOf(initialHex.uppercase()) }

    val selectedColor = Color.hsv(hue, saturation, brightness)
    val onColor = if (selectedColor.luminance() > 0.45f) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        Color.White
    }
    val contrast = whiteContrast(selectedColor)
    val hexIsValid = parseAccentColor(hexInput) != null

    fun syncFromHex(raw: String) {
        val parsed = parseAccentColor(raw) ?: return
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(parsed.toArgb(), hsv)
        hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = PzColors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.lg.dp),
        ) {
            Text(
                "Custom accent",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(selectedColor)
                        .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = onColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        colorToHex(selectedColor),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Text(
                        "Accent preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Zap",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = onColor,
                            modifier = Modifier
                                .background(selectedColor, RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                        Text(
                            "Selected",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = selectedColor,
                            modifier = Modifier
                                .background(selectedColor.copy(alpha = 0.14f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            SaturationValueBox(
                hue = hue,
                saturation = saturation,
                brightness = brightness,
                onPick = { nextSaturation, nextBrightness ->
                    saturation = nextSaturation
                    brightness = nextBrightness
                    hexInput = colorToHex(Color.hsv(hue, nextSaturation, nextBrightness))
                },
            )

            HueBar(
                hue = hue,
                onPick = { nextHue ->
                    hue = nextHue
                    hexInput = colorToHex(Color.hsv(nextHue, saturation, brightness))
                },
            )

            PzField(
                value = hexInput,
                onValueChange = { raw ->
                    hexInput = raw
                    syncFromHex(raw)
                },
                label = "Hex color",
            )

            if (!hexIsValid) {
                Text(
                    "Enter a hex color like #22D3EE.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.expense,
                )
            }

            if (contrast < 3f) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PzColors.expense.copy(alpha = 0.08f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "White text on this accent is low contrast (${String.format(Locale.US, "%.1f", contrast)}:1).",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.expense,
                    )
                    TextButton(
                        onClick = {
                            darkenForContrast(colorToHex(selectedColor))?.let { deeper ->
                                hexInput = deeper
                                syncFromHex(deeper)
                            }
                        },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(
                            "Use a deeper shade",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.accent,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PzPrimaryButton(
                    text = "Apply",
                    onClick = {
                        onApply(colorToHex(selectedColor))
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = hexIsValid,
                )
            }
        }
    }
}

@Composable
private fun SaturationValueBox(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onPick: (Float, Float) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                fun update(position: Offset) {
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()
                    if (width <= 0f || height <= 0f) return
                    onPick(
                        (position.x / width).coerceIn(0f, 1f),
                        1f - (position.y / height).coerceIn(0f, 1f),
                    )
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    update(down.position)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change ->
                            if (change.pressed) {
                                update(change.position)
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

            val x = saturation.coerceIn(0f, 1f) * size.width
            val y = (1f - brightness.coerceIn(0f, 1f)) * size.height
            val center = Offset(x, y)
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = 10.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun HueBar(
    hue: Float,
    onPick: (Float) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                fun update(position: Offset) {
                    if (size.width <= 0) return
                    onPick((position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    update(down.position)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change ->
                            if (change.pressed) {
                                update(change.position)
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.horizontalGradient(
                    listOf(
                        Color.Red,
                        Color.Yellow,
                        Color.Green,
                        Color.Cyan,
                        Color.Blue,
                        Color.Magenta,
                        Color.Red,
                    ),
                ),
            )
            val x = (hue / 360f).coerceIn(0f, 1f) * size.width
            val center = Offset(x, size.height / 2f)
            drawCircle(
                color = Color.White,
                radius = 8.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = 9.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

private fun colorToHex(color: Color): String =
    String.format(Locale.US, "#%06X", 0xFFFFFF and color.toArgb())

private fun parseAccentColor(raw: String): Color? {
    var value = raw.trim().removePrefix("#")
    if (value.length == 3) value = value.map { "$it$it" }.joinToString("")
    if (value.length != 6) return null
    return runCatching { Color(android.graphics.Color.parseColor("#$value")) }.getOrNull()
}

private fun whiteContrast(color: Color): Float =
    1.05f / (color.luminance() + 0.05f)

private fun darkenForContrast(hex: String): String? {
    var color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() ?: return null
    var steps = 0
    while (whiteContrast(color) < 3f && steps < 12) {
        color = lerp(color, Color.Black, 0.15f)
        steps++
    }
    return colorToHex(color)
}

@Composable
private fun IdentitySection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    clipboard: ClipboardManager,
    nsecInput: String,
    onNsecInput: (String) -> Unit,
    requireUnlock: Boolean,
    onToggleUnlock: (Boolean) -> Unit,
    onRequestBackup: () -> Unit,
    onRequestLogout: () -> Unit,
    onRequestErase: () -> Unit,
) {
    var showProfileEditor by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp)) {
        ProfileCard(
            state = state,
            onEdit = { showProfileEditor = true },
        )

        PzCard {
            PzSectionTitle(
                title = "Identity",
                eyebrow = "Account",
                subtitle = "Nostr keys and sign-in state",
            )
            val identity = state.authInfo.npub ?: state.authInfo.owner
            val initial = identity.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(PzColors.accent.copy(alpha = 0.14f))
                        .border(1.dp, PzColors.accent.copy(alpha = 0.3f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        initial,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.accent,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (state.authInfo.authenticated) "Signed in with Nostr"
                        else "Guest workspace",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Text(
                        shortKey(identity.ifBlank { "No identity yet" }),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = PzColors.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (state.authInfo.authenticated) PzColors.income.copy(alpha = 0.14f)
                            else PzColors.surface2,
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        if (state.authInfo.authenticated) "Nostr" else "Local",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (state.authInfo.authenticated) PzColors.income
                        else PzColors.muted,
                    )
                }
            }
            PzDivider()
            IdentityKeyRow("Owner", state.authInfo.owner, clipboard)
            state.authInfo.npub?.let { IdentityKeyRow("npub", it, clipboard) }
            state.authInfo.pubkey?.let { IdentityKeyRow("pubkey", it, clipboard) }
            PzKeyValueRow(
                "Key storage",
                when {
                    state.remoteSessionAvailable -> "Remote signer (NIP-46)"
                    state.storedKeyAvailable -> "Encrypted Android Keystore"
                    else -> "Not stored"
                },
                valueColor = if (state.storedKeyAvailable) PzColors.income else PzColors.muted,
            )
            Text(
                "Public identifiers are shortened. Tap the copy icon to copy the full value.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )

            if (!state.authInfo.authenticated) {
                PzField(
                    value = nsecInput,
                    onValueChange = onNsecInput,
                    label = "Import nsec",
                    visualTransformation = PasswordVisualTransformation(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                    PzPrimaryButton(
                        text = "Import",
                        onClick = {
                            viewModel.importNsec(nsecInput)
                            onNsecInput("")
                        },
                        modifier = Modifier.weight(1f),
                        enabled = nsecInput.isNotBlank(),
                    )
                    PzSecondaryButton(
                        text = "Generate",
                        onClick = viewModel::generateAccount,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        PzCard {
            PzSectionTitle(
                title = "App security",
                eyebrow = "Protection",
                subtitle = "Unlock and secret-key recovery",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                Icon(
                    Icons.Filled.Key,
                    contentDescription = null,
                    tint = PzColors.accent,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Require unlock",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Text(
                        if (requireUnlock) {
                            "Face, fingerprint or device PIN is required at launch."
                        } else {
                            "PocketZap opens directly while the device is unlocked."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
                Switch(
                    checked = requireUnlock,
                    onCheckedChange = onToggleUnlock,
                    enabled = state.storedKeyAvailable,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = PzColors.accent,
                    ),
                )
            }
            if (!state.storedKeyAvailable) {
                Text(
                    "Import or generate a key to enable app unlock.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
            }
            PzSecondaryButton(
                text = "Back up secret key",
                onClick = onRequestBackup,
                enabled = state.storedKeyAvailable && !state.remoteSessionAvailable,
            )
            Text(
                if (state.remoteSessionAvailable) {
                    "This key is managed by your remote signer. Back it up inside the signer app; " +
                        "PocketZap never has the nsec."
                } else {
                    "The backup contains your nsec. Anyone with it controls this identity, so keep " +
                        "it offline and never share it."
                },
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }

        PzCard {
            PzSectionTitle(
                title = "Danger zone",
                eyebrow = "This device",
                subtitle = "Remove access and delete data",
            )
            Text(
                "Logging out removes the nsec and signing key from this device. Erasing also " +
                    "deletes every account, transaction, journal entry, budget, recurring rule, " +
                    "category, cached rate and relay override. Neither can be undone.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.text2,
            )
            if (state.authInfo.authenticated || state.storedKeyAvailable) {
                DangerActionButton(
                    text = "Log out and remove key",
                    onClick = onRequestLogout,
                )
            }
            DangerActionButton(
                text = "Erase all data",
                onClick = onRequestErase,
            )
        }
    }

    if (showProfileEditor) {
        ProfileEditorSheet(
            initialName = state.profileName,
            initialAbout = state.profileAbout,
            initialPicture = state.profilePicture,
            initialNip05 = state.profileNip05,
            initialLud16 = state.profileLud16,
            onDismiss = { showProfileEditor = false },
            onSave = { name, about, picture, nip05, lud16 ->
                viewModel.saveProfile(name, about, picture, nip05, lud16)
                showProfileEditor = false
            },
        )
    }
}

@Composable
private fun ProfileCard(
    state: SettingsUiState,
    onEdit: () -> Unit,
) {
    val name = state.profileName.ifBlank {
        if (state.authInfo.authenticated) "Nostr profile" else "Local profile"
    }
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            PzProfileAvatar(
                name = name,
                pictureUrl = state.profilePicture,
                size = 54.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Text(
                    shortKey(state.authInfo.npub ?: state.authInfo.owner.ifBlank { "No identity yet" }),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = PzColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onEdit) {
                Text("Edit profile", color = PzColors.accent)
            }
        }
        if (state.profileAbout.isNotBlank()) {
            Text(
                state.profileAbout,
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.text2,
            )
        }
        if (state.profileNip05.isNotBlank() || state.profileLud16.isNotBlank()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                if (state.profileNip05.isNotBlank()) {
                    ProfileChip(icon = Icons.Filled.Check, text = state.profileNip05)
                }
                if (state.profileLud16.isNotBlank()) {
                    ProfileChip(icon = Icons.Filled.Bolt, text = state.profileLud16)
                }
            }
        } else {
            Text(
                "Add a NIP-05 identifier and Lightning address so people can verify and zap you.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        if (state.profilePublishing) {
            Text(
                "Publishing profile to Nostr…",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.zap,
            )
        }
    }
}

@Composable
private fun ProfileChip(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(PzColors.surface2)
            .border(1.dp, PzColors.borderSoft, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.xs.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = PzColors.accent,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = PzColors.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileEditorSheet(
    initialName: String,
    initialAbout: String,
    initialPicture: String,
    initialNip05: String,
    initialLud16: String,
    onDismiss: () -> Unit,
    onSave: (name: String, about: String, picture: String, nip05: String, lud16: String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var about by remember { mutableStateOf(initialAbout) }
    var picture by remember { mutableStateOf(initialPicture) }
    var nip05 by remember { mutableStateOf(initialNip05) }
    var lud16 by remember { mutableStateOf(initialLud16) }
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
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Edit profile",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Publish a kind 0 profile so other Nostr apps can find you.",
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
                onValueChange = { name = it.take(40) },
                label = "Display name",
            )
            PzField(
                value = about,
                onValueChange = { about = it.take(160) },
                label = "Bio",
                singleLine = false,
                minLines = 3,
            )
            PzField(
                value = picture,
                onValueChange = { picture = it.take(400) },
                label = "Picture URL",
            )
            PzField(
                value = nip05,
                onValueChange = { nip05 = it.take(120) },
                label = "NIP-05 identifier (you@domain.com)",
            )
            PzField(
                value = lud16,
                onValueChange = { lud16 = it.take(120) },
                label = "Lightning address (you@getalby.com)",
            )
            Text(
                "Saved locally first. When signed in, PocketZap signs and publishes kind 0 to your relays.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                PzSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PzPrimaryButton(
                    text = "Save profile",
                    onClick = { onSave(name, about, picture, nip05, lud16) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DangerActionButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PzColors.expense),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = PzColors.expense),
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

private fun copySensitiveSecret(context: Context, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    val clip = ClipData.newPlainText("PocketZap nsec", value)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}

@Composable
private fun IdentityKeyRow(
    label: String,
    value: String,
    clipboard: ClipboardManager,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.muted,
            modifier = Modifier.width(72.dp),
        )
        Text(
            shortKey(value.ifBlank { "—" }),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = PzColors.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { clipboard.setText(AnnotatedString(value)) },
            enabled = value.isNotBlank(),
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                Icons.Filled.ContentCopy,
                contentDescription = "Copy $label",
                tint = PzColors.muted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun RelaysSection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    relayInput: String,
    onRelayInput: (String) -> Unit,
) {
    PzCard {
        PzSectionTitle(
            title = "Nostr relays",
            eyebrow = "Network",
            subtitle = "Where events are published and read",
            actionLabel = "Probe",
            onAction = viewModel::probeRelays,
        )
        if (state.relays.isEmpty()) {
            Text(
                "No relays configured. Add a wss:// endpoint to sync with Nostr.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        }
        state.relays.forEach { relay ->
            val status = state.relayStatuses.firstOrNull { it.url == relay }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = PocketZapSpacing.xs.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        relay,
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (status != null) {
                        Text(
                            if (status.connected) "Connected" else status.error.ifBlank { "Offline" },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (status.connected) PzColors.income else PzColors.expense,
                        )
                    }
                }
                IconButton(onClick = { viewModel.removeRelay(relay) }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Remove relay",
                        tint = PzColors.expense,
                    )
                }
            }
            PzDivider()
        }
        PzField(relayInput, onRelayInput, "Add relay (wss://...)")
        PzPrimaryButton(
            text = "Add relay",
            onClick = {
                viewModel.addRelay(relayInput)
                onRelayInput("")
            },
            enabled = relayInput.isNotBlank(),
        )
    }
}

@Composable
private fun PriceSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val quote = state.quotes.firstOrNull {
        it.currency.equals(state.priceCurrency, ignoreCase = true)
    }
    val effectiveRate = if (state.rateSource == "manual" && state.manualRate > 0.0) {
        state.manualRate
    } else {
        quote?.btcRate ?: 0.0
    }

    PzCard {
        PzSectionTitle(
            title = "BTC price",
            eyebrow = "Market",
            subtitle = "Fiat display, rate source and conversions",
            actionLabel = "Refresh",
            onAction = viewModel::refreshPrice,
        )

        PzDropdown(
            label = "Fiat currency",
            options = fiatCurrencies.map { it to it },
            selectedId = state.priceCurrency,
            onSelect = viewModel::setPriceCurrency,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Show fiat values",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text,
                )
                Text(
                    if (state.showFiat) {
                        "Compare sats with ${state.priceCurrency} where the app shows money."
                    } else {
                        "Show sats only."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
            }
            Switch(
                checked = state.showFiat,
                onCheckedChange = viewModel::setShowFiat,
                colors = SwitchDefaults.colors(checkedTrackColor = PzColors.accent),
            )
        }

        Text(
            "Rate source",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = PzColors.text,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppearanceChoice(
                text = "Auto",
                selected = state.rateSource == "auto",
                modifier = Modifier.weight(1f),
            ) { viewModel.setRateSource("auto") }
            AppearanceChoice(
                text = "Manual",
                selected = state.rateSource == "manual",
                modifier = Modifier.weight(1f),
            ) { viewModel.setRateSource("manual") }
        }

        if (state.rateSource == "manual") {
            PzField(
                value = state.manualRateInput,
                onValueChange = viewModel::setManualRate,
                label = "Manual rate — 1 BTC in ${state.priceCurrency}",
            )
        }

        PzKeyValueRow(
            label = if (state.rateSource == "manual") "Manual rate" else "Cached rate",
            value = if (effectiveRate > 0.0) {
                "1 BTC = ${formatAmount(effectiveRate, state.priceCurrency)}"
            } else {
                "Not fetched"
            },
            valueColor = if (effectiveRate > 0.0) PzColors.text else PzColors.muted,
        )
        if (quote != null && state.rateSource == "auto") {
            Text(
                "Updated ${formatDateTime(quote.updatedAtMs)} · USD ${formatAmount(quote.btcUsd)}",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }

        PzDivider()
        Text(
            "Manual conversion",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = PzColors.text,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PzField(
                value = state.satsInput,
                onValueChange = viewModel::setSatsInput,
                label = "sats",
                modifier = Modifier.weight(1f),
            )
            PzSecondaryButton(
                text = "→ fiat",
                onClick = viewModel::convertSats,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PzField(
                value = state.fiatInput,
                onValueChange = viewModel::setFiatInput,
                label = state.priceCurrency,
                modifier = Modifier.weight(1f),
            )
            PzSecondaryButton(
                text = "→ sats",
                onClick = viewModel::convertFiat,
                modifier = Modifier.weight(1f),
            )
        }
        if (state.conversionResult.isNotBlank()) {
            Text(
                state.conversionResult,
                style = MaterialTheme.typography.bodyMedium,
                color = PzColors.accent,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (state.quotes.isEmpty()) {
            Text(
                "No cached quotes yet. Refresh while using automatic rates.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        } else {
            state.quotes.forEach { cached ->
                PzKeyValueRow(
                    label = cached.currency,
                    value = "1 BTC = ${formatAmount(cached.btcRate)}",
                )
            }
        }
    }
}

@Composable
private fun SyncSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    PzCard {
        PzSectionTitle(
            title = "Sync",
            eyebrow = "Nostr",
            subtitle = "Outbox, pull and recovery controls",
            actionLabel = "Refresh",
            onAction = viewModel::refreshSyncStatus,
        )
        PzKeyValueRow("Status", state.syncStatus.status)
        PzKeyValueRow("Online", if (state.syncStatus.online) "Yes" else "No")
        PzKeyValueRow("Authenticated", if (state.syncStatus.authenticated) "Yes" else "No")
        PzKeyValueRow("Pending", state.syncStatus.pending.toString())
        PzKeyValueRow("Last synced", formatDateTime(state.syncStatus.lastSyncedAt))
        if (state.syncStatus.error.isNotBlank()) {
            Text(
                state.syncStatus.error,
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.expense,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
            PzPrimaryButton(
                text = "Flush",
                onClick = viewModel::flush,
                modifier = Modifier.weight(1f),
            )
            PzSecondaryButton(
                text = "Pull",
                onClick = viewModel::pull,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
            PzSecondaryButton(
                text = "Pull zaps",
                onClick = viewModel::pullZaps,
                modifier = Modifier.weight(1f),
            )
            PzSecondaryButton(
                text = "Retry now",
                onClick = viewModel::retryNow,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoriesSection(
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
private fun CategoryEditorSheet(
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
private fun AccountsSection(state: SettingsUiState, viewModel: SettingsViewModel) {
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
private fun AssetsSection(state: SettingsUiState, viewModel: SettingsViewModel) {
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
private fun AccountEditorSheet(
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
private fun AssetEditorSheet(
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
private fun BackupSection(state: SettingsUiState, viewModel: SettingsViewModel) {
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

@Composable
private fun AppearanceChoice(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) PzColors.accent.copy(alpha = 0.14f) else PzColors.surface2)
            .border(
                width = 1.dp,
                color = if (selected) PzColors.accent.copy(alpha = 0.45f) else PzColors.borderSoft,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) PzColors.accent else PzColors.text2,
        )
    }
}

private fun shortKey(value: String): String {
    if (value.length <= 20) return value
    return "${value.take(10)}…${value.takeLast(6)}"
}
