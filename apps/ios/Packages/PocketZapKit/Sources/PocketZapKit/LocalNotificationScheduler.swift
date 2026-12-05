import Foundation
import RustBridge
import UserNotifications

/// Privacy-aware local notification scheduler for budget threshold alerts and
/// upcoming recurring bill reminders on iOS and macOS.
public enum LocalNotificationScheduler {
    private static let budgetPrefix = "pz.budget."
    private static let recurringPrefix = "pz.recurring."

    public static func requestAuthorizationIfNeeded() async {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        guard settings.authorizationStatus == .notDetermined else { return }
        _ = try? await center.requestAuthorization(options: [.alert, .sound, .badge])
    }

    public static func syncNotifications(
        budgets: [BudgetDTO],
        alerts: [BudgetProgressDTO],
        upcomingRecurring: [RecurringRuleDTO],
        hideBalances: Bool
    ) async {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        guard settings.authorizationStatus == .authorized
            || settings.authorizationStatus == .provisional else { return }

        let budgetById = Dictionary(uniqueKeysWithValues: budgets.map { ($0.id, $0) })

        for alert in alerts {
            guard let budget = budgetById[alert.budgetId] else { continue }
            let identifier = "\(budgetPrefix)\(alert.budgetId).\(alert.health)"
            let content = UNMutableNotificationContent()
            content.title = "Budget Alert"
            if hideBalances {
                content.body = "\(budget.name) has reached a spending threshold."
            } else {
                let pct = Int(alert.percentage.rounded())
                content.body = "\(budget.name) is at \(pct)% of its limit."
            }
            content.sound = .default
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 5, repeats: false)
            let request = UNNotificationRequest(identifier: identifier, content: content, trigger: trigger)
            try? await center.add(request)
        }

        let now = Date()
        for rule in upcomingRecurring where rule.isActive && rule.nextDue > 0 {
            let dueDate = Date(timeIntervalSince1970: TimeInterval(rule.nextDue) / 1000.0)
            guard dueDate > now else { continue }
            let identifier = "\(recurringPrefix)\(rule.id)"
            let content = UNMutableNotificationContent()
            content.title = "Upcoming Recurring Payment"
            if hideBalances {
                content.body = "\(rule.name) is due soon."
            } else {
                content.body = "\(rule.name) (\(Int(rule.amount.rounded())) \(rule.unit)) is due."
            }
            content.sound = .default
            let components = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: dueDate)
            let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
            let request = UNNotificationRequest(identifier: identifier, content: content, trigger: trigger)
            try? await center.add(request)
        }
    }
}
