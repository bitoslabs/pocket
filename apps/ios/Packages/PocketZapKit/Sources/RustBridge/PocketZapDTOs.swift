import Foundation

// MARK: - Errors

public enum PocketZapCoreError: Error, Sendable, Equatable, LocalizedError {
    case unavailable(String)
    case encoding(String)
    case decoding(String)
    case invalidResponse(String)
    case core(String)

    public var errorDescription: String? {
        switch self {
        case .unavailable(let detail):
            return "PocketZap core unavailable. \(detail)"
        case .encoding(let detail):
            return "Failed to encode request: \(detail)"
        case .decoding(let detail):
            return "Failed to decode response: \(detail)"
        case .invalidResponse(let detail):
            return "Invalid core response: \(detail)"
        case .core(let detail):
            return detail
        }
    }
}

public enum PocketZapID {
    public static func make(_ prefix: String) -> String {
        "\(prefix)_\(UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased())"
    }
}

// MARK: - Shared enums

public enum TxType: String, Codable, Sendable, CaseIterable, Identifiable {
    case income
    case expense
    case transfer
    case investment
    case investmentReturn = "investment_return"
    case adjustment

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .income: return "Income"
        case .expense: return "Expense"
        case .transfer: return "Transfer"
        case .investment: return "Investment"
        case .investmentReturn: return "Investment Return"
        case .adjustment: return "Adjustment"
        }
    }

    public var systemImage: String {
        switch self {
        case .income: return "arrow.down.left.circle.fill"
        case .expense: return "arrow.up.right.circle.fill"
        case .transfer: return "arrow.left.arrow.right.circle.fill"
        case .investment: return "chart.line.uptrend.xyaxis.circle.fill"
        case .investmentReturn: return "arrow.uturn.backward.circle.fill"
        case .adjustment: return "slider.horizontal.3"
        }
    }
}

public enum AdjustmentDirection: String, Codable, Sendable, CaseIterable, Identifiable {
    case `in`
    case out

    public var id: String { rawValue }
    public var title: String { self == .in ? "Money In" : "Money Out" }
}

public enum BudgetPeriod: String, Codable, Sendable, CaseIterable, Identifiable {
    case daily, weekly, monthly, yearly
    public var id: String { rawValue }
    public var title: String { rawValue.capitalized }
}

public enum RecurringFrequency: String, Codable, Sendable, CaseIterable, Identifiable {
    case daily, weekly, monthly, yearly
    public var id: String { rawValue }
    public var title: String { rawValue.capitalized }
}

public enum AssetSubtype: String, Codable, Sendable, CaseIterable, Identifiable {
    case stock, bitcoin, crypto, fund, gold, business, property
    public var id: String { rawValue }
    public var title: String { rawValue.capitalized }
}

public enum BudgetHealth: String, Codable, Sendable {
    case onTrack = "on_track"
    case warning
    case danger
    case overBudget = "over_budget"

    public var title: String {
        switch self {
        case .onTrack: return "On Track"
        case .warning: return "Warning"
        case .danger: return "Danger"
        case .overBudget: return "Over Budget"
        }
    }
}

public enum CategoryType: String, Codable, Sendable, CaseIterable, Identifiable {
    case income, expense, both
    public var id: String { rawValue }
    public var title: String { rawValue.capitalized }
}

// MARK: - Ledger

public struct ProfileMetadataDTO: Codable, Sendable, Hashable {
    public var name: String
    public var displayName: String
    public var about: String
    public var picture: String
    public var nip05: String
    public var lud16: String
    public var lud06: String
    public var updatedAt: Int64

    public init(
        name: String = "",
        displayName: String = "",
        about: String = "",
        picture: String = "",
        nip05: String = "",
        lud16: String = "",
        lud06: String = "",
        updatedAt: Int64 = 0
    ) {
        self.name = name
        self.displayName = displayName
        self.about = about
        self.picture = picture
        self.nip05 = nip05
        self.lud16 = lud16
        self.lud06 = lud06
        self.updatedAt = updatedAt
    }
}

public struct ProfileRelayResultDTO: Codable, Sendable, Hashable {
    public var url: String
    public var ok: Bool
    public var message: String
}

