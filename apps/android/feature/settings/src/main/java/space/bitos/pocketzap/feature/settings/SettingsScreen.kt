package space.bitos.pocketzap.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.LocalPocketZapThemeController
import space.bitos.pocketzap.core.ui.PzAccents
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzFontStyle
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDateTime

@Composable
fun SettingsScreen(
    onLoggedOut: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(),
) {
    val state = viewModel.state
    val clipboard = LocalClipboardManager.current
    var nsecInput by remember { mutableStateOf("") }
    var confirmCategoryId by remember { mutableStateOf<String?>(null) }
    var relayInput by remember { mutableStateOf("") }

    LaunchedEffect(state.loggedOut) {
        if (state.loggedOut) {
            viewModel.consumeLogout()
            onLoggedOut()
        }
    }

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
                    "Identity, appearance, relays, price and sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
            }
        }

        item { AppearanceCard() }

        if (!state.coreAvailable) {
            item {
                PzBanner(
                    message = "Rust core not bundled. Settings actions will report an error until " +
                        "libpocketzap_ffi.so is packaged.",
                )
            }
        }
        if (!state.encryptedStorageAvailable) {
            item {
                PzBanner(
                    message = "Encrypted Keystore storage is unavailable on this device. The nsec " +
                        "is kept in process memory only and will not persist across restarts.",
                    isError = true,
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
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.income,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearMessage) {
                            Text("Dismiss", color = PzColors.accent)
                        }
                    }
                }
            }
        }

        if (state.loading) {
            item { PzLoading() }
        }

        item {
            PzCard {
                PzSectionTitle("Identity")
                PzKeyValueRow("Owner", state.authInfo.owner)
                PzKeyValueRow(
                    "Authenticated",
                    if (state.authInfo.authenticated) "Yes" else "No (guest)",
                    valueColor = if (state.authInfo.authenticated) PzColors.income else PzColors.zap,
                )
                state.authInfo.npub?.let { PzKeyValueRow("npub", it) }
                state.authInfo.pubkey?.let { PzKeyValueRow("pubkey", it) }
                PzKeyValueRow(
                    "Stored nsec",
                    if (state.storedKeyAvailable) "Present" else "None",
                )
                if (!state.authInfo.authenticated) {
                    PzField(
                        value = nsecInput,
                        onValueChange = { nsecInput = it },
                        label = "Import nsec",
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                        PzPrimaryButton(
                            text = "Import",
                            onClick = {
                                viewModel.importNsec(nsecInput)
                                nsecInput = ""
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PzSecondaryButton(
                            text = "Generate",
                            onClick = viewModel::generateAccount,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    PzSecondaryButton(text = "Log out", onClick = viewModel::logout)
                }
            }
        }

        item {
            PzCard {
                PzSectionTitle("Relays", actionLabel = "Probe", onAction = viewModel::probeRelays)
                if (state.relays.isEmpty()) {
                    Text(
                        "No relays configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                state.relays.forEach { relay ->
                    val status = state.relayStatuses.firstOrNull { it.url == relay }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(relay, style = MaterialTheme.typography.bodySmall, color = PzColors.text)
                            if (status != null) {
                                Text(
                                    if (status.connected) "Connected" else status.error.ifBlank { "Offline" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status.connected) PzColors.income else PzColors.expense,
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.removeRelay(relay) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove relay", tint = PzColors.expense)
                        }
                    }
                }
                PzDivider()
                PzField(relayInput, { relayInput = it }, "Add relay (wss://...)")
                PzPrimaryButton(
                    text = "Add relay",
                    onClick = {
                        viewModel.addRelay(relayInput)
                        relayInput = ""
                    },
                )
            }
        }

        item {
            PzCard {
                PzSectionTitle("BTC price")
                PzField(
                    value = state.priceCurrency,
                    onValueChange = viewModel::setPriceCurrency,
                    label = "Currency",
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

        item {
            PzCard {
                PzSectionTitle("Sync", actionLabel = "Refresh", onAction = viewModel::refreshSyncStatus)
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

        item {
            PzCard {
                PzSectionTitle(
                    "Encrypted backup",
                    actionLabel = "Export",
                    onAction = viewModel::exportBackup,
                )
                Text(
                    "Exports every owned record as a NIP-04 document encrypted to your Nostr key. " +
                        "Paste a backup document below to restore it.",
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

        item {
            PzCard {
                PzSectionTitle(
                    "Categories",
                    actionLabel = "Refresh",
                    onAction = viewModel::refreshCategories,
                )
                Text(
                    "Built-in categories are read-only. Custom categories sync with your account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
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
                            IconButton(onClick = { confirmCategoryId = category.id }) {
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
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(nsec))
                }) { Text("Copy") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissGeneratedNsec) { Text("I saved it") }
            },
        )
    }
}


@Composable
private fun AppearanceCard() {
    val controller = LocalPocketZapThemeController.current ?: return
    val state = controller.state
    var accentInput by remember(state.accentHex) { mutableStateOf(state.accentHex) }

    PzCard {
        PzSectionTitle(
            title = "Appearance",
            eyebrow = "Display",
            subtitle = "Theme, accent, font and density",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PzThemeMode.entries.forEach { mode ->
                AppearanceChoice(
                    text = mode.label,
                    selected = state.mode == mode,
                    modifier = Modifier.weight(1f),
                ) { controller.setMode(mode) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Accent",
                style = MaterialTheme.typography.labelMedium,
                color = PzColors.muted,
            )
            Spacer(Modifier.weight(1f))
            Text(
                state.accentHex,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.accent,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            PzAccents.presets.forEach { preset ->
                val color = runCatching {
                    Color(android.graphics.Color.parseColor(preset.hex))
                }.getOrDefault(PzColors.accent)
                val selected = state.accentHex.equals(preset.hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) PzColors.text else Color.White.copy(alpha = 0.22f),
                            shape = CircleShape,
                        )
                        .clickable { controller.setAccent(preset.hex) },
                )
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
                label = "Custom accent (#RRGGBB)",
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { controller.setAccent(accentInput) }) {
                Text("Apply", color = PzColors.accent)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PzFontStyle.entries.forEach { font ->
                AppearanceChoice(
                    text = font.label,
                    selected = state.font == font,
                    modifier = Modifier.weight(1f),
                ) { controller.setFont(font) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Compact mode",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PzColors.text,
                )
                Text(
                    "Tighter cards, rows and spacing",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
            }
            Switch(
                checked = state.compact,
                onCheckedChange = controller::setCompact,
                colors = SwitchDefaults.colors(checkedTrackColor = PzColors.accent),
            )
        }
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
