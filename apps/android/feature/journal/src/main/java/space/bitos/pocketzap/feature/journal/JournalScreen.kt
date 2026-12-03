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
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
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
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzProfileHeaderButton
import space.bitos.pocketzap.core.ui.journalMoodEmoji
import space.bitos.pocketzap.core.ui.journalMoodLabel

private data class JournalDayGroup(
    val dayStartMs: Long,
    val label: String,
    val entries: List<JournalEntry>,
)

private data class JournalTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val body: String,
    val suggestedTag: String,
)

private val journalTemplates = listOf(
    JournalTemplate(
        id = "daily",
        title = "Daily Reflection",
        subtitle = "Highlight, gratitude & lesson",
        body = "Daily Reflection\n\n• Today's highlight: \n• Grateful for: \n• One thing I learned: ",
        suggestedTag = "reflection",
    ),
    JournalTemplate(
        id = "money",
        title = "Money Check-in",
        subtitle = "Spending clarity & financial wins",
        body = "Money Check-in\n\n• Smart money move today: \n• Impulse avoided: \n• Focus for tomorrow: ",
        suggestedTag = "financial",
    ),
    JournalTemplate(
        id = "morning",
        title = "Morning Intentions",
        subtitle = "Top 3 priorities for the day",
        body = "Morning Intentions\n\n1. \n2. \n3. \n\nMindset today: ",
        suggestedTag = "goals",
    ),
    JournalTemplate(
        id = "idea",
        title = "Quick Idea",
        subtitle = "Capture a spark before it fades",
        body = "Idea\n\nWhat sparked this:\n\nNext small step: ",
        suggestedTag = "idea",
    ),
)

private enum class EditorDrawer {
    None,
    Mood,
    Tags,
    Templates,
    Transaction,
}

