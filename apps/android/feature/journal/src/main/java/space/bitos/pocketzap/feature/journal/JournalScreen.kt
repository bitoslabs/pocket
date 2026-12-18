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
import space.bitos.pocketzap.core.ui.LocalPzBottomBarOverlay
import space.bitos.pocketzap.core.ui.LocalPzWindowPosture
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzConfirmDialog
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzTwoPaneLayout
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzProfileHeaderButton
import space.bitos.pocketzap.core.ui.journalMoodEmoji
import space.bitos.pocketzap.core.ui.journalMoodLabel
import space.bitos.pocketzap.core.ui.pzString

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val windowPosture = LocalPzWindowPosture.current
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
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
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
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && state.entries.isNotEmpty(),
            onRefresh = viewModel::load,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
        val horizontalPad = if (windowPosture.isCoverCompact) PocketZapSpacing.md.dp else PocketZapSpacing.lg.dp
        val listPadding = PaddingValues(
            start = horizontalPad,
            end = horizontalPad,
            top = PocketZapSpacing.md.dp,
            bottom = PocketZapSpacing.xxl.dp + LocalPzBottomBarOverlay.current,
        )
        val renderOverviewItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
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
        }
        val renderTimelineItems: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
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
                                PzFilterChip(
                                    selected = state.filterTag == null,
                                    label = "All (${state.entries.size})",
                                    onClick = { viewModel.setFilterTag(null) },
                                )
                                state.tags.entries.sortedByDescending { it.value }.forEach { (tag, count) ->
                                    PzFilterChip(
                                        selected = state.filterTag == tag,
                                        label = "#$tag ($count)",
                                        onClick = {
                                            viewModel.setFilterTag(if (state.filterTag == tag) null else tag)
                                        },
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            JournalMoods.all.forEach { mood ->
                                PzFilterChip(
                                    selected = filterMood == mood,
                                    label = "${journalMoodEmoji(mood)} ${journalMoodLabel(mood)}",
                                    onClick = { filterMood = if (filterMood == mood) null else mood },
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
                                "Tap + Add or Today to capture your first private reflection."
                            },
                        )
                    }
                }
            } else {
                if (todayCount == 0 && !isCalendarMode) {
                    item(key = "write-today-prompt") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(PzColors.accent.copy(alpha = 0.10f))
                                .border(1.dp, PzColors.accent.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
                                .clickable {
                                    editing = null
                                    pendingMood = ""
                                    pendingDateMs = System.currentTimeMillis()
                                    showEditor = true
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                tint = PzColors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pzString("privacy.writeTodayTitle"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PzColors.text,
                                )
                                Text(
                                    text = pzString("privacy.writeTodaySub"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PzColors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
                grouped.forEach { group ->
                    stickyHeader(key = "header-${group.dayStartMs}") {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = PzColors.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PzColors.bg)
                                .padding(vertical = 6.dp),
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

        if (windowPosture.isTwoPane) {
            PzTwoPaneLayout(
                primaryWeight = 0.44f,
                primaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
                        content = renderOverviewItems,
                    )
                },
                secondaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
                        content = renderTimelineItems,
                    )
                },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = listPadding,
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            ) {
                renderOverviewItems()
                renderTimelineItems()
            }
        }
        }
    }

    pendingDelete?.let { entry ->
        PzConfirmDialog(
            title = "Delete journal entry?",
            message = "This private note will be removed on every synced device.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                viewModel.deleteEntry(entry.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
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
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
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
                    imageVector = if (calendarMode) Icons.AutoMirrored.Filled.FormatListBulleted else Icons.Filled.CalendarMonth,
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
