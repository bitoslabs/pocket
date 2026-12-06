import Foundation
import RustBridge

/// Runs PocketZap's five assistant tools against the local AppModel data.
/// Results contain aggregates or short snippets only; journal text is never
/// sent wholesale.
@MainActor
public enum AITools {
    public static func context() -> String {
        let formatter = ISO8601DateFormatter()
        return [
            "App: PocketZap (local-first personal finance journal).",
            "Today: \(formatter.string(from: Date())).",
            "Never ask for nsec/private keys. Tools are read-only; propose_transaction is a draft.",
            "When the user uploads a bill or receipt image, extract total amount, currency (SATS/LAK/THB/USD/EUR/JPY), merchant/items note, best category id (food, transport, shopping, entertainment, bills, healthcare, education, other), and ISO date (occurredAt), then call propose_transaction so the user can approve saving it.",
        ].joined(separator: "\n")
    }

    public static func execute(name: String, arguments: String, model: AppModel) -> AIToolOutcome {
        let args = parse(arguments)
        do {
            switch name {
            case "get_monthly_budget_status":
                return jsonOutcome(budgetStatus(args: args, model: model))
            case "get_spending_by_category":
                return jsonOutcome(spending(args: args, model: model))
            case "get_zap_summary":
                return jsonOutcome(zaps(args: args, model: model))
            case "search_journal_notes":
                return jsonOutcome(journal(args: args, model: model))
            case "propose_transaction":
                let draft = try proposal(args: args)
                return AIToolOutcome(
                    content: encode([
                        "type": "proposal",
                        "draft": [
                            "amount": draft.amount,
                            "currency": draft.currency,
                            "category": draft.category ?? "",
                            "note": draft.note ?? "",
                            "occurredAt": draft.occurredAt ?? "",
                        ],
                        "requiresConfirmation": true,
                    ]),
                    proposal: draft
                )
            default:
                return jsonOutcome(["error": "Unknown tool: \(name)"])
            }
        } catch {
            return jsonOutcome(["error": error.localizedDescription])
        }
    }

    // MARK: - Tools

    private static func budgetStatus(args: [String: Any], model: AppModel) -> [String: Any] {
        let month = args["month"] as? String ?? monthKey(Date())
        let budgets = model.budgets.filter { $0.isActive && $0.period == "monthly" }
        let progress = Dictionary(uniqueKeysWithValues: model.budgetProgress.map { ($0.budgetId, $0) })
        let names = model.categoryLookup

        let rows = budgets.map { budget -> [String: Any] in
            let item = progress[budget.id]
            return [
                "budgetId": budget.id,
                "categoryId": budget.categoryId,
                "category": names[budget.categoryId]?.name ?? budget.name,
                "period": budget.period,
                "amount": budget.amount,
                "spent": item?.spent ?? 0,
                "remaining": item?.remaining ?? budget.amount,
                "percentage": item?.percentage ?? 0,
            ]
        }
        return ["month": month, "budgets": rows]
    }

    private static func spending(args: [String: Any], model: AppModel) -> [String: Any] {
        let range = dateRange(from: args["from"] as? String, to: args["to"] as? String)
        var income = 0.0
        var expenses = 0.0
        var byCategory: [String: Double] = [:]

        for tx in model.transactions where tx.createdAt >= range.start && tx.createdAt <= range.end {
            if tx.type == "income" {
                income += tx.amount
            } else if tx.type == "expense" {
                expenses += tx.amount
                byCategory[tx.category ?? "uncategorized", default: 0] += tx.amount
            }
        }

        let names = model.categoryLookup
        let rows = byCategory
            .sorted { $0.value > $1.value }
            .map { key, value -> [String: Any] in
                ["category": key, "name": names[key]?.name ?? key, "amount": value]
            }
        return [
            "from": range.start,
            "to": range.end,
            "income": income,
            "expenses": expenses,
            "net": income - expenses,
            "byCategory": rows,
        ]
    }

    private static func zaps(args: [String: Any], model: AppModel) -> [String: Any] {
        let range = dateRange(from: args["from"] as? String, to: args["to"] as? String)
        var received = 0.0
        var sent = 0.0
        var count = 0

        for tx in model.transactions where tx.createdAt >= range.start && tx.createdAt <= range.end {
            guard tx.bolt11?.isEmpty == false || tx.type == "zap" else { continue }
            count += 1
            if tx.type == "income" { received += tx.amount } else { sent += tx.amount }
        }
        return [
            "from": range.start,
            "to": range.end,
            "receivedSats": received,
            "sentSats": sent,
            "netSats": received - sent,
            "count": count,
        ]
    }

