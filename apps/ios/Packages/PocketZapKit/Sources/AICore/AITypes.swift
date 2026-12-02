import Foundation

public enum AIError: Error, LocalizedError, Sendable {
    case http(status: Int, code: String, message: String)
    case invalidResponse(String)
    case signing(String)

    public var errorDescription: String? {
        switch self {
        case .http(_, _, let message): return message
        case .invalidResponse(let message): return message
        case .signing(let message): return message
        }
    }

    public var statusCode: Int? {
        if case .http(let status, _, _) = self { return status }
        return nil
    }

    public var isPaymentRequired: Bool {
        if case .http(let status, let code, _) = self {
            return status == 402 || code == "payment_required"
        }
        return false
    }
}

public struct AIToolCall: Codable, Sendable, Hashable {
    public var id: String
    public var name: String
    public var arguments: String
}

public struct AIChatMessage: Codable, Sendable, Hashable {
    public var role: String
    public var content: String
    public var toolCallId: String?
    public var name: String?
    public var toolCalls: [AIToolCall]?

    public init(
        role: String,
        content: String,
        toolCallId: String? = nil,
        name: String? = nil,
        toolCalls: [AIToolCall]? = nil
    ) {
        self.role = role
        self.content = content
        self.toolCallId = toolCallId
        self.name = name
        self.toolCalls = toolCalls
    }
}

public struct AIChatResult: Sendable {
    public var text: String
    public var toolCalls: [AIToolCall]
    public var usage: [String: String]
    public var sessionId: String?
}

public struct AITokens: Codable, Sendable {
    public var accessToken: String
    public var refreshToken: String
    public var accessExpiresIn: Int
    public var refreshExpiresIn: Int
}

public struct AIBalance: Codable, Sendable {
    public var balanceUnits: String
    public var accountId: String?
    public var scope: String?
}

public struct AICreditPack: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var label: String
    public var credits: String
    public var prices: [String: String]
}

public struct AIPacksResponse: Codable, Sendable {
    public var packs: [AICreditPack]
}

public struct AIOrder: Codable, Sendable, Hashable {
    public var id: String
    public var rail: String
    public var provider: String
    public var currency: String
    public var amountMinor: String
    public var creditsToGrant: String
    public var externalRef: String
    public var qrOrInvoice: String?
    public var status: String
    public var paidAt: String?
    public var expiresAt: String
    public var createdAt: String
}

public struct AITopupResponse: Codable, Sendable {
    public var order: AIOrder
    public var invoice: String
    public var provider: String
}

public struct AITransactionDraft: Sendable, Hashable, Identifiable {
    public var id = UUID()
    public var amount: String
    public var currency: String
    public var category: String?
    public var note: String?
    public var occurredAt: String?
}

public struct AIToolOutcome: Sendable {
    public var content: String
    public var proposal: AITransactionDraft?
}

public enum AIConfig {
    public static let baseURL = URL(string: "https://ai.bitdigo.com")!
    public static let appId = "pocketzap"
    public static let requestTimeout: TimeInterval = 60
    public static let refreshSkew: TimeInterval = 30
}
