import Foundation

/// Cross-tab deep-link intent so dashboard quick actions can open the right
/// editor immediately after switching tabs.
public enum PocketZapIntent: Equatable {
    case quickAdd
    case newExpense
    case newIncome
    case newJournal
    case newJournalWithMood(String)
    case newBudget
}
