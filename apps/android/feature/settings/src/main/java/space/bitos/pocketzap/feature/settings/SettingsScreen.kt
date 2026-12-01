package space.bitos.pocketzap.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.ui.LocalPocketZapThemeController
import space.bitos.pocketzap.core.ui.PzAccentPreset
import space.bitos.pocketzap.core.ui.PzAccents
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzFontStyle
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzTextSize
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDateTime

private enum class SettingsPage(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    Appearance("appearance", "Appearance", "Theme, accent, font and density", Icons.Filled.Palette),
    Identity("identity", "Identity & security", "Account, keys and sign-in", Icons.Filled.Person),
    Relays("relays", "Relays", "Nostr connections and health", Icons.Filled.Wifi),
    Price("price", "BTC price", "Quotes and fiat conversion", Icons.Filled.AttachMoney),
    Sync("sync", "Sync", "Nostr sync state and recovery", Icons.Filled.Sync),
    Categories("categories", "Categories", "Income and expense labels", Icons.Filled.Category),
    Backup("backup", "Encrypted backup", "Export and restore your data", Icons.Filled.Backup),
}

@Composable
fun SettingsScreen(
    onLoggedOut: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(),
) {
    val state = viewModel.state
    val clipboard = LocalClipboardManager.current
    var pageKey by rememberSaveable { mutableStateOf<String?>(null) }
    var nsecInput by remember { mutableStateOf("") }
    var relayInput by remember { mutableStateOf("") }
    var confirmCategoryId by remember { mutableStateOf<String?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }
    val page = SettingsPage.entries.firstOrNull { it.key == pageKey }

    BackHandler(enabled = page != null) { pageKey = null }

    LaunchedEffect(state.loggedOut) {
        if (state.loggedOut) {
            viewModel.consumeLogout()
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
            onOpen = { pageKey = it.key },
        )
    } else {
        SettingsDetail(
            page = page,
            state = state,
            onBack = { pageKey = null },
            appearance = { AppearanceSection() },
            identity = {
                IdentitySection(
                    state = state,
                    viewModel = viewModel,
                    clipboard = clipboard,
                    nsecInput = nsecInput,
                    onNsecInput = { nsecInput = it },
                    onRequestLogout = { confirmLogout = true },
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
                    viewModel = viewModel,
                    onDelete = { confirmCategoryId = it },
                )
            },
            backup = { BackupSection(state = state, viewModel = viewModel) },
        )
    }

    confirmLogout.takeIf { it }?.let {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log out?") },
            text = {
                Text(
                    "Your local ledger stays on this device. You can sign in again with your nsec.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    viewModel.logout()
                }) {
                    Text("Log out", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Cancel") }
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
                    Text(nsec, style = MaterialTheme.typography.bodyMedium, color = PzColors.text)
                }
            },
            confirmButton = {
                TextButton(onClick = { clipboard.setText(AnnotatedString(nsec)) }) {
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissGeneratedNsec) { Text("I saved it") }
            },
        )
    }
}

