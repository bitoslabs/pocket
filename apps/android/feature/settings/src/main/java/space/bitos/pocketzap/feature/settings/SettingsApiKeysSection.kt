package space.bitos.pocketzap.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import space.bitos.pocketzap.core.ai.AiApiKey
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzConfirmDialog
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.formatDateTime
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing

@Composable
internal fun ApiKeysSection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    clipboard: ClipboardManager,
) {
    var showCreate by remember { mutableStateOf(false) }
    var pendingRevoke by remember { mutableStateOf<AiApiKey?>(null) }

    LaunchedEffect(state.authInfo.authenticated) {
        if (state.authInfo.authenticated) viewModel.loadApiKeys()
    }

    if (!state.authInfo.authenticated) {
        PzCard {
            PzSectionTitle(
                title = "API keys",
                eyebrow = "Developer",
                subtitle = "Sign in with your Nostr identity to create personal CLI keys.",
            )
        }
        return
    }

    PzCard {
        PzSectionTitle(
            title = "API keys",
            eyebrow = "Developer",
            subtitle = "Personal keys for ZCode, Pi and other OpenAI-compatible CLIs",
            actionLabel = "Create",
            onAction = { showCreate = true },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PzColors.surface2, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "OpenAI-compatible base URL",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectionContainer(Modifier.weight(1f)) {
                    Text(
                        viewModel.apiKeyBaseUrl,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = PzColors.text,
                    )
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(viewModel.apiKeyBaseUrl))
                        viewModel.showMessage("Base URL copied")
                    },
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "Copy base URL",
                        tint = PzColors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                "Keys only work with AI endpoints; they cannot manage apps, keys, or billing.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }

        Spacer(Modifier.height(PocketZapSpacing.sm.dp))

        when {
            state.apiKeysLoading -> CenteredNote("Loading keys…")
            state.apiKeyError != null -> Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    state.apiKeyError,
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
                PzSecondaryButton("Retry", onClick = viewModel::loadApiKeys)
            }
            state.apiKeys.isEmpty() -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = PocketZapSpacing.lg.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Key,
                    contentDescription = null,
                    tint = PzColors.muted,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    "No API keys yet",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text,
                )
                Text(
                    "Create one, then paste it into your CLI's provider settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
            }
            else -> state.apiKeys.forEachIndexed { index, key ->
                ApiKeyRow(
                    key = key,
                    onRevoke = { pendingRevoke = key },
                )
                if (index != state.apiKeys.lastIndex) PzDivider()
            }
        }
    }

    if (showCreate) {
        CreateApiKeyDialog(
            apps = state.apiKeyApps,
            onDismiss = { showCreate = false },
            onCreate = { name, appId, expiresInDays ->
                viewModel.createApiKey(name, appId, expiresInDays)
                showCreate = false
            },
        )
    }

    state.createdApiKey?.let { created ->
        AlertDialog(
            onDismissRequest = viewModel::clearCreatedApiKey,
            shape = RoundedCornerShape(22.dp),
            containerColor = PzColors.surface,
            title = {
                Text(
                    "Copy your API key",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "This is the only time the full key is shown. Copy it now; if you lose it, revoke the key and create a new one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                    SelectionContainer {
                        Text(
                            created,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = PzColors.text,
                        )
                    }
                    Text(
                        "Base URL",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                    SelectionContainer {
                        Text(
                            viewModel.apiKeyBaseUrl,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = PzColors.text,
                        )
                    }
                    Text(
                        "In ZCode, Pi or any OpenAI-compatible tool, set the base URL above and use this key as the API key.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(created))
                        viewModel.showMessage("API key copied")
                        viewModel.clearCreatedApiKey()
                    },
                ) { Text("Copy key") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::clearCreatedApiKey) { Text("Done") }
            },
        )
    }

    pendingRevoke?.let { key ->
        PzConfirmDialog(
            title = "Revoke API key?",
            message = "“${key.name}” will stop working immediately. Any CLI using it must be given a new key.",
            confirmLabel = "Revoke",
            destructive = true,
            onConfirm = {
                viewModel.revokeApiKey(key.id)
                pendingRevoke = null
            },
            onDismiss = { pendingRevoke = null },
        )
    }
}

@Composable
private fun ApiKeyRow(key: AiApiKey, onRevoke: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = PocketZapSpacing.sm.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                key.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                "${key.appName} · ${key.prefix}…",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
            Text(
                buildString {
                    append("Last used: ")
                    append(key.lastUsedAt?.let(::formatIso) ?: "Never")
                    append(" · ")
                    append(key.expiresAt?.let { "Expires ${formatIso(it)}" } ?: "No expiry")
                },
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        IconButton(onClick = onRevoke) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "Revoke ${key.name}",
                tint = PzColors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CreateApiKeyDialog(
    apps: List<space.bitos.pocketzap.core.ai.AiApiKeyApp>,
    onDismiss: () -> Unit,
    onCreate: (name: String, appId: String, expiresInDays: Int?) -> Unit,
) {
    val appChoices = apps.ifEmpty {
        listOf(space.bitos.pocketzap.core.ai.AiApiKeyApp(id = "cli", name = "Bitdigo CLI"))
    }
    var name by remember { mutableStateOf("") }
    var appId by remember { mutableStateOf(appChoices.first().id) }
    var expiresInDays by remember { mutableStateOf<Int?>(90) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = PzColors.surface,
        title = {
            Text(
                "Create API key",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PzField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Name",
                )
                Text(
                    "App",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    appChoices.forEach { app ->
                        PzFilterChip(
                            selected = app.id == appId,
                            label = app.name,
                            onClick = { appId = app.id },
                        )
                    }
                }
                Text(
                    "The app controls the system prompt, rate limits, and allowed models.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
                Text(
                    "Expires",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30 to "30d", 90 to "90d", 365 to "1y", null to "Never").forEach { (days, label) ->
                        PzFilterChip(
                            selected = expiresInDays == days,
                            label = label,
                            onClick = { expiresInDays = days },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = { onCreate(name.trim(), appId, expiresInDays) },
            ) { Text("Create key") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun CenteredNote(text: String) {
    Text(
        text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = PocketZapSpacing.lg.dp),
        style = MaterialTheme.typography.bodySmall,
        color = PzColors.muted,
    )
}

private fun formatIso(iso: String): String =
    runCatching { formatDateTime(Instant.parse(iso).toEpochMilli()) }.getOrDefault(iso.take(10))
