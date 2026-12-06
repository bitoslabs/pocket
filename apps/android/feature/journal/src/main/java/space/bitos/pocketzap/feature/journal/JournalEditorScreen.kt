package space.bitos.pocketzap.feature.journal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.JournalEntry
import space.bitos.pocketzap.core.rustbridge.JournalMoods
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzConfirmDialog
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.pzString
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzProfileHeaderButton
import space.bitos.pocketzap.core.ui.journalMoodEmoji
import space.bitos.pocketzap.core.ui.journalMoodLabel

private enum class EditorDrawer {
    None,
    Mood,
    Tags,
    Templates,
    Transaction,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JournalFullScreenEditor(
    initial: JournalEntry?,
    initialMood: String,
    initialDateMs: Long? = null,
    recentTransactions: List<Transaction> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (JournalEntry) -> Unit,
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title ?: "") }
    var text by remember(initial?.id) { mutableStateOf(initial?.text ?: "") }
    var selectedTags by remember(initial?.id) {
        val seed = initial?.tags?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(initial?.tag?.takeIf { it.isNotBlank() })
        mutableStateOf(seed.ifEmpty { listOf("personal") })
    }
    var customTagInput by remember { mutableStateOf("") }
    var mood by remember(initial?.id, initialMood) {
        mutableStateOf(initial?.mood ?: initialMood)
    }
    var linkedTxId by remember(initial?.id) {
        mutableStateOf(initial?.linkedTransaction)
    }
    var entryDateMs by remember(initial?.id, initialDateMs) {
        mutableLongStateOf(
            initial?.createdAt?.takeIf { it > 0 }?.times(1000L)
                ?: initialDateMs
                ?: System.currentTimeMillis(),
        )
    }
    var activeDrawer by remember { mutableStateOf(EditorDrawer.None) }
    var showDatePicker by remember { mutableStateOf(false) }

    val suggestedTags = remember { listOf("personal", "financial", "goals", "reflection", "idea") }
    val canSave = text.isNotBlank() || title.isNotBlank()
    val wordCount = remember(text) {
        text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    }
    val headerDate = remember(entryDateMs) {
        SimpleDateFormat("d MMMM yyyy", Locale.getDefault())
            .format(Date(entryDateMs))
            .uppercase(Locale.getDefault())
    }

    fun addCustomTag() {
        val cleaned = customTagInput.trim().removePrefix("#").lowercase()
        if (cleaned.isNotEmpty() && !selectedTags.contains(cleaned)) {
            selectedTags = selectedTags + cleaned
        }
        customTagInput = ""
    }

    fun save() {
        val now = System.currentTimeMillis()
        val trimmedText = text.trim()
        val entryTitle = title.trim()
            .ifBlank { journalTitleFromText(trimmedText) }
            .ifBlank { "Journal entry" }
        val normalizedTags = selectedTags.map { it.trim().removePrefix("#") }
            .filter { it.isNotEmpty() }
            .distinct()
            .ifEmpty { listOf("personal") }
        onSave(
            JournalEntry(
                id = initial?.id ?: newRecordId("journal"),
                owner = initial?.owner ?: "",
                title = entryTitle,
                text = trimmedText,
                tag = normalizedTags.first(),
                tags = normalizedTags,
                mood = mood.takeIf { it.isNotBlank() },
                linkedTransaction = linkedTxId,
                eventId = initial?.eventId,
                createdAt = entryDateMs / 1000L,
                updatedAt = now,
            ),
        )
    }

    BackHandler(onBack = onDismiss)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = PzColors.bg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            // Top Bar (Checkmark Save | Centered Date Picker | Close)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PzColors.surface)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = { save() }, enabled = canSave) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = pzString("composer.saveEntry"),
                        tint = if (canSave) PzColors.accent else PzColors.muted,
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PzColors.accent.copy(alpha = 0.12f))
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = headerDate,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                        color = PzColors.accent,
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "Change date",
                        tint = PzColors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close editor",
                        tint = PzColors.text2,
                    )
                }
            }
            HorizontalDivider(color = PzColors.borderSoft)

            // Active Metadata Strip (Mood, Linked Tx, Tags)
            val linkedTx = remember(linkedTxId, recentTransactions) {
                linkedTxId?.let { id -> recentTransactions.firstOrNull { it.id == id } }
            }
            if (mood.isNotBlank() || selectedTags.isNotEmpty() || linkedTx != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (mood.isNotBlank()) {
                        Text(
                            text = "${journalMoodEmoji(mood)} ${journalMoodLabel(mood)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PzColors.accent.copy(alpha = 0.14f))
                                .clickable {
                                    activeDrawer = if (activeDrawer == EditorDrawer.Mood) EditorDrawer.None else EditorDrawer.Mood
                                }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                    if (linkedTx != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PzColors.accent.copy(alpha = 0.14f))
                                .clickable { linkedTxId = null }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = PzColors.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = txSummaryLabel(linkedTx),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.accent,
                                maxLines = 1,
                            )
                        }
                    }
                    selectedTags.forEach { tag ->
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = PzColors.text2,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PzColors.surface2)
                                .border(1.dp, PzColors.borderSoft, RoundedCornerShape(50))
                                .clickable {
                                    activeDrawer = if (activeDrawer == EditorDrawer.Tags) EditorDrawer.None else EditorDrawer.Tags
                                }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            // Editorial Writing Canvas (Scrollable Title + Body)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    ),
                    cursorBrush = SolidColor(PzColors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    decorationBox = { inner ->
                        Box {
                            if (title.isEmpty()) {
                                Text(
                                    text = "Title",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PzColors.muted.copy(alpha = 0.55f),
                                )
                            }
                            inner()
                        }
                    },
                )

                HorizontalDivider(color = PzColors.borderSoft.copy(alpha = 0.5f))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxSize(),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = PzColors.text,
                            fontSize = 16.sp,
                            lineHeight = 26.sp,
                        ),
                        cursorBrush = SolidColor(PzColors.accent),
                    )

                    if (text.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Start writing or choose a",
                                style = MaterialTheme.typography.bodyLarge,
                                color = PzColors.muted,
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(PzColors.accent.copy(alpha = 0.14f))
                                    .border(1.dp, PzColors.accent.copy(alpha = 0.25f), RoundedCornerShape(50))
                                    .clickable {
                                        activeDrawer = if (activeDrawer == EditorDrawer.Templates) {
                                            EditorDrawer.None
                                        } else {
                                            EditorDrawer.Templates
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DashboardCustomize,
                                    contentDescription = null,
                                    tint = PzColors.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Template",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PzColors.accent,
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Inline Drawer (Mood / Tags / Templates / Transaction)
            AnimatedVisibility(visible = activeDrawer != EditorDrawer.None) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PzColors.surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (activeDrawer) {
                        EditorDrawer.None -> Unit
                        EditorDrawer.Mood -> {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                JournalMoods.all.forEach { item ->
                                    val active = mood == item
                                    FilterChip(
                                        selected = active,
                                        onClick = { mood = if (active) "" else item },
                                        label = { Text("${journalMoodEmoji(item)} ${journalMoodLabel(item)}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = PzColors.surface2,
                                            labelColor = PzColors.text,
                                            selectedContainerColor = PzColors.accent,
                                            selectedLabelColor = Color.White,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = active,
                                            borderColor = PzColors.borderSoft,
                                            selectedBorderColor = PzColors.accent,
                                        ),
                                    )
                                }
                            }
                        }
                        EditorDrawer.Tags -> {
                            val allTags = (suggestedTags + selectedTags).distinct().sorted()
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                allTags.forEach { tag ->
                                    val active = selectedTags.contains(tag)
                                    FilterChip(
                                        selected = active,
                                        onClick = {
                                            selectedTags = if (active) {
                                                selectedTags - tag
                                            } else {
                                                selectedTags + tag
                                            }
                                        },
                                        label = { Text("#$tag", fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = PzColors.surface2,
                                            labelColor = PzColors.text2,
                                            selectedContainerColor = PzColors.accent,
                                            selectedLabelColor = Color.White,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = active,
                                            borderColor = PzColors.borderSoft,
                                            selectedBorderColor = PzColors.accent,
                                        ),
                                    )
                                }
                            }
                            // Sleek pill custom tag input
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(PzColors.surface2)
                                    .border(
                                        1.dp,
                                        if (customTagInput.isNotBlank()) PzColors.accent.copy(alpha = 0.6f) else PzColors.borderSoft,
                                        RoundedCornerShape(22.dp),
                                    )
                                    .padding(start = 14.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "#",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PzColors.accent,
                                )
                                BasicTextField(
                                    value = customTagInput,
                                    onValueChange = { customTagInput = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = PzColors.text),
                                    cursorBrush = SolidColor(PzColors.accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { addCustomTag() }),
                                    decorationBox = { inner ->
                                        Box {
                                            if (customTagInput.isEmpty()) {
                                                Text(
                                                    text = "Add custom tag…",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = PzColors.muted,
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (customTagInput.isNotBlank()) PzColors.accent else PzColors.borderSoft,
                                        )
                                        .clickable(enabled = customTagInput.isNotBlank()) { addCustomTag() }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (customTagInput.isNotBlank()) Color.White else PzColors.muted,
                                    )
                                }
                            }
                        }
                        EditorDrawer.Templates -> {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                journalTemplates.forEach { tpl ->
                                    Column(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(PzColors.surface2)
                                            .border(1.dp, PzColors.borderSoft, RoundedCornerShape(14.dp))
                                            .clickable {
                                                text = if (text.isBlank()) tpl.body else "$text\n\n${tpl.body}"
                                                if (!selectedTags.contains(tpl.suggestedTag)) {
                                                    selectedTags = selectedTags + tpl.suggestedTag
                                                }
                                                activeDrawer = EditorDrawer.None
                                            }
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            tpl.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = PzColors.text,
                                            maxLines = 1,
                                        )
                                        Text(
                                            tpl.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PzColors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        EditorDrawer.Transaction -> {
                            if (recentTransactions.isEmpty()) {
                                Text(
                                    "No recent transactions to link yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PzColors.muted,
                                    modifier = Modifier.padding(6.dp),
                                )
                            } else {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    recentTransactions.take(15).forEach { tx ->
                                        val selected = linkedTxId == tx.id
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                linkedTxId = if (selected) null else tx.id
                                                if (!selected) activeDrawer = EditorDrawer.None
                                            },
                                            label = {
                                                Text(
                                                    "⚡ ${txSummaryLabel(tx)}",
                                                    maxLines = 1,
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = PzColors.surface2,
                                                labelColor = PzColors.text,
                                                selectedContainerColor = PzColors.accent,
                                                selectedLabelColor = Color.White,
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = PzColors.borderSoft,
                                                selectedBorderColor = PzColors.accent,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Keyboard Accessory Toolbar (Always pinned above keyboard)
            HorizontalDivider(color = PzColors.borderSoft)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PzColors.surface)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorToolbarIcon(
                    icon = Icons.Filled.DashboardCustomize,
                    description = "Templates",
                    active = activeDrawer == EditorDrawer.Templates,
                    onClick = {
                        activeDrawer = if (activeDrawer == EditorDrawer.Templates) EditorDrawer.None else EditorDrawer.Templates
                    },
                )
                EditorToolbarIcon(
                    icon = Icons.Filled.Mood,
                    description = "Mood",
                    active = activeDrawer == EditorDrawer.Mood || mood.isNotBlank(),
                    onClick = {
                        activeDrawer = if (activeDrawer == EditorDrawer.Mood) EditorDrawer.None else EditorDrawer.Mood
                    },
                )
                EditorToolbarIcon(
                    icon = Icons.Filled.LocalOffer,
                    description = "Tags",
                    active = activeDrawer == EditorDrawer.Tags,
                    onClick = {
                        activeDrawer = if (activeDrawer == EditorDrawer.Tags) EditorDrawer.None else EditorDrawer.Tags
                    },
                )
                EditorToolbarIcon(
                    icon = Icons.Filled.Bolt,
                    description = "Link transaction",
                    active = activeDrawer == EditorDrawer.Transaction || linkedTxId != null,
                    onClick = {
                        activeDrawer = if (activeDrawer == EditorDrawer.Transaction) EditorDrawer.None else EditorDrawer.Transaction
                    },
                )
                EditorToolbarIcon(
                    icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                    description = "Insert bullet",
                    active = false,
                    onClick = {
                        text += if (text.isEmpty() || text.endsWith("\n")) "• " else "\n• "
                    },
                )
                EditorToolbarIcon(
                    icon = Icons.Filled.Schedule,
                    description = "Insert timestamp",
                    active = false,
                    onClick = {
                        val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) + " — "
                        text += if (text.isEmpty() || text.endsWith("\n")) stamp else "\n$stamp"
                    },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${wordCount}w",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.muted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PzColors.surface2)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = entryDateMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { picked ->
                        val oldCal = Calendar.getInstance().apply { timeInMillis = entryDateMs }
                        val newCal = Calendar.getInstance().apply {
                            timeInMillis = picked
                            set(Calendar.HOUR_OF_DAY, oldCal.get(Calendar.HOUR_OF_DAY))
                            set(Calendar.MINUTE, oldCal.get(Calendar.MINUTE))
                        }
                        entryDateMs = newCal.timeInMillis
                    }
                    showDatePicker = false
                }) { Text("Done", color = PzColors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun EditorToolbarIcon(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (active) PzColors.accent else PzColors.text2,
            modifier = Modifier.size(20.dp),
        )
    }
}