public struct ProfilePublishResultDTO: Codable, Sendable, Hashable {
    public var published: Int
    public var total: Int
    public var relays: [ProfileRelayResultDTO]
}

public struct AccountBalanceDTO: Codable, Sendable, Identifiable, Hashable {
    public var accountId: String
    public var balance: Double

    public var id: String { accountId }
}

public struct LedgerAccountDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var name: String
    public var currency: String
    public var openingBalance: Double
    public var isDefault: Bool
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("acc"),
        owner: String = "guest",
        name: String,
        currency: String,
        openingBalance: Double = 0,
        isDefault: Bool = false,
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.name = name
        self.currency = currency.uppercased()
        self.openingBalance = openingBalance
        self.isDefault = isDefault
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}

public struct InvestmentAssetDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var name: String
    public var subtype: String
    public var symbol: String
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("ast"),
        owner: String = "guest",
        name: String,
        subtype: String = AssetSubtype.stock.rawValue,
        symbol: String = "",
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.name = name
        self.subtype = subtype
        self.symbol = symbol
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}

public struct TransactionDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var type: String
    public var amount: Double
    public var unit: String
    public var fiatAmount: Double?
    public var fiatCurrency: String?
    public var satsAmount: Int64?
    public var description: String?
    public var category: String?
    public var direction: String?
    public var accountId: String?
    public var fromAccountId: String?
    public var toAccountId: String?
    public var targetAmount: Double?
    public var assetId: String?
    public var assetQuantity: Double?
    public var sender: String?
    public var senderPubkey: String?
    public var recipient: String?
    public var bolt11: String?
    public var preimage: String?
    public var eventId: String?
    public var relay: String?
    public var isManual: Bool
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("tx"),
        owner: String = "guest",
        type: String,
        amount: Double,
        unit: String = "SATS",
        fiatAmount: Double? = nil,
        fiatCurrency: String? = nil,
        satsAmount: Int64? = nil,
        description: String? = nil,
        category: String? = nil,
        direction: String? = nil,
        accountId: String? = nil,
        fromAccountId: String? = nil,
        toAccountId: String? = nil,
        targetAmount: Double? = nil,
        assetId: String? = nil,
        assetQuantity: Double? = nil,
        sender: String? = nil,
        senderPubkey: String? = nil,
        recipient: String? = nil,
        bolt11: String? = nil,
        preimage: String? = nil,
        eventId: String? = nil,
        relay: String? = nil,
        isManual: Bool = true,
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.type = type
        self.amount = amount
        self.unit = unit
        self.fiatAmount = fiatAmount
        self.fiatCurrency = fiatCurrency
        self.satsAmount = satsAmount
        self.description = description
        self.category = category
        self.direction = direction
        self.accountId = accountId
        self.fromAccountId = fromAccountId
        self.toAccountId = toAccountId
        self.targetAmount = targetAmount
        self.assetId = assetId
        self.assetQuantity = assetQuantity
        self.sender = sender
        self.senderPubkey = senderPubkey
        self.recipient = recipient
        self.bolt11 = bolt11
        self.preimage = preimage
        self.eventId = eventId
        self.relay = relay
        self.isManual = isManual
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }

    public var txType: TxType? { TxType(rawValue: type) }
}

public struct PeriodTotalsDTO: Codable, Sendable, Hashable {
    public var income: Double
    public var expenses: Double
    public var invested: Double
    public var returned: Double
    public var adjustments: Double
    public var netCashFlow: Double
}

public struct AssetPositionDTO: Codable, Sendable, Hashable {
    public var assetId: String
    public var quantity: Double
    public var costBasis: Double
    public var invested: Double
    public var returned: Double
    public var investedCost: Double
    public var returnedCost: Double
}

public struct SyncStatusSnapshotDTO: Codable, Sendable, Hashable {
    public var online: Bool
    public var status: String
    public var pending: Int
    public var lastSyncedAt: Int64
    public var error: String
}

