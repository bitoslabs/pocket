package space.bitos.pocketzap.feature.journal

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import space.bitos.pocketzap.core.rustbridge.JournalEntry
import space.bitos.pocketzap.core.rustbridge.Transaction

internal data class JournalDayGroup(
    val dayStartMs: Long,
    val label: String,
    val entries: List<JournalEntry>,
)

internal data class JournalTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val body: String,
    val suggestedTag: String,
)

internal val journalTemplates = listOf(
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

internal fun journalTitleFromText(text: String): String =
    text.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?.take(60)
        .orEmpty()

internal fun journalBodyPreview(entry: JournalEntry): String {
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

internal fun startOfDayMs(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

internal fun dayStartMs(createdAtSeconds: Long): Long = startOfDayMs(createdAtSeconds * 1000L)

internal fun groupEntriesByDay(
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

internal fun countEntriesToday(entries: List<JournalEntry>): Int {
    val today = startOfDayMs(System.currentTimeMillis())
    return entries.count { startOfDayMs(it.createdAt * 1000L) == today }
}

internal fun findThrowbackEntry(entries: List<JournalEntry>): JournalEntry? {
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

internal fun computeJournalStreak(entries: List<JournalEntry>): Int {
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

internal fun shiftCalendarMonth(anchorMs: Long, deltaMonths: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = anchorMs
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, deltaMonths)
    }.timeInMillis

internal fun txSummaryLabel(tx: Transaction): String {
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
