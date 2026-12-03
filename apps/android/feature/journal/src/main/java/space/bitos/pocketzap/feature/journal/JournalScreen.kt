package space.bitos.pocketzap.feature.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.JournalEntry
import space.bitos.pocketzap.core.rustbridge.JournalMoods
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.formatJournalDate
import space.bitos.pocketzap.core.ui.journalMoodEmoji
import space.bitos.pocketzap.core.ui.journalMoodLabel

@Composable
fun JournalScreen(
    openCreate: Boolean = false,
    initialMood: String = "",
    onConsumed: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    viewModel: JournalViewModel = viewModel(),
) {
    val state = viewModel.state
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<JournalEntry?>(null) }
    var pendingMood by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<JournalEntry?>(null) }
    val visible = viewModel.visibleEntries()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(openCreate) {
        if (openCreate) {
            editing = null
            pendingMood = initialMood
            showEditor = true
            onConsumed()
        }
    }

    Scaffold(
        containerColor = PzColors.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = PocketZapSpacing.lg.dp,
                end = PocketZapSpacing.lg.dp,
                top = PocketZapSpacing.lg.dp,
                bottom = PocketZapSpacing.xxl.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                    ) {
                        Text(
                            "Journal",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.text,
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PzColors.accent.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Filled.VisibilityOff,
                                contentDescription = null,
                                tint = PzColors.accent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                if (state.authenticated) "Private" else "Local",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PzColors.accent,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PzAssistantButton(onClick = onOpenAssistant)
                        TextButton(onClick = {
                            editing = null
                            pendingMood = ""
                            showEditor = true
                        }) {
                            Text("New entry", color = PzColors.accent)
                        }
                    }
                }
            }

            if (!state.coreAvailable) {
                item {
                    PzBanner(
                        message = "Rust core not bundled. Journal entries are unavailable until " +
                            "libpocketzap_ffi.so is packaged.",
                    )
                }
            }
            state.error?.let { message ->
                item { PzBanner(message = message, isError = true) }
            }
            item {
                PzField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    label = "Search entries, titles and tags",
                )
            }

            if (state.tags.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = state.filterTag == null,
                            onClick = { viewModel.setFilterTag(null) },
                            label = { Text("All tags") },
                        )
                        state.tags.entries.sortedByDescending { it.value }.forEach { (tag, count) ->
                            FilterChip(
                                selected = state.filterTag == tag,
                                onClick = { viewModel.setFilterTag(tag) },
                                label = { Text("#$tag ($count)") },
                            )
                        }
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
                            title = "No journal entries",
                            subtitle = "Tap New entry or the center + button to write your first private note.",
                        )
                    }
                }
            } else {
                items(visible, key = { it.id }) { entry ->
                    JournalEntryCard(
                        entry = entry,
                        onEdit = {
                            editing = entry
                            pendingMood = ""
                            showEditor = true
                        },
                        onDelete = { pendingDelete = entry },
                    )
                }
            }
        }
    }

    if (showEditor) {
        JournalEditorSheet(
            initial = editing,
            initialMood = if (editing == null) pendingMood else "",
            onDismiss = {
                showEditor = false
                editing = null
                pendingMood = ""
            },
            onSave = { entry ->
                viewModel.saveEntry(entry)
                showEditor = false
                editing = null
                pendingMood = ""
            },
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete journal entry?") },
            text = { Text("This cannot be undone locally.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteEntry(entry.id)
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
private fun JournalEntryCard(
    entry: JournalEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val tags = entry.tags.ifEmpty { listOf(entry.tag).filter { it.isNotBlank() } }
    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.title.ifBlank { "Untitled entry" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text,
                )
                Text(
                    formatJournalDate(entry.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                )
            }
            entry.mood?.let { mood ->
                Text(
                    "${journalMoodEmoji(mood)} ${journalMoodLabel(mood)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = PzColors.zap,
                )
            }
        }
        Text(entry.text, style = MaterialTheme.typography.bodyMedium, color = PzColors.text2)
        if (tags.isNotEmpty()) {
            Text(
                tags.joinToString("  ") { "#$it" },
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.accent,
            )
        }
        PzDivider()
        Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
            TextButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = null, tint = PzColors.accent)
                Text(" Edit", color = PzColors.accent)
            }
            TextButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = PzColors.expense)
                Text(" Delete", color = PzColors.expense)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalEditorSheet(
    initial: JournalEntry?,
    initialMood: String,
    onDismiss: () -> Unit,
    onSave: (JournalEntry) -> Unit,
) {
    var text by remember(initial?.id) { mutableStateOf(initial?.text ?: "") }
    var tagsText by remember(initial?.id) {
        mutableStateOf(initial?.tags?.joinToString(", ") ?: initial?.tag.orEmpty())
    }
    var mood by remember(initial?.id, initialMood) {
        mutableStateOf(initial?.mood ?: initialMood)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canSave = text.isNotBlank() || initial?.title?.isNotBlank() == true

    fun save() {
        val tags = tagsText.split(",")
            .map { it.trim().removePrefix("#").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val now = System.currentTimeMillis()
        val trimmedText = text.trim()
        val entryTitle = journalTitleFromText(trimmedText)
            .ifBlank { initial?.title?.trim().orEmpty() }
            .ifBlank { "Journal entry" }
        onSave(
            JournalEntry(
                id = initial?.id ?: newRecordId("journal"),
                owner = initial?.owner ?: "",
                title = entryTitle,
                text = trimmedText,
                tag = tags.firstOrNull() ?: "personal",
                tags = tags,
                mood = mood.takeIf { it.isNotBlank() },
                linkedTransaction = initial?.linkedTransaction,
                eventId = initial?.eventId,
                createdAt = initial?.createdAt?.takeIf { it > 0 } ?: (now / 1000),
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
                        if (initial == null) "New journal entry" else "Edit journal entry",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        "Private by default. Encrypted when synced.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = PzColors.text2)
                }
            }

            JournalMoodPicker(selected = mood, onSelect = { mood = it })
            PzField(
                value = text,
                onValueChange = { text = it },
                label = "Text",
                singleLine = false,
                minLines = 5,
            )
            Text(
                "The first line becomes the entry title.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
            PzField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = "Tags (comma separated)",
            )
            if (initial != null) {
                Text(
                    "Linked transaction: ${initial.linkedTransaction ?: "none"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )
            }
            if (!canSave) {
                Text(
                    "Add some text to save.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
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
}

private fun journalTitleFromText(text: String): String =
    text.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?.take(60)
        .orEmpty()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalMoodPicker(selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
        Text(
            "MOOD",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            color = PzColors.accent,
        )
        Text(
            "How are you feeling? Tap the same emoji again to clear it.",
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.muted,
        )
        val moods = if (selected.isNotBlank() && selected !in JournalMoods.all) {
            JournalMoods.all + selected
        } else {
            JournalMoods.all
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
        ) {
            moods.forEach { mood ->
                FilterChip(
                    selected = selected == mood,
                    onClick = { onSelect(if (selected == mood) "" else mood) },
                    label = {
                        Text(
                            "${journalMoodEmoji(mood)} ${journalMoodLabel(mood)}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = PzColors.surface2,
                        labelColor = PzColors.text2,
                        selectedContainerColor = PzColors.accent.copy(alpha = 0.18f),
                        selectedLabelColor = PzColors.accent,
                    ),
                )
            }
        }
    }
}