@Composable
private fun SettingsHome(
    state: SettingsUiState,
    onOpen: (SettingsPage) -> Unit,
) {
    val identity = state.authInfo.npub ?: state.authInfo.owner
    val initial = identity.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
    val themeState = LocalPocketZapThemeController.current?.state

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PocketZapSpacing.base.dp,
            end = PocketZapSpacing.base.dp,
            top = PocketZapSpacing.lg.dp,
            bottom = PocketZapSpacing.xxl.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
    ) {
        item {
            Column {
                Text(
                    "Settings",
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
        }

        item {
            PzCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(SettingsPage.Identity) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(PzColors.accent.copy(alpha = 0.14f))
                            .border(1.dp, PzColors.accent.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            initial,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.accent,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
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
                            .padding(horizontal = 8.dp, vertical = 4.dp),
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

        if (state.loading) {
            item { PzLoading() }
        }

        item {
            SettingsGroup("Preferences") {
                SettingsRow(
                    icon = SettingsPage.Appearance.icon,
                    title = SettingsPage.Appearance.title,
                    subtitle = themeState?.let { "Theme: ${it.mode.label} · ${it.accentHex}" }
                        ?: "Theme, accent, font and density",
                    onClick = { onOpen(SettingsPage.Appearance) },
                )
                PzDivider()
                SettingsRow(
                    icon = SettingsPage.Identity.icon,
                    title = SettingsPage.Identity.title,
                    subtitle = if (state.authInfo.authenticated) {
                        "Signed in · key ${if (state.storedKeyAvailable) "stored" else "not stored"}"
                    } else {
                        "Import or generate an identity"
                    },
                    onClick = { onOpen(SettingsPage.Identity) },
                )
            }
        }

        item {
            SettingsGroup("Network") {
                SettingsRow(
                    icon = SettingsPage.Relays.icon,
                    title = SettingsPage.Relays.title,
                    subtitle = "${state.relays.size} relay${if (state.relays.size == 1) "" else "s"}",
                    onClick = { onOpen(SettingsPage.Relays) },
                )
                PzDivider()
                SettingsRow(
                    icon = SettingsPage.Price.icon,
                    title = SettingsPage.Price.title,
                    subtitle = "${state.priceCurrency} · ${state.quotes.size} cached quote${if (state.quotes.size == 1) "" else "s"}",
                    onClick = { onOpen(SettingsPage.Price) },
                )
                PzDivider()
                SettingsRow(
                    icon = SettingsPage.Sync.icon,
                    title = SettingsPage.Sync.title,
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
            SettingsGroup("Data") {
                SettingsRow(
                    icon = SettingsPage.Categories.icon,
                    title = SettingsPage.Categories.title,
                    subtitle = "${state.categories.size} labels",
                    onClick = { onOpen(SettingsPage.Categories) },
                )
                PzDivider()
                SettingsRow(
                    icon = SettingsPage.Backup.icon,
                    title = SettingsPage.Backup.title,
                    subtitle = "NIP-04 encrypted export and restore",
                    onClick = { onOpen(SettingsPage.Backup) },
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
    identity: @Composable () -> Unit,
    relays: @Composable () -> Unit,
    price: @Composable () -> Unit,
    sync: @Composable () -> Unit,
    categories: @Composable () -> Unit,
    backup: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                    page.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Text(
                    page.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = PocketZapSpacing.base.dp,
                end = PocketZapSpacing.base.dp,
                top = PocketZapSpacing.xs.dp,
                bottom = PocketZapSpacing.xxl.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            item { SettingsStatus(state) }
            item {
                when (page) {
                    SettingsPage.Appearance -> appearance()
                    SettingsPage.Identity -> identity()
                    SettingsPage.Relays -> relays()
                    SettingsPage.Price -> price()
                    SettingsPage.Sync -> sync()
                    SettingsPage.Categories -> categories()
                    SettingsPage.Backup -> backup()
                }
            }
        }
    }
}

@Composable
private fun SettingsStatus(state: SettingsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = PzColors.text2,
            modifier = Modifier.padding(start = 4.dp),
        )
        PzCard { content() }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PzColors.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = PzColors.accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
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
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun AppearanceSection() {
    val controller = LocalPocketZapThemeController.current ?: return
    val state = controller.state
    var accentInput by remember(state.accentHex) { mutableStateOf(state.accentHex) }

    Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.base.dp)) {
        SettingsGroup("Theme Mode") {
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

        SettingsGroup("Theme Color") {
            Column(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "Used for buttons, selected tabs, switches, and highlights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PzAccents.presets.chunked(5).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            repeat(5) { index ->
                                val preset = row.getOrNull(index)
                                if (preset == null) {
                                    Spacer(Modifier.weight(1f).aspectRatio(1f))
                                } else {
                                    AccentSwatch(
                                        preset = preset,
                                        selected = state.accentHex.equals(preset.hex, ignoreCase = true),
                                        modifier = Modifier.weight(1f).aspectRatio(1f),
                                        onClick = { controller.setAccent(preset.hex) },
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PzField(
                        value = accentInput,
                        onValueChange = { accentInput = it },
                        label = "Custom color (#RRGGBB)",
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { controller.setAccent(accentInput) }) {
                        Text("Apply", color = PzColors.accent)
                    }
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
                                .padding(horizontal = 10.dp, vertical = 7.dp),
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
                modifier = Modifier.padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconChip(Icons.Filled.TextFormat)
                    Spacer(Modifier.width(12.dp))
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
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(icon)
        Spacer(Modifier.width(12.dp))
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
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(icon)
        Spacer(Modifier.width(12.dp))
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
        Spacer(Modifier.width(8.dp))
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = runCatching {
        Color(android.graphics.Color.parseColor(preset.hex))
    }.getOrDefault(PzColors.accent)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Color.White else PzColors.borderSoft,
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun IdentitySection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    clipboard: ClipboardManager,
    nsecInput: String,
    onNsecInput: (String) -> Unit,
    onRequestLogout: () -> Unit,
) {
    PzCard {
        PzSectionTitle(
            title = "Identity",
            eyebrow = "Account",
            subtitle = "Nostr keys and sign-in state",
        )
        IdentityKeyRow("Owner", state.authInfo.owner, clipboard)
        PzKeyValueRow(
            "Authenticated",
            if (state.authInfo.authenticated) "Yes" else "No (guest)",
            valueColor = if (state.authInfo.authenticated) PzColors.income else PzColors.zap,
        )
        state.authInfo.npub?.let { IdentityKeyRow("npub", it, clipboard) }
        state.authInfo.pubkey?.let { IdentityKeyRow("pubkey", it, clipboard) }
        PzKeyValueRow(
            "Stored nsec",
            if (state.storedKeyAvailable) "Stored securely" else "Not stored",
        )
        Text(
            "Public keys are shortened for readability. Tap the copy icon to copy the full value.",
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
        } else {
            PzSecondaryButton(text = "Log out", onClick = onRequestLogout)
        }
    }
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
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
    PzCard {
        PzSectionTitle(
            title = "BTC price",
            eyebrow = "Market",
            subtitle = "Cached fiat quotes for SATS conversion",
        )
        PzField(
            value = state.priceCurrency,
            onValueChange = viewModel::setPriceCurrency,
            label = "Fiat currency (USD, THB, LAK…)",
        )
        PzPrimaryButton(text = "Refresh BTC price", onClick = viewModel::refreshPrice)
        if (state.quotes.isEmpty()) {
            Text(
                "No cached quotes yet.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
        }
        state.quotes.forEach { quote ->
            PzKeyValueRow(
                label = quote.currency,
                value = "1 BTC = ${formatAmount(quote.btcRate)}",
            )
            Text(
                "Updated ${formatDateTime(quote.updatedAtMs)} · USD ${formatAmount(quote.btcUsd)}",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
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

@Composable
private fun CategoriesSection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onDelete: (String) -> Unit,
) {
    PzCard {
        PzSectionTitle(
            title = "Categories",
            eyebrow = "Labels",
            subtitle = "Built-ins are read-only; custom labels sync",
            actionLabel = "Refresh",
            onAction = viewModel::refreshCategories,
        )
        state.categories.sortedBy { it.name }.forEach { category ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(category.icon)
                Text(
                    category.name,
                    modifier = Modifier.weight(1f),
                    color = PzColors.text,
                )
                Text(
                    category.type.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
                if (category.isCustom) {
                    IconButton(onClick = { onDelete(category.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete category")
                    }
                } else {
                    Text(
                        "built-in",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
            }
            PzDivider()
        }
        PzField(
            value = state.newCategoryIcon,
            onValueChange = viewModel::setNewCategoryIcon,
            label = "Icon",
        )
        PzField(
            value = state.newCategoryName,
            onValueChange = viewModel::setNewCategoryName,
            label = "Category name",
        )
        PzField(
            value = state.newCategoryColor,
            onValueChange = viewModel::setNewCategoryColor,
            label = "Color",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
            listOf("expense", "income", "both").forEach { option ->
                PzSecondaryButton(
                    text = if (state.newCategoryType == option) "• $option" else option,
                    onClick = { viewModel.setNewCategoryType(option) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        PzPrimaryButton(
            text = "Add category",
            onClick = viewModel::addCategory,
            enabled = state.newCategoryName.isNotBlank(),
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