@Composable
fun JournalScreen(
    openCreate: Boolean = false,
    initialMood: String = "",
    onConsumed: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onEditorOpenChanged: (Boolean) -> Unit = {},
    viewModel: JournalViewModel = viewModel(),
) {
    val state = viewModel.state
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<JournalEntry?>(null) }
    var pendingMood by remember { mutableStateOf("") }
    var pendingDateMs by remember { mutableStateOf<Long?>(null) }
    var pendingDelete by remember { mutableStateOf<JournalEntry?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var isCalendarMode by remember { mutableStateOf(false) }
    var calendarMonthAnchor by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedCalendarDay by remember { mutableStateOf<Long?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var sortNewestFirst by remember { mutableStateOf(true) }
    var filterMood by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val txById = remember(state.recentTransactions) {
        state.recentTransactions.associateBy { it.id }
    }
    val baseVisible = viewModel.visibleEntries()
    val visible = remember(baseVisible, filterMood, sortNewestFirst, selectedCalendarDay) {
        val dayFiltered = if (selectedCalendarDay == null) {
            baseVisible
        } else {
            baseVisible.filter { dayStartMs(it.createdAt) == selectedCalendarDay }
        }
        val moodFiltered = if (filterMood == null) {
            dayFiltered
        } else {
            dayFiltered.filter { it.mood == filterMood }
        }
        if (sortNewestFirst) {
            moodFiltered.sortedByDescending { it.createdAt }
        } else {
            moodFiltered.sortedBy { it.createdAt }
        }
    }

    val grouped = remember(visible, sortNewestFirst) {
        groupEntriesByDay(visible, sortNewestFirst)
    }

    val todayCount = remember(state.entries) { countEntriesToday(state.entries) }
    val throwback = remember(state.entries) { findThrowbackEntry(state.entries) }
    val streak = remember(state.entries) { computeJournalStreak(state.entries) }
    val hasActiveFilters = state.query.isNotBlank() || state.filterTag != null || filterMood != null

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(showEditor) {
        onEditorOpenChanged(showEditor)
    }

    DisposableEffect(Unit) {
        onDispose { onEditorOpenChanged(false) }
    }

    LaunchedEffect(openCreate) {
        if (openCreate) {
            editing = null
            pendingMood = initialMood
            showEditor = true
            onConsumed()
        }
    }

    if (showEditor) {
        JournalFullScreenEditor(
            initial = editing,
            initialMood = if (editing == null) pendingMood else "",
            initialDateMs = if (editing == null) pendingDateMs else null,
            recentTransactions = state.recentTransactions,
            onDismiss = {
                showEditor = false
                editing = null
                pendingMood = ""
                pendingDateMs = null
            },
            onSave = { entry ->
                viewModel.saveEntry(entry)
                showEditor = false
                editing = null
                pendingMood = ""
                pendingDateMs = null
            },
        )
        return
    }

    Scaffold(
        containerColor = PzColors.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (state.coreAvailable) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editing = null
                        pendingMood = ""
                        showEditor = true
                    },
                    containerColor = PzColors.accent,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New Entry", fontWeight = FontWeight.SemiBold) },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = PocketZapSpacing.lg.dp,
                end = PocketZapSpacing.lg.dp,
                top = PocketZapSpacing.md.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            item {
                JournalPillHeader(
                    entryCount = state.entries.size,
                    authenticated = state.authenticated,
                    calendarMode = isCalendarMode,
                    searchOpen = showSearch,
                    onToggleCalendar = {
                        isCalendarMode = !isCalendarMode
                        if (!isCalendarMode) selectedCalendarDay = null
                    },
                    onToggleSearch = {
                        showSearch = !showSearch
                        if (!showSearch) viewModel.setQuery("")
                    },
                    onOpenAssistant = onOpenAssistant,
                    onOpenProfile = onOpenProfile,
                )
            }

            if (showSearch || state.query.isNotBlank()) {
                item {
                    PzField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        label = "Search entries, titles, or #tags",
                    )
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
                if (isCalendarMode) {
                    JournalCalendarSection(
                        monthAnchorMs = calendarMonthAnchor,
                        selectedDayMs = selectedCalendarDay,
                        entries = state.entries,
                        onPrevMonth = { calendarMonthAnchor = shiftCalendarMonth(calendarMonthAnchor, -1) },
                        onNextMonth = { calendarMonthAnchor = shiftCalendarMonth(calendarMonthAnchor, 1) },
                        onSelectDay = { day ->
                            selectedCalendarDay = if (selectedCalendarDay == day) null else day
                        },
                        onClearDay = { selectedCalendarDay = null },
                        onWriteForDay = { day ->
                            editing = null
                            pendingMood = ""
                            pendingDateMs = day
                            showEditor = true
                        },
                    )
                } else {
                    JournalStoriesSection(
                        todayCount = todayCount,
                        throwback = throwback,
                        streak = streak,
                        onNewToday = {
                            editing = null
                            pendingMood = ""
                            pendingDateMs = null
                            showEditor = true
                        },
                        onOpenThrowback = { entry ->
                            if (entry != null) {
                                editing = entry
                                pendingMood = ""
                                pendingDateMs = null
                                showEditor = true
                            } else {
                                editing = null
                                pendingMood = ""
                                pendingDateMs = null
                                showEditor = true
                            }
                        },
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "ENTRIES",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            color = PzColors.muted,
                        )
                        if (hasActiveFilters) {
                            Text(
                                "· ${visible.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PzColors.accent,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = { sortNewestFirst = !sortNewestFirst },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = if (sortNewestFirst) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                contentDescription = if (sortNewestFirst) "Sorted newest first" else "Sorted oldest first",
                                tint = PzColors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { showFilters = !showFilters },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FilterList,
                                contentDescription = "Filter entries",
                                tint = if (showFilters || state.filterTag != null || filterMood != null) {
                                    PzColors.accent
                                } else {
                                    PzColors.text2
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (showFilters || state.filterTag != null || filterMood != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.tags.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = state.filterTag == null,
                                    onClick = { viewModel.setFilterTag(null) },
                                    label = { Text("All (${state.entries.size})") },
                                )
                                state.tags.entries.sortedByDescending { it.value }.forEach { (tag, count) ->
                                    FilterChip(
                                        selected = state.filterTag == tag,
                                        onClick = {
                                            viewModel.setFilterTag(if (state.filterTag == tag) null else tag)
                                        },
                                        label = { Text("#$tag ($count)") },
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            JournalMoods.all.forEach { mood ->
                                FilterChip(
                                    selected = filterMood == mood,
                                    onClick = { filterMood = if (filterMood == mood) null else mood },
                                    label = { Text("${journalMoodEmoji(mood)} ${journalMoodLabel(mood)}") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PzColors.surface2,
                                        selectedContainerColor = PzColors.accent.copy(alpha = 0.18f),
                                        selectedLabelColor = PzColors.accent,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (state.loading) {
                item { PzLoading() }
            } else if (grouped.isEmpty()) {
                item {
                    PzCard {
                        PzEmpty(
                            icon = Icons.Filled.Edit,
                            title = if (hasActiveFilters) "No matching entries" else "Nothing here yet",
                            subtitle = if (hasActiveFilters) {
                                "Try clearing your search or filters."
                            } else {
                                "Tap + New Entry to capture your first private reflection."
                            },
                        )
                    }
                }
            } else {
                grouped.forEach { group ->
                    item(key = "header-${group.dayStartMs}") {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = PzColors.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    }
                    items(group.entries, key = { it.id }) { entry ->
                        JournalTimelineCard(
                            entry = entry,
                            authenticated = state.authenticated,
                            linkedTx = entry.linkedTransaction?.let { txById[it] },
                            onEdit = {
                                editing = entry
                                pendingMood = ""
                                pendingDateMs = null
                                showEditor = true
                            },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete journal entry?") },
            text = { Text("This private note will be removed on every synced device.") },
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
private fun JournalPillHeader(
    entryCount: Int,
    authenticated: Boolean,
    calendarMode: Boolean,
    searchOpen: Boolean,
    onToggleCalendar: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PzColors.surface)
            .border(1.dp, PzColors.borderSoft, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(PzColors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.MenuBook,
                contentDescription = null,
                tint = PzColors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = "Journal",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = PzColors.accent,
                    modifier = Modifier.size(10.dp),
                )
                Text(
                    text = if (authenticated) "Private" else "Local",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.accent,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "· $entryCount ${if (entryCount == 1) "entry" else "entries"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (calendarMode) PzColors.accent.copy(alpha = 0.14f) else PzColors.surface2.copy(alpha = 0.7f),
                    )
                    .clickable(onClick = onToggleCalendar),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (calendarMode) Icons.Filled.FormatListBulleted else Icons.Filled.CalendarMonth,
                    contentDescription = if (calendarMode) "Show timeline" else "Show calendar",
                    tint = if (calendarMode) PzColors.accent else PzColors.text2,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (searchOpen) PzColors.accent.copy(alpha = 0.14f) else PzColors.surface2.copy(alpha = 0.7f),
                    )
                    .clickable(onClick = onToggleSearch),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = "Search journal",
                    tint = if (searchOpen) PzColors.accent else PzColors.text2,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(PzColors.accent.copy(alpha = 0.12f))
                    .border(1.dp, PzColors.accent.copy(alpha = 0.25f), CircleShape)
                    .clickable(onClick = onOpenAssistant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "AI assistant",
                    tint = PzColors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            PzProfileHeaderButton(
                onClick = onOpenProfile,
                size = 36.dp,
                authenticated = authenticated,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

@Composable
private fun JournalCalendarSection(
    monthAnchorMs: Long,
    selectedDayMs: Long?,
    entries: List<JournalEntry>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Long) -> Unit,
    onClearDay: () -> Unit,
    onWriteForDay: (Long) -> Unit,
) {
    val daysWithEntries = remember(entries) { entries.map { dayStartMs(it.createdAt) }.toSet() }
    val todayKey = remember { dayStartMs(System.currentTimeMillis() / 1000L) }
    val monthCal = remember(monthAnchorMs) {
        Calendar.getInstance().apply {
            timeInMillis = monthAnchorMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val monthTitle = remember(monthAnchorMs) {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(monthCal.timeInMillis))
    }
    val firstDayOfWeek = monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val totalCells = ((firstDayOfWeek + daysInMonth + 6) / 7) * 7
    val weekdays = listOf("S", "M", "T", "W", "T", "F", "S")
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PzColors.surface)
            .border(1.dp, PzColors.borderSoft, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month", tint = PzColors.text2)
            }
            Text(
                text = monthTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )
            IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.ChevronRight, contentDescription = "Next month", tint = PzColors.text2)
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEach { dayLabel ->
                Text(
                    text = dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        for (rowStart in 0 until totalCells step 7) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (offset in 0 until 7) {
                    val cellIndex = rowStart + offset
                    val dayNum = cellIndex - firstDayOfWeek + 1
                    if (dayNum < 1 || dayNum > daysInMonth) {
                        Spacer(Modifier.weight(1f).height(38.dp))
                    } else {
                        val cellMs = remember(monthAnchorMs, dayNum) {
                            (monthCal.clone() as Calendar).apply {
                                set(Calendar.DAY_OF_MONTH, dayNum)
                            }.timeInMillis
                        }
                        val hasEntry = cellMs in daysWithEntries
                        val isSelected = selectedDayMs == cellMs
                        val isToday = cellMs == todayKey
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isSelected -> PzColors.accent
                                        hasEntry -> PzColors.accent.copy(alpha = 0.12f)
                                        else -> Color.Transparent
                                    },
                                )
                                .clickable { onSelectDay(cellMs) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "$dayNum",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isSelected -> Color.White
                                    isToday -> PzColors.accent
                                    else -> PzColors.text
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            hasEntry && isSelected -> Color.White
                                            hasEntry -> PzColors.accent
                                            else -> Color.Transparent
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }

        if (selectedDayMs != null) {
            val selectedLabel = remember(selectedDayMs) {
                SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(selectedDayMs))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text2,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onClearDay) {
                        Text("Clear", color = PzColors.muted)
                    }
                    TextButton(onClick = { onWriteForDay(selectedDayMs) }) {
                        Text("Write for day", color = PzColors.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalStoriesSection(
    todayCount: Int,
    throwback: JournalEntry?,
    streak: Int,
    onNewToday: () -> Unit,
    onOpenThrowback: (JournalEntry?) -> Unit,
) {
    val todayDate = remember {
        SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date())
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "STORIES",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            color = PzColors.muted,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StoryCard(
                icon = Icons.Filled.Bookmark,
                title = "Today",
                subtitle = if (todayCount > 0) {
                    "$todayCount ${if (todayCount == 1) "entry" else "entries"} today"
                } else {
                    todayDate
                },
                tint = PzColors.accent,
                highlighted = true,
                onClick = onNewToday,
            )
            StoryCard(
                icon = Icons.Filled.History,
                title = "Throwback",
                subtitle = throwback?.let {
                    val yr = SimpleDateFormat("yyyy", Locale.getDefault())
                        .format(Date(it.createdAt * 1000))
                    "${it.title.ifBlank { "Memory" }} · $yr"
                } ?: "No throwback today",
                tint = PzColors.text2,
                highlighted = false,
                onClick = { onOpenThrowback(throwback) },
            )
            StoryCard(
                icon = Icons.Filled.LocalFireDepartment,
                title = "Streak",
                subtitle = if (streak > 0) {
                    "$streak ${if (streak == 1) "day" else "days"} writing"
                } else {
                    "Start a streak today"
                },
                tint = PzColors.zap,
                highlighted = false,
                onClick = onNewToday,
            )
        }
    }
}

@Composable
private fun StoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val gradient = if (highlighted) {
        Brush.linearGradient(
            listOf(PzColors.accent.copy(alpha = 0.24f), PzColors.surface2),
        )
    } else {
        Brush.linearGradient(
            listOf(PzColors.surface2, PzColors.surface),
        )
    }
    Column(
        modifier = Modifier
            .size(width = 148.dp, height = 138.dp)
            .clip(shape)
            .background(gradient)
            .border(
                width = 1.dp,
                color = if (highlighted) PzColors.accent.copy(alpha = 0.32f) else PzColors.borderSoft,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) PzColors.accent else tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = PzColors.text,
            maxLines = 1,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun JournalTimelineCard(
    entry: JournalEntry,
    authenticated: Boolean,
    linkedTx: Transaction?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val tags = entry.tags.ifEmpty { listOf(entry.tag).filter { it.isNotBlank() } }
    val preview = remember(entry.title, entry.text) { journalBodyPreview(entry) }
    val timeLabel = remember(entry.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entry.createdAt * 1000))
    }
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PzColors.surface)
            .border(1.dp, PzColors.borderSoft, shape)
            .combinedClickable(
                onClick = onEdit,
                onLongClick = onDelete,
            )
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )
            Text(
                text = entry.title.ifBlank { "Untitled" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = PzColors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (preview.isNotBlank()) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (authenticated) PzColors.income else PzColors.accent),
                )
                if (linkedTx != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PzColors.accent.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = PzColors.accent,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = txSummaryLabel(linkedTx),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                entry.mood?.takeIf { it.isNotBlank() }?.let { mood ->
                    Text(
                        text = journalMoodLabel(mood),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.accent,
                    )
                }
                tags.take(3).forEach { tag ->
                    Text(
                        text = "#$tag",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            entry.mood?.takeIf { it.isNotBlank() }?.let { mood ->
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PzColors.accent.copy(alpha = 0.12f))
                        .border(1.dp, PzColors.accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = journalMoodEmoji(mood),
                        fontSize = 26.sp,
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete entry",
                    tint = PzColors.muted.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalFullScreenEditor(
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
                        contentDescription = "Save entry",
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
                    icon = Icons.Filled.FormatListBulleted,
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

private fun journalTitleFromText(text: String): String =
    text.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?.take(60)
        .orEmpty()

private fun journalBodyPreview(entry: JournalEntry): String {
    val lines = entry.text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()
    if (lines.isEmpty()) return ""
    return if (lines.first() == entry.title.trim()) {
        lines.drop(1).joinToString(" ")
    } else {
        lines.joinToString(" ")
    }
}

private fun startOfDayMs(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun groupEntriesByDay(
    entries: List<JournalEntry>,
    newestFirst: Boolean,
): List<JournalDayGroup> {
    val fmt = SimpleDateFormat("d MMMM yyyy · EEE", Locale.getDefault())
    val grouped = entries.groupBy { startOfDayMs(it.createdAt * 1000L) }
    val keys = if (newestFirst) grouped.keys.sortedDescending() else grouped.keys.sorted()
    return keys.map { dayMs ->
        JournalDayGroup(
            dayStartMs = dayMs,
            label = fmt.format(Date(dayMs)),
            entries = grouped[dayMs].orEmpty(),
        )
    }
}

private fun countEntriesToday(entries: List<JournalEntry>): Int {
    val today = startOfDayMs(System.currentTimeMillis())
    return entries.count { startOfDayMs(it.createdAt * 1000L) == today }
}

private fun findThrowbackEntry(entries: List<JournalEntry>): JournalEntry? {
    val today = Calendar.getInstance()
    val todayDay = today.get(Calendar.DAY_OF_MONTH)
    val todayMonth = today.get(Calendar.MONTH)
    val todayYear = today.get(Calendar.YEAR)
    return entries
        .sortedByDescending { it.createdAt }
        .firstOrNull { entry ->
            val cal = Calendar.getInstance().apply { timeInMillis = entry.createdAt * 1000L }
            cal.get(Calendar.DAY_OF_MONTH) == todayDay &&
                (cal.get(Calendar.YEAR) != todayYear || cal.get(Calendar.MONTH) != todayMonth)
        }
}

private fun computeJournalStreak(entries: List<JournalEntry>): Int {
    if (entries.isEmpty()) return 0
    val days = entries.map { startOfDayMs(it.createdAt * 1000L) }.toSet()
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (!days.contains(cal.timeInMillis)) {
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    var streak = 0
    while (days.contains(cal.timeInMillis)) {
        streak++
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return streak
}

private fun dayStartMs(createdAtSeconds: Long): Long = startOfDayMs(createdAtSeconds * 1000L)

private fun shiftCalendarMonth(anchorMs: Long, deltaMonths: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = anchorMs
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, deltaMonths)
    }.timeInMillis

private fun txSummaryLabel(tx: Transaction): String {
    val label = tx.description?.takeIf { it.isNotBlank() }
        ?: tx.category?.takeIf { it.isNotBlank() }
        ?: tx.type.replaceFirstChar { it.uppercase() }
    val amountStr = if (tx.amount % 1.0 == 0.0) {
        tx.amount.toLong().toString()
    } else {
        String.format(Locale.getDefault(), "%.2f", tx.amount)
    }
    return "$label · $amountStr ${tx.unit}"
}
