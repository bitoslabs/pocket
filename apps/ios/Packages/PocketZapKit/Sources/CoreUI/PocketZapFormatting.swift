import Foundation

public enum PocketZapFormat {
    public static func amount(_ value: Double, currency: String) -> String {
        let code = currency.uppercased()
        let decimals: Int
        switch code {
        case "SATS", "LAK", "JPY", "VND", "KHR": decimals = 0
        case "BTC": decimals = 8
        default: decimals = 2
        }
        return "\(number(value, decimals: decimals)) \(code)"
    }

    public static func number(_ value: Double, decimals: Int = 2) -> String {
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = decimals
        formatter.usesGroupingSeparator = true
        return formatter.string(from: NSNumber(value: value)) ?? String(format: "%.\(decimals)f", value)
    }

    public static func sats(_ value: Double) -> String {
        "\(number(value, decimals: 0)) sats"
    }

    public static func btc(fromSats sats: Double) -> String {
        let btc = sats / 100_000_000
        return "\(number(btc, decimals: 8)) BTC"
    }

    public static func fiat(_ value: Double, code: String) -> String {
        "\(number(value, decimals: 2)) \(code.uppercased())"
    }

    public static func dateTime(ms: Int64) -> String {
        guard ms > 0 else { return "—" }
        let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000)
        return dateTimeFormatter.string(from: date)
    }

    public static func dateTime(seconds: Int64) -> String {
        guard seconds > 0 else { return "—" }
        let date = Date(timeIntervalSince1970: TimeInterval(seconds))
        return dateTimeFormatter.string(from: date)
    }

    public static func dateOnly(ms: Int64) -> String {
        guard ms > 0 else { return "—" }
        let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000)
        return dateOnlyFormatter.string(from: date)
    }

    public static func time(ms: Int64) -> String {
        guard ms > 0 else { return "—" }
        let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000)
        return timeFormatter.string(from: date)
    }

    public static func relative(ms: Int64) -> String {
        guard ms > 0 else { return "Never" }
        let date = Date(timeIntervalSince1970: TimeInterval(ms) / 1000)
        let formatter = RelativeDateTimeFormatter()
        formatter.unitsStyle = .short
        return formatter.localizedString(for: date, relativeTo: Date())
    }

    public static func percent(_ value: Double) -> String {
        "\(number(value, decimals: 0))%"
    }

    private static let dateTimeFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter
    }()

    private static let dateOnlyFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .none
        return formatter
    }()

    private static let timeFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateStyle = .none
        formatter.timeStyle = .short
        return formatter
    }()
}
