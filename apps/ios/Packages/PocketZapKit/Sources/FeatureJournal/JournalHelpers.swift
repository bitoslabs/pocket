import Foundation
import RustBridge

struct JournalDayGroup: Identifiable {
    let day: Date
    let headerTitle: String
    let entries: [JournalEntryDTO]
    var id: Date { day }
}

struct JournalTemplate: Identifiable {
    let id: String
    let title: String
    let subtitle: String
    let icon: String
    let body: String
}

let journalTemplates: [JournalTemplate] = [
    JournalTemplate(
        id: "reflection",
        title: "Daily Reflection",
        subtitle: "Gratitude, highlight & lesson",
        icon: "sparkles",
        body: "Daily Reflection\n\n• Grateful for:\n• Highlight of today:\n• One lesson learned:\n"
    ),
    JournalTemplate(
        id: "money",
        title: "Money Check-in",
        subtitle: "Mindful spending & goals",
        icon: "bolt.fill",
        body: "Money Check-in\n\n• Smart financial win today:\n• Impulse avoided:\n• Focus for tomorrow:\n"
    ),
    JournalTemplate(
        id: "morning",
        title: "Morning Intentions",
        subtitle: "Top 3 priorities for today",
        icon: "sun.max.fill",
        body: "Morning Intentions\n\n1. \n2. \n3. \n\nHow I want to feel today:\n"
    ),
    JournalTemplate(
        id: "gratitude",
        title: "3 Good Things",
        subtitle: "Quick positivity log",
        icon: "heart.fill",
        body: "3 Good Things Today\n\n• \n• \n• \n"
    ),
]

func journalMoodEmoji(_ mood: String) -> String {
    switch mood.lowercased() {
    case "grateful": return "😊"
    case "peaceful": return "🌿"
    case "inspired": return "✨"
    case "energized": return "⚡"
    case "reflective": return "🌙"
    case "tired": return "😴"
    case "great": return "😄"
    case "good": return "🙂"
    case "neutral": return "😐"
    case "stressed": return "😣"
    default: return "📝"
    }
}