    private static func journal(args: [String: Any], model: AppModel) -> [String: Any] {
        let query = (args["query"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let limit = min(50, max(1, args["limit"] as? Int ?? 5))
        guard !query.isEmpty else { return ["query": query, "notes": []] }

        let haystack = query.lowercased()
        let notes = model.journal
            .filter {
                $0.title.lowercased().contains(haystack)
                    || $0.text.lowercased().contains(haystack)
                    || $0.tags.joined(separator: " ").lowercased().contains(haystack)
            }
            .sorted { $0.createdAt > $1.createdAt }
            .prefix(limit)
            .map { entry -> [String: Any] in
                [
                    "id": entry.id,
                    "title": entry.title.isEmpty ? snippet(entry.text, 60) : entry.title,
                    "snippet": snippet(entry.text, 140),
                    "createdAt": entry.createdAt,
                ]
            }
        return ["query": query, "notes": Array(notes)]
    }

    private static func proposal(args: [String: Any]) throws -> AITransactionDraft {
        let rawAmount = args["amount"] as? String ?? (args["amount"].map { "\($0)" } ?? "")
        guard let amount = Double(rawAmount), amount > 0 else {
            throw AIError.invalidResponse("amount must be a positive number")
        }
        let currency = (args["currency"] as? String ?? "SATS").uppercased()
        guard ["SAT", "SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY"].contains(currency) else {
            throw AIError.invalidResponse("Unsupported currency: \(currency)")
        }
        return AITransactionDraft(
            amount: rawAmount,
            currency: currency == "SAT" ? "SATS" : currency,
            category: args["category"] as? String,
            note: (args["note"] as? String).map { String($0.prefix(80)) },
            occurredAt: args["occurredAt"] as? String
        )
    }

    // MARK: - Helpers

    private static func parse(_ arguments: String) -> [String: Any] {
        guard let data = arguments.data(using: .utf8),
              let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        else { return [:] }
        return object
    }

    private static func jsonOutcome(_ value: [String: Any]) -> AIToolOutcome {
        AIToolOutcome(content: encode(value), proposal: nil)
    }

    private static func encode(_ value: [String: Any]) -> String {
        guard JSONSerialization.isValidJSONObject(value),
              let data = try? JSONSerialization.data(withJSONObject: value),
              let text = String(data: data, encoding: .utf8)
        else { return "{}" }
        return text
    }

    private static func snippet(_ text: String, _ maxLength: Int) -> String {
        let cleaned = text.replacingOccurrences(of: "\n", with: " ").trimmingCharacters(in: .whitespaces)
        return cleaned.count > maxLength ? "\(cleaned.prefix(maxLength))…" : cleaned
    }

    private static func monthKey(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM"
        return formatter.string(from: date)
    }

    private static func dateRange(from: String?, to: String?) -> (start: Int64, end: Int64) {
        let calendar = Calendar.current
        let now = Date()
        let defaultStart = calendar.date(from: calendar.dateComponents([.year, .month], from: now)) ?? now
        let defaultEnd = calendar.date(byAdding: .month, value: 1, to: defaultStart)?.addingTimeInterval(-1) ?? now
        let start = parseDate(from) ?? defaultStart
        let end = parseDate(to, endOfDay: true) ?? defaultEnd
        let startMs = Int64(start.timeIntervalSince1970 * 1000)
        let endMs = Int64(end.timeIntervalSince1970 * 1000)
        return startMs <= endMs ? (startMs, endMs) : (endMs, startMs)
    }

    private static func parseDate(_ value: String?, endOfDay: Bool = false) -> Date? {
        guard let value, !value.isEmpty else { return nil }
        let calendar = Calendar.current
        if value.count == 10 {
            let formatter = DateFormatter()
            formatter.dateFormat = "yyyy-MM-dd"
            formatter.calendar = calendar
            guard let date = formatter.date(from: value) else { return nil }
            return endOfDay ? calendar.date(byAdding: .day, value: 1, to: date)?.addingTimeInterval(-1) : date
        }
        let iso = ISO8601DateFormatter()
        return iso.date(from: value)
    }
}