public struct DashboardSnapshotDTO: Codable, Sendable, Hashable {
    public var owner: String
    public var primaryCashBalance: Double
    public var balancesByCurrency: [String: Double]
    public var periodTotals: PeriodTotalsDTO
    public var assetPositions: [String: AssetPositionDTO]
    public var sync: SyncStatusSnapshotDTO
}

public struct TransactionStatsDTO: Codable, Sendable, Hashable {
    public var totalIncome: Double
    public var totalExpenses: Double
    public var balance: Double
    public var invested: Double
    public var returned: Double
    public var netCashFlow: Double
    public var transactionCount: Int
    public var incomeCount: Int
    public var expenseCount: Int
}

public struct CategoryTrendDTO: Codable, Sendable, Hashable {
    public var categoryId: String
    public var total: Double
    public var average: Double
    public var transactionCount: Int
    public var dailyAverage: Double
    public var trend: String
    public var dailySpending: [String: Double]
}

public struct CategorySpendingDTO: Codable, Sendable, Identifiable, Hashable {
    public var categoryId: String
    public var name: String
    public var icon: String
    public var color: String
    public var amount: Double
    public var count: Int
    public var percentage: Double

    public var id: String { categoryId }
}

// MARK: - Journal

public struct JournalEntryDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var title: String
    public var text: String
    public var tag: String
    public var tags: [String]
    public var mood: String?
    public var linkedTransaction: String?
    public var eventId: String?
    /// Unix timestamp in **seconds** (matching Nostr `created_at`).
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("journal"),
        owner: String = "guest",
        title: String = "",
        text: String = "",
        tag: String = "personal",
        tags: [String] = [],
        mood: String? = nil,
        linkedTransaction: String? = nil,
        eventId: String? = nil,
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.title = title
        self.text = text
        self.tag = tag
        self.tags = tags
        self.mood = mood
        self.linkedTransaction = linkedTransaction
        self.eventId = eventId
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }

    private enum CodingKeys: String, CodingKey {
        case id, owner, title, text, tag, tags, mood
        case linkedTransaction, eventId
        case createdAt, updatedAt
        case legacyCreatedAt = "created_at"
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decode(String.self, forKey: .id)
        owner = try container.decodeIfPresent(String.self, forKey: .owner) ?? "guest"
        title = try container.decodeIfPresent(String.self, forKey: .title) ?? ""
        text = try container.decodeIfPresent(String.self, forKey: .text) ?? ""
        tag = try container.decodeIfPresent(String.self, forKey: .tag) ?? "personal"
        tags = try container.decodeIfPresent([String].self, forKey: .tags) ?? []
        mood = try container.decodeIfPresent(String.self, forKey: .mood)
        linkedTransaction = try container.decodeIfPresent(String.self, forKey: .linkedTransaction)
        eventId = try container.decodeIfPresent(String.self, forKey: .eventId)
        if let camel = try container.decodeIfPresent(Int64.self, forKey: .createdAt) {
            createdAt = camel
        } else {
            createdAt = try container.decodeIfPresent(Int64.self, forKey: .legacyCreatedAt) ?? 0
        }
        updatedAt = try container.decodeIfPresent(Int64.self, forKey: .updatedAt) ?? 0
    }

    public func encode(to encoder: Encoder) throws {
        var container = encoder.container(keyedBy: CodingKeys.self)
        try container.encode(id, forKey: .id)
        try container.encode(owner, forKey: .owner)
        try container.encode(title, forKey: .title)
        try container.encode(text, forKey: .text)
        try container.encode(tag, forKey: .tag)
        try container.encode(tags, forKey: .tags)
        try container.encodeIfPresent(mood, forKey: .mood)
        try container.encodeIfPresent(linkedTransaction, forKey: .linkedTransaction)
        try container.encodeIfPresent(eventId, forKey: .eventId)
        try container.encode(createdAt, forKey: .createdAt)
        try container.encode(updatedAt, forKey: .updatedAt)
    }
}

// MARK: - Categories, budgets, recurring

public struct CategoryDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var name: String
    public var icon: String
    public var color: String
    public var type: String
    public var isCustom: Bool
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("custom"),
        owner: String = "guest",
        name: String,
        icon: String = "📌",
        color: String = "#8C8C8C",
        type: String = CategoryType.expense.rawValue,
        isCustom: Bool = true,
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.name = name
        self.icon = icon
        self.color = color
        self.type = type
        self.isCustom = isCustom
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}

