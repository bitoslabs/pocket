package space.bitos.pocketzap.core.ui

/** Emoji shown for a journal mood id, including legacy mood values. */
fun journalMoodEmoji(mood: String): String = when (mood) {
    "grateful" -> "😊"
    "peaceful" -> "🌿"
    "inspired" -> "✨"
    "energized" -> "⚡"
    "reflective" -> "🌙"
    "tired" -> "😴"
    "great" -> "😄"
    "good" -> "🙂"
    "neutral" -> "😐"
    "stressed" -> "😣"
    else -> "📝"
}

/** Human label for a journal mood id. */
fun journalMoodLabel(mood: String): String = when (mood) {
    "grateful" -> "Grateful"
    "peaceful" -> "Peaceful"
    "inspired" -> "Inspired"
    "energized" -> "Energized"
    "reflective" -> "Reflective"
    "tired" -> "Tired"
    "great" -> "Great"
    "good" -> "Good"
    "neutral" -> "Neutral"
    "stressed" -> "Stressed"
    else -> mood.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
