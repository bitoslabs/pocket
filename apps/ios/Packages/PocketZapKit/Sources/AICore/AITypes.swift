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

public struct AIChatImageURL: Codable, Sendable, Hashable {
    public var url: String

    public init(url: String) {
        self.url = url
    }
}

public struct AIChatContentPart: Codable, Sendable, Hashable {
    public var type: String
    public var text: String?
    public var imageURL: AIChatImageURL?

    enum CodingKeys: String, CodingKey {
        case type, text
        case imageURL = "image_url"
    }

    public init(type: String, text: String? = nil, imageURL: AIChatImageURL? = nil) {
        self.type = type
        self.text = text
        self.imageURL = imageURL
    }
}

public struct AIChatMessage: Codable, Sendable, Hashable {
    public var role: String
    public var content: String
    public var toolCallId: String?
    public var name: String?
    public var toolCalls: [AIToolCall]?
    public var imageDataURL: String?

    enum CodingKeys: String, CodingKey {
        case role, content, toolCallId, name, toolCalls
    }

    public init(
        role: String,
        content: String,
        toolCallId: String? = nil,
        name: String? = nil,
        toolCalls: [AIToolCall]? = nil,
        imageDataURL: String? = nil
    ) {
        self.role = role
        self.content = content
        self.toolCallId = toolCallId
        self.name = name
        self.toolCalls = toolCalls
        self.imageDataURL = imageDataURL
    }

    public init(from decoder: Decoder) throws {
        let values = try decoder.container(keyedBy: CodingKeys.self)
        role = try values.decode(String.self, forKey: .role)
        toolCallId = try values.decodeIfPresent(String.self, forKey: .toolCallId)
        name = try values.decodeIfPresent(String.self, forKey: .name)
        toolCalls = try values.decodeIfPresent([AIToolCall].self, forKey: .toolCalls)
        imageDataURL = nil

        if let text = try? values.decode(String.self, forKey: .content) {
            content = text
        } else {
            let parts = try values.decode([AIChatContentPart].self, forKey: .content)
            content = parts.compactMap(\.text).joined()
            imageDataURL = parts.first { $0.type == "image_url" }?.imageURL?.url
        }
    }

    public func encode(to encoder: Encoder) throws {
        var values = encoder.container(keyedBy: CodingKeys.self)
        try values.encode(role, forKey: .role)
        try values.encodeIfPresent(toolCallId, forKey: .toolCallId)
        try values.encodeIfPresent(name, forKey: .name)
        try values.encodeIfPresent(toolCalls, forKey: .toolCalls)

        if let imageDataURL, !imageDataURL.isEmpty {
            var parts: [AIChatContentPart] = []
            if !content.isEmpty {
                parts.append(AIChatContentPart(type: "text", text: content))
            }
            parts.append(
                AIChatContentPart(type: "image_url", imageURL: AIChatImageURL(url: imageDataURL))
            )
            try values.encode(parts, forKey: .content)
        } else {
            try values.encode(content, forKey: .content)
        }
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

/// Admin-authored gift; claiming credits the user's personal account.
public struct AICreditGift: Codable, Sendable, Identifiable, Hashable {
    public var id: String
    public var audience: String
    public var appId: String?
    public var title: String
    public var message: String?
    public var amountUnits: String
    public var maxClaims: Int?
    public var claimedCount: Int
    public var remainingClaims: Int?
    public var startsAt: String?
    public var expiresAt: String?
    public var status: String
    public var claimable: Bool?
}

public struct AIGiftClaim: Codable, Sendable, Hashable {
    public var id: String
    public var giftId: String
    public var amountUnits: String
    public var ledgerId: String?
    public var claimedAt: String?
}

public struct AIGiftsResponse: Codable, Sendable {
    public var gifts: [AICreditGift]
    public var claimed: [AIGiftClaim]
}

public struct AIGiftClaimResult: Codable, Sendable {
    public var gift: AICreditGift
    public var claim: AIGiftClaim
    public var applied: Bool
    public var balanceUnits: String
    public var scope: String?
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

public struct AIApiKey: Decodable, Sendable, Identifiable, Hashable {
    public var id: String
    public var name: String
    public var appId: String
    public var appName: String
    public var prefix: String
    public var createdAt: String
    public var lastUsedAt: String?
    public var expiresAt: String?
}

public struct AIApiKeyApp: Decodable, Sendable, Identifiable, Hashable {
    public var id: String
    public var name: String

    public init(id: String, name: String) {
        self.id = id
        self.name = name
    }
}

public struct AIApiKeyList: Decodable, Sendable {
    public var keys: [AIApiKey]
    public var availableApps: [AIApiKeyApp]
}

public struct AICreatedApiKey: Decodable, Sendable {
    public var key: AIApiKey
    public var apiKey: String
}

public enum AIConfig {
    public static let baseURL = URL(string: "https://api.bitdigo.com")!
    public static let appId = "pocketzap"
    /// Set when the platform enables `REQUIRE_APP_KEYS`; inject at build time.
    public static let appKey = ""
    public static let requestTimeout: TimeInterval = 60
    public static let refreshSkew: TimeInterval = 30

    /// Store builds hide the Lightning credit top-up flow: the App Store and
    /// Google Play require their own billing for in-app digital goods.
    /// `package-ios.sh` sets `PZ_STORE_BUILD=YES` for App Store archives.
    public static var isStoreBuild: Bool {
        let value = Bundle.main.object(forInfoDictionaryKey: "PZStoreBuild")
        if let flag = value as? Bool { return flag }
        if let text = value as? String {
            return ["YES", "TRUE", "1"].contains(text.uppercased())
        }
        return false
    }
}