public struct BudgetDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var name: String
    public var categoryId: String
    public var amount: Double
    public var currency: String?
    public var period: String
    public var startDate: Int64
    public var endDate: Int64?
    public var alertThreshold: Double
    public var rollover: Bool
    public var isActive: Bool
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("budget"),
        owner: String = "guest",
        name: String,
        categoryId: String,
        amount: Double,
        currency: String? = nil,
        period: String = BudgetPeriod.monthly.rawValue,
        startDate: Int64 = 0,
        endDate: Int64? = nil,
        alertThreshold: Double = 0.7,
        rollover: Bool = false,
        isActive: Bool = true,
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.name = name
        self.categoryId = categoryId
        self.amount = amount
        self.currency = currency
        self.period = period
        self.startDate = startDate
        self.endDate = endDate
        self.alertThreshold = alertThreshold
        self.rollover = rollover
        self.isActive = isActive
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}

public struct BudgetProgressDTO: Codable, Sendable, Identifiable, Hashable {
    public var budgetId: String
    public var spent: Double
    public var limit: Double
    public var remaining: Double
    public var percentage: Double
    public var health: String

    public var id: String { budgetId }
    public var healthValue: BudgetHealth? { BudgetHealth(rawValue: health) }
}

public struct RecurringRuleDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var name: String
    public var description: String
    public var amount: Double
    public var unit: String
    public var accountId: String?
    public var type: String
    public var categoryId: String?
    public var frequency: String
    public var interval: Int
    public var startDate: Int64
    public var endDate: Int64?
    public var count: Int?
    public var dayOfWeek: Int?
    public var dayOfMonth: Int?
    public var monthOfYear: Int?
    public var isActive: Bool
    public var lastGenerated: Int64?
    public var nextDue: Int64
    public var generatedCount: Int
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("recurring"),
        owner: String = "guest",
        name: String,
        description: String = "",
        amount: Double,
        unit: String = "SATS",
        accountId: String? = nil,
        type: String = TxType.expense.rawValue,
        categoryId: String? = nil,
        frequency: String = RecurringFrequency.monthly.rawValue,
        interval: Int = 1,
        startDate: Int64 = 0,
        endDate: Int64? = nil,
        count: Int? = nil,
        dayOfWeek: Int? = nil,
        dayOfMonth: Int? = nil,
        monthOfYear: Int? = nil,
        isActive: Bool = true,
        lastGenerated: Int64? = nil,
        nextDue: Int64 = 0,
        generatedCount: Int = 0,
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.name = name
        self.description = description
        self.amount = amount
        self.unit = unit
        self.accountId = accountId
        self.type = type
        self.categoryId = categoryId
        self.frequency = frequency
        self.interval = interval
        self.startDate = startDate
        self.endDate = endDate
        self.count = count
        self.dayOfWeek = dayOfWeek
        self.dayOfMonth = dayOfMonth
        self.monthOfYear = monthOfYear
        self.isActive = isActive
        self.lastGenerated = lastGenerated
        self.nextDue = nextDue
        self.generatedCount = generatedCount
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}

public struct RecurringStatsDTO: Codable, Sendable, Hashable {
    public var total: Int
    public var active: Int
    public var inactive: Int
    public var upcoming30Days: Int
    public var totalGenerated: Int
    public var monthlyTotal: Double
    public var yearlyTotal: Double
}

public struct SyncedPreferencesDTO: Codable, Sendable, Hashable {
    public var id: String
    public var owner: String
    public var appLang: String?
    public var hideBalances: Bool?
    public var updatedAt: Int64
}

// MARK: - Auth, sync, price, relays

public struct RemoteSignerConnectDTO: Codable, Sendable, Hashable {
    public var pubkey: String?
    public var npub: String?
    public var session: String?
}

public struct NostrConnectStartDTO: Codable, Sendable, Hashable {
    public var id: String?
    public var uri: String?
}

public struct NostrConnectPollDTO: Codable, Sendable, Hashable {
    public var status: String?
    public var pubkey: String?
    public var npub: String?
    public var session: String?
}

public struct AuthInfoDTO: Codable, Sendable, Hashable {
    public var owner: String?
    public var authenticated: Bool?
    public var pubkey: String?
    public var npub: String?
    /// Only returned once by `auth.generate`; persist in the secure vault.
    public var nsec: String?
}

public struct SyncStatusDTO: Codable, Sendable, Hashable {
    public var online: Bool?
    public var authenticated: Bool?
    public var status: String?
    public var pending: Int?
    public var failed: Int?
    public var lastSyncedAt: Int64?
    public var error: String?
}

public struct SavingsGoalDTO: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var owner: String
    public var name: String
    public var targetAmount: Double
    public var currentAmount: Double
    public var currency: String
    public var deadline: Int64?
    public var icon: String
    public var color: String
    public var isCompleted: Bool
    public var createdAt: Int64
    public var updatedAt: Int64

    public init(
        id: String = PocketZapID.make("goal"),
        owner: String = "guest",
        name: String,
        targetAmount: Double,
        currentAmount: Double = 0,
        currency: String = "SATS",
        deadline: Int64? = nil,
        icon: String = "🎯",
        color: String = "#20C4D8",
        isCompleted: Bool = false,
        createdAt: Int64 = 0,
        updatedAt: Int64 = 0
    ) {
        self.id = id
        self.owner = owner
        self.name = name
        self.targetAmount = targetAmount
        self.currentAmount = currentAmount
        self.currency = currency
        self.deadline = deadline
        self.icon = icon
        self.color = color
        self.isCompleted = isCompleted
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}

public struct GoalProgressDTO: Codable, Sendable, Identifiable, Hashable {
    public var goalId: String
    public var current: Double
    public var target: Double
    public var remaining: Double
    public var percentage: Double
    public var completed: Bool

    public var id: String { goalId }
}

public struct NetWorthSnapshotDTO: Codable, Sendable, Hashable {
    public var currency: String
    public var totalCash: Double
    public var totalInvestments: Double
    public var totalNetWorth: Double
    public var cashByCurrency: [String: Double]
    public var assetPositions: [String: AssetPositionDTO]
}

public struct NwcInfoDTO: Codable, Sendable, Hashable {
    public var walletPubkey: String
    public var relays: [String]
    public var lud16: String?
}

public struct NwcBalanceDTO: Codable, Sendable, Hashable {
    public var balanceSats: Int64
}

public struct FlushReportDTO: Codable, Sendable, Hashable {
    public var published: Int?
    public var failed: Int?
    public var pending: Int?
    public var lastSyncedAt: Int64?
    public var error: String?
}

public struct PullReportDTO: Codable, Sendable, Hashable {
    public var fetched: Int?
    public var merged: Int?
    public var error: String?
}

public struct PriceQuoteDTO: Codable, Sendable, Identifiable, Hashable {
    public var currency: String
    public var btcRate: Double
    public var btcUsd: Double
    public var updatedAtMs: Int64

    public var id: String { currency }
}

public struct RelayProbeDTO: Codable, Sendable, Identifiable, Hashable {
    public var url: String
    public var connected: Bool
    public var error: String

    public var id: String { url }
}

// MARK: - AI / signed events

/// A fully signed Nostr event returned by `auth.signEvent`.
public struct SignedNostrEventDTO: Codable, Sendable, Hashable {
    public var id: String
    public var pubkey: String
    public var createdAt: Int64
    public var kind: Int
    public var tags: [[String]]
    public var content: String
    public var sig: String

    public init(
        id: String,
        pubkey: String,
        createdAt: Int64,
        kind: Int,
        tags: [[String]],
        content: String,
        sig: String
    ) {
        self.id = id
        self.pubkey = pubkey
        self.createdAt = createdAt
        self.kind = kind
        self.tags = tags
        self.content = content
        self.sig = sig
    }

    private enum CodingKeys: String, CodingKey {
        case id, pubkey, kind, tags, content, sig
        case createdAt = "created_at"
    }
}
