import Foundation
import CryptoKit
import AppSecurity
import RustBridge

private struct AIEnvelope<T: Decodable>: Decodable {
    var data: T
}

private struct AIChallenge: Decodable {
    var challenge: String
    var expiresAt: String?
}

private struct AIChallengeRequest: Encodable {
    var appId: String
}

private struct AIVerifyResponse: Decodable {
    var tokens: AITokens
}

private struct AIErrorBody: Decodable {
    var code: String
    var message: String
}

private struct AIErrorEnvelope: Decodable {
    var error: AIErrorBody
    var requestId: String?
}

private struct AIChatRequest: Encodable {
    var messages: [AIChatMessage]
    var lang: String
    var toolNames: [String]
    var context: String?
    var zeroRetention: Bool
    var saveSession: Bool
}

private struct AIVerifyRequest: Encodable {
    var event: SignedNostrEventDTO
    var appId: String
}

private struct AIRefreshRequest: Encodable { var refreshToken: String }

private struct StoredAISession: Codable, Sendable {
    var refreshToken: String
    var refreshExpiresAt: TimeInterval
}

/// Decodes values that may arrive as strings, integers or floats
/// (the gateway catalog uses numbers, older payloads used strings).
private struct FlexibleString: Decodable {
    let value: String

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        if let string = try? container.decode(String.self) {
            value = string
            return
        }
        if let int = try? container.decode(Int64.self) {
            value = String(int)
            return
        }
        if let double = try? container.decode(Double.self) {
            value = double.rounded() == double ? String(Int64(double)) : String(double)
            return
        }
        if let bool = try? container.decode(Bool.self) {
            value = bool ? "true" : "false"
            return
        }
        throw DecodingError.typeMismatch(
            String.self,
            .init(codingPath: decoder.codingPath, debugDescription: "Expected string or number")
        )
    }
}

private struct AIBalanceRaw: Decodable {
    var balanceUnits: FlexibleString?
    var available: FlexibleString?
    var reserved: FlexibleString?
    var accountId: String?
    var walletId: String?
    var scope: String?
}

private struct AICreditPackRaw: Decodable {
    var id: String
    var label: String?
    var credits: FlexibleString?
    var prices: [String: FlexibleString]?
}

private struct AIGiftRaw: Decodable {
    var id: String?
    var title: String?
    var description: String?
    var message: String?
    var credits: FlexibleString?
    var amountUnits: FlexibleString?
    var audience: String?
    var targetType: String?
    var appId: String?
    var targetAppId: String?
    var maxClaims: Int?
    var claimedCount: Int?
    var claimsCount: Int?
    var remainingClaims: Int?
    var startsAt: String?
    var expiresAt: String?
    var status: String?
    var claimable: Bool?
    var revokedAt: String?
}

private struct AIGiftClaimRaw: Decodable {
    var id: String?
    var giftId: String?
    var credits: FlexibleString?
    var amountUnits: FlexibleString?
    var creditGrantId: String?
    var ledgerId: String?
    var claimedAt: String?
}

private struct AIGiftsRaw: Decodable {
    var gifts: [AIGiftRaw]?
    var claimed: [AIGiftRaw]?
}

private struct AIGiftClaimResultRaw: Decodable {
    var gift: AIGiftRaw?
    var claim: AIGiftClaimRaw?
    var applied: Bool?
    var scope: String?
    var balanceUnits: FlexibleString?
}

private struct AIInvoiceRaw: Decodable {
    var id: String
    var paymentRail: String?
    var provider: String?
    var currency: String?
    var amountMinor: FlexibleString?
    var creditsToGrant: FlexibleString?
    var externalRef: String?
    var paymentUrl: String?
    var qrString: String?
    var status: String?
    var paidAt: String?
    var expiresAt: String?
    var createdAt: String?
}

private struct AICheckoutSessionRaw: Decodable {
    var sessionId: String?
    var provider: String?
    var rail: String?
    var status: String?
    var paymentUrl: String?
    var qrString: String?
    var expiresAt: String?
}

private struct AICheckoutRaw: Decodable {
    var invoice: AIInvoiceRaw
    var session: AICheckoutSessionRaw?
}

private struct AIWorkspaceRaw: Decodable {
    var id: String
    var slug: String?
    var name: String?
    var role: String?
}

private struct AIApiKeyRecordRaw: Decodable {
    var id: String
    var name: String
    var appId: String?
    var appName: String?
    var prefix: String?
    var createdAt: String?
    var lastUsedAt: String?
    var expiresAt: String?
}

private struct AIApiKeyCreatedRaw: Decodable {
    var id: String
    var name: String
    var appId: String?
    var appName: String?
    var prefix: String?
    var createdAt: String?
    var lastUsedAt: String?
    var expiresAt: String?
    var key: String
}

/// Nostr-authenticated client for the Bitdigo Platform gateway
/// (`https://api.bitdigo.com`).
///
/// The access token lives only in memory. The refresh token is stored as a
/// generic password in the platform vault supplied by the app (Keychain on
/// Apple platforms). All requests are scoped to `X-App-Id: pocketzap`.
/// Gateway envelopes (`{ status, data }`) are unwrapped and normalized to the
/// flat response types used by PocketZap's UI.
@MainActor
public final class AIClient {
    public static let toolNames = [
        "get_monthly_budget_status",
        "get_spending_by_category",
        "get_zap_summary",
        "search_journal_notes",
        "propose_transaction",
    ]

    private static let workspaceDefaultsKey = "pocketzap.aiWorkspaceId"

    private let model: AppModel
    private let vault: any SecretKeyVault
    private var accessToken: String?
    private var accessExpiresAt: TimeInterval = 0
    private var refreshToken: String?
    private var refreshExpiresAt: TimeInterval = 0
    private var pendingLogin: Task<String, Error>?

    public init(model: AppModel, vault: any SecretKeyVault) {
        self.model = model
        self.vault = vault
        if let raw = try? vault.loadAISession(),
           let data = raw.data(using: .utf8),
           let stored = try? JSONDecoder().decode(StoredAISession.self, from: data) {
            refreshToken = stored.refreshToken
            refreshExpiresAt = stored.refreshExpiresAt
        }
    }

    public var hasSession: Bool {
        if let accessToken, !accessToken.isEmpty, Date().timeIntervalSince1970 < accessExpiresAt {
            return true
        }
        return refreshToken != nil && Date().timeIntervalSince1970 < refreshExpiresAt
    }

    public func clear() {
        accessToken = nil
        accessExpiresAt = 0
        refreshToken = nil
        refreshExpiresAt = 0
        pendingLogin?.cancel()
        pendingLogin = nil
        UserDefaults.standard.removeObject(forKey: Self.workspaceDefaultsKey)
        try? vault.wipeAISession()
    }

    /// Revoke the refresh session server-side, then clear local credentials.
    /// Best effort: local state is always cleared, even when offline.
    public func logout() async {
        if let refreshToken {
            var request = URLRequest(
                url: AIConfig.baseURL.appendingPathComponent("/v1/auth/logout")
            )
            request.httpMethod = "POST"
            request.timeoutInterval = AIConfig.requestTimeout
            request.setValue(AIConfig.appId, forHTTPHeaderField: "X-App-Id")
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            if !AIConfig.appKey.isEmpty {
                request.setValue(AIConfig.appKey, forHTTPHeaderField: "X-App-Key")
            }
            request.httpBody = try? JSONEncoder().encode(
                AIRefreshRequest(refreshToken: refreshToken)
            )
            _ = try? await URLSession.shared.data(for: request)
        }
        clear()
    }

    // MARK: - Auth

    private func ensureAccessToken(force: Bool = false) async throws -> String {
        if !force, let accessToken, Date().timeIntervalSince1970 < accessExpiresAt {
            return accessToken
        }
        if let pendingLogin { return try await pendingLogin.value }

        let task = Task<String, Error> { [weak self] in
            guard let self else { throw AIError.invalidResponse("Session unavailable") }
            if let refreshToken, Date().timeIntervalSince1970 < refreshExpiresAt {
                do {
                    return try await self.refresh(refreshToken)
                } catch {
                    self.clear()
                }
            }
            return try await self.login()
        }
        pendingLogin = task
        defer { pendingLogin = nil }
        return try await task.value
    }

    private func login() async throws -> String {
        let challengeBody = try JSONEncoder().encode(
            AIChallengeRequest(appId: AIConfig.appId)
        )
        let challengeEnvelope: AIEnvelope<AIChallenge> = try await request(
            path: "/v1/auth/challenge",
            method: "POST",
            body: challengeBody,
            authenticated: false
        )
        let challenge = challengeEnvelope.data

        let signed = try await model.signEvent(
            kind: 22242,
            createdAt: Int64(Date().timeIntervalSince1970),
            tags: [
                ["challenge", challenge.challenge],
                ["domain", AIConfig.baseURL.host ?? "api.bitdigo.com"],
            ],
            content: "Sign in to Bitdigo AI"
        )

        let verify = AIVerifyRequest(
            event: signed,
            appId: AIConfig.appId
        )
        let verified: AIEnvelope<AIVerifyResponse> = try await request(
            path: "/v1/auth/verify",
            method: "POST",
            body: try JSONEncoder().encode(verify),
            authenticated: false
        )
        return accept(verified.data.tokens)
    }

    private func refresh(_ token: String) async throws -> String {
        let body = try JSONEncoder().encode(AIRefreshRequest(refreshToken: token))
        let refreshed: AIEnvelope<AITokens> = try await request(
            path: "/v1/auth/refresh",
            method: "POST",
            body: body,
            authenticated: false
        )
        return accept(refreshed.data)
    }

    @discardableResult
    private func accept(_ tokens: AITokens) -> String {
        accessToken = tokens.accessToken
        accessExpiresAt = Date().timeIntervalSince1970 + max(0, TimeInterval(tokens.accessExpiresIn)) - AIConfig.refreshSkew
        refreshToken = tokens.refreshToken
        refreshExpiresAt = Date().timeIntervalSince1970 + TimeInterval(tokens.refreshExpiresIn)
        if let data = try? JSONEncoder().encode(
            StoredAISession(refreshToken: tokens.refreshToken, refreshExpiresAt: refreshExpiresAt)
        ), let raw = String(data: data, encoding: .utf8) {
            try? vault.saveAISession(raw)
        }
        return tokens.accessToken
    }

    // MARK: - Personal API keys (CLI tools)

    /// OpenAI-compatible base URL for external CLI configuration.
    public var apiKeyBaseURL: String {
        var base = AIConfig.baseURL.absoluteString
        while base.hasSuffix("/") { base.removeLast() }
        return base.hasSuffix("/v1") ? base : "\(base)/v1"
    }

    /// Resolve (or create) the workspace that owns PocketZap API keys.
    private func ensureWorkspaceId() async throws -> String {
        if let existing = UserDefaults.standard.string(forKey: Self.workspaceDefaultsKey),
           !existing.isEmpty {
            return existing
        }
        let listEnvelope: AIEnvelope<[AIWorkspaceRaw]> = try await request(
            path: "/v1/workspaces",
            body: nil,
            includeWorkspace: false
        )
        let owned = listEnvelope.data.filter { $0.role == nil || $0.role == "owner" }
        var chosen = owned.first(where: { ($0.slug ?? "").hasPrefix("personal-") }) ?? owned.first
        if chosen == nil {
            let body = try JSONSerialization.data(withJSONObject: ["name": "Personal"])
            let created: AIEnvelope<AIWorkspaceRaw> = try await request(
                path: "/v1/workspaces",
                method: "POST",
                body: body,
                includeWorkspace: false
            )
            chosen = created.data
        }
        guard let id = chosen?.id, !id.isEmpty else {
            throw AIError.invalidResponse("AI service returned no workspace")
        }
        UserDefaults.standard.set(id, forKey: Self.workspaceDefaultsKey)
        return id
    }

    public func listApiKeys() async throws -> AIApiKeyList {
        _ = try await ensureWorkspaceId()
        let envelope: AIEnvelope<[AIApiKeyRecordRaw]> = try await request(
            path: "/v1/keys",
            body: nil
        )
        return AIApiKeyList(
            keys: envelope.data.map { self.mapApiKey($0) },
            availableApps: [AIApiKeyApp(id: AIConfig.appId, name: "PocketZap")]
        )
    }

    public func createApiKey(
        name: String,
        appId _: String,
        expiresInDays: Int? = nil
    ) async throws -> AICreatedApiKey {
        _ = try await ensureWorkspaceId()
        var payload: [String: Any] = [
            "name": name.trimmingCharacters(in: .whitespacesAndNewlines),
            "scopes": ["ai:read", "ai:agents"],
            "env": "live",
        ]
        if let days = expiresInDays, days > 0 {
            let expiresAt = Date().addingTimeInterval(TimeInterval(days) * 86_400)
            payload["expiresAt"] = ISO8601DateFormatter().string(from: expiresAt)
        }
        let data = try JSONSerialization.data(withJSONObject: payload)
        let envelope: AIEnvelope<AIApiKeyCreatedRaw> = try await request(
            path: "/v1/keys",
            method: "POST",
            body: data
        )
        return AICreatedApiKey(key: mapApiKey(envelope.data), apiKey: envelope.data.key)
    }

    public func revokeApiKey(id: String) async throws {
        _ = try await ensureWorkspaceId()
        let encoded = id.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? id
        _ = try await send(
            path: "/v1/keys/\(encoded)",
            method: "DELETE",
            body: nil,
            authenticated: true,
            includeWorkspace: true
        )
    }

    private func mapApiKey(_ raw: AIApiKeyRecordRaw) -> AIApiKey {
        let appId = raw.appId ?? AIConfig.appId
        return AIApiKey(
            id: raw.id,
            name: raw.name,
            appId: appId,
            appName: raw.appName ?? Self.appDisplayName(appId),
            prefix: raw.prefix ?? "",
            createdAt: raw.createdAt ?? "",
            lastUsedAt: raw.lastUsedAt,
            expiresAt: raw.expiresAt
        )
    }

    private func mapApiKey(_ raw: AIApiKeyCreatedRaw) -> AIApiKey {
        let appId = raw.appId ?? AIConfig.appId
        return AIApiKey(
            id: raw.id,
            name: raw.name,
            appId: appId,
            appName: raw.appName ?? Self.appDisplayName(appId),
            prefix: raw.prefix ?? "",
            createdAt: raw.createdAt ?? "",
            lastUsedAt: raw.lastUsedAt,
            expiresAt: raw.expiresAt
        )
    }

    private static func appDisplayName(_ appId: String) -> String {
        switch appId {
        case "pocketzap": return "PocketZap"
        case "cli": return "Bitdigo CLI"
        default: return appId.isEmpty ? "Bitdigo" : appId
        }
    }

    // MARK: - HTTP

    private func request<Response: Decodable>(
        path: String,
        method: String = "GET",
        body: Data?,
        authenticated: Bool = true,
        includeWorkspace: Bool = true
    ) async throws -> Response {
        let response = try await send(
            path: path,
            method: method,
            body: body,
            authenticated: authenticated,
            includeWorkspace: includeWorkspace
        )
        guard !response.data.isEmpty else {
            throw AIError.invalidResponse("Empty response from AI service")
        }
        return try JSONDecoder().decode(Response.self, from: response.data)
    }

    private func send(
        path: String,
        method: String,
        body: Data?,
        authenticated: Bool,
        includeWorkspace: Bool = true,
        retry: Bool = false
    ) async throws -> (data: Data, response: HTTPURLResponse) {
        var request = URLRequest(url: AIConfig.baseURL.appendingPathComponent(path))
        request.httpMethod = method
        request.timeoutInterval = AIConfig.requestTimeout
        request.setValue(AIConfig.appId, forHTTPHeaderField: "X-App-Id")
        if !AIConfig.appKey.isEmpty {
            request.setValue(AIConfig.appKey, forHTTPHeaderField: "X-App-Key")
        }
        if body != nil { request.setValue("application/json", forHTTPHeaderField: "Content-Type") }
        request.httpBody = body
        if authenticated {
            let token = try await ensureAccessToken()
            request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
            if includeWorkspace,
               let workspace = UserDefaults.standard.string(forKey: Self.workspaceDefaultsKey),
               !workspace.isEmpty {
                request.setValue(workspace, forHTTPHeaderField: "X-Workspace-Id")
            }
        }

        let (data, raw) = try await URLSession.shared.data(for: request)
        guard let http = raw as? HTTPURLResponse else {
            throw AIError.invalidResponse("AI service returned no HTTP response")
        }
        if http.statusCode == 401, authenticated, !retry {
            _ = try await ensureAccessToken(force: true)
            return try await send(
                path: path,
                method: method,
                body: body,
                authenticated: authenticated,
                includeWorkspace: includeWorkspace,
                retry: true
            )
        }
        guard (200..<300).contains(http.statusCode) else {
            throw mapError(data: data, status: http.statusCode)
        }
        return (data, http)
    }

    private func mapError(data: Data, status: Int) -> AIError {
        if let envelope = try? JSONDecoder().decode(AIErrorEnvelope.self, from: data) {
            return .http(status: status, code: envelope.error.code, message: envelope.error.message)
        }
        return .http(status: status, code: "ai_error", message: "AI request failed (\(status))")
    }

    // MARK: - Chat (SSE)

    public func chat(
        messages: [AIChatMessage],
        lang: String,
        context: String,
        onDelta: @escaping (String) -> Void
    ) async throws -> AIChatResult {
        var request = URLRequest(url: AIConfig.baseURL.appendingPathComponent("/v1/ai/chat"))
        request.httpMethod = "POST"
        request.timeoutInterval = 120
        request.setValue(AIConfig.appId, forHTTPHeaderField: "X-App-Id")
        if !AIConfig.appKey.isEmpty {
            request.setValue(AIConfig.appKey, forHTTPHeaderField: "X-App-Key")
        }
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("text/event-stream", forHTTPHeaderField: "Accept")
        let token = try await ensureAccessToken()
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        request.httpBody = try JSONEncoder().encode(
            AIChatRequest(
                messages: messages,
                lang: lang,
                toolNames: Self.toolNames,
                context: context,
                zeroRetention: true,
                saveSession: false
            )
        )

        let (bytes, raw) = try await URLSession.shared.bytes(for: request)
        guard let http = raw as? HTTPURLResponse else {
            throw AIError.invalidResponse("AI stream returned no HTTP response")
        }
        guard (200..<300).contains(http.statusCode) else {
            var data = Data()
            for try await byte in bytes { data.append(byte) }
            throw mapError(data: data, status: http.statusCode)
        }

        var result = AIChatResult(text: "", toolCalls: [], usage: [:], sessionId: nil)
        var event = "message"
        var dataLines: [String] = []

        func consume() throws {
            defer {
                event = "message"
                dataLines.removeAll(keepingCapacity: true)
            }
            guard !dataLines.isEmpty else { return }
            let payload = dataLines.joined(separator: "\n")
            guard let json = try? JSONSerialization.jsonObject(with: Data(payload.utf8)) as? [String: Any] else {
                return
            }
            switch event {
            case "delta":
                let text = json["text"] as? String ?? ""
                result.text += text
                onDelta(text)
            case "tool_call":
                result.toolCalls.append(
                    AIToolCall(
                        id: json["id"] as? String ?? "",
                        name: json["name"] as? String ?? "",
                        arguments: json["arguments"] as? String ?? ""
                    )
                )
            case "usage":
                for (key, value) in json {
                    if let string = value as? String { result.usage[key] = string }
                    else if let number = value as? NSNumber { result.usage[key] = number.stringValue }
                }
            case "session":
                result.sessionId = json["sessionId"] as? String
            case "error":
                throw AIError.http(
                    status: 502,
                    code: json["code"] as? String ?? "provider_error",
                    message: json["message"] as? String ?? "AI chat failed"
                )
            default:
                break
            }
        }

        // `URLSession.AsyncBytes.lines` does not reliably surface the blank
        // separator lines that delimit SSE events (it drops them), so also flush
        // the pending event whenever a new `event:` line starts. Without this
        // every event is coalesced and never parsed, leaving an empty reply.
        for try await line in bytes.lines {
            if line.isEmpty {
                try consume()
            } else if line.hasPrefix("event:") {
                try consume()
                event = String(line.dropFirst(6)).trimmingCharacters(in: .whitespaces)
            } else if line.hasPrefix("data:") {
                dataLines.append(String(line.dropFirst(5)).trimmingCharacters(in: .whitespaces))
            }
        }
        try consume()
        return result
    }

    // MARK: - Billing

    public func balance() async throws -> AIBalance {
        let envelope: AIEnvelope<AIBalanceRaw> = try await request(
            path: "/v1/credits/balance",
            method: "GET",
            body: nil
        )
        let raw = envelope.data
        let units = raw.balanceUnits?.value ?? raw.available?.value ?? "0"
        return AIBalance(
            balanceUnits: units,
            accountId: raw.accountId ?? raw.walletId,
            scope: raw.scope
        )
    }

    public func packs() async throws -> [AICreditPack] {
        let envelope: AIEnvelope<[AICreditPackRaw]> = try await request(
            path: "/v1/billing/packs",
            method: "GET",
            body: nil
        )
        return envelope.data.map { raw in
            AICreditPack(
                id: raw.id,
                label: raw.label ?? raw.id,
                credits: raw.credits?.value ?? "0",
                prices: (raw.prices ?? [:]).mapValues(\.value)
            )
        }
    }

    /// Claimable gifts for this user/app.
    public func gifts() async throws -> [AICreditGift] {
        let envelope: AIEnvelope<AIGiftsRaw> = try await request(
            path: "/v1/billing/gifts",
            method: "GET",
            body: nil
        )
        return (envelope.data.gifts ?? []).map { self.mapGift($0) }
    }

    /// Claim one gift; the service credits the personal account exactly once.
    public func claimGift(id: String) async throws -> AIGiftClaimResult {
        let encoded = id.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? id
        let envelope: AIEnvelope<AIGiftClaimResultRaw> = try await request(
            path: "/v1/billing/gifts/\(encoded)/claim",
            method: "POST",
            body: nil
        )
        let raw = envelope.data
        let refreshed = try? await balance()
        return AIGiftClaimResult(
            gift: mapGift(raw.gift),
            claim: mapGiftClaim(raw.claim),
            applied: raw.applied ?? false,
            balanceUnits: raw.balanceUnits?.value ?? refreshed?.balanceUnits ?? "0",
            scope: raw.scope
        )
    }

    public func createLightningTopup(packId: String) async throws -> AITopupResponse {
        let payload: [String: Any] = [
            "rail": "bitos_pay",
            "currency": "SAT",
            "packId": packId,
            "idempotencyKey": UUID().uuidString.lowercased(),
        ]
        let body = try JSONSerialization.data(withJSONObject: payload)
        let envelope: AIEnvelope<AICheckoutRaw> = try await request(
            path: "/v1/billing/checkout",
            method: "POST",
            body: body
        )
        let order = mapOrder(invoice: envelope.data.invoice, session: envelope.data.session)
        let invoiceText =
            envelope.data.session?.qrString
            ?? envelope.data.invoice.qrString
            ?? envelope.data.invoice.paymentUrl
            ?? envelope.data.session?.paymentUrl
            ?? ""
        return AITopupResponse(order: order, invoice: invoiceText, provider: order.provider)
    }

    public func order(id: String) async throws -> AIOrder {
        let encoded = id.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? id
        let envelope: AIEnvelope<AIInvoiceRaw> = try await request(
            path: "/v1/billing/invoices/\(encoded)",
            method: "GET",
            body: nil
        )
        return mapOrder(invoice: envelope.data)
    }

    private func mapOrder(invoice: AIInvoiceRaw, session: AICheckoutSessionRaw? = nil) -> AIOrder {
        let payment =
            session?.qrString
            ?? invoice.qrString
            ?? session?.paymentUrl
            ?? invoice.paymentUrl
        return AIOrder(
            id: invoice.id,
            rail: invoice.paymentRail ?? session?.rail ?? "bitos_pay",
            provider: invoice.provider ?? session?.provider ?? "",
            currency: invoice.currency ?? "SAT",
            amountMinor: invoice.amountMinor?.value ?? "0",
            creditsToGrant: invoice.creditsToGrant?.value ?? "0",
            externalRef: invoice.externalRef ?? session?.sessionId ?? "",
            qrOrInvoice: payment,
            status: Self.normalizeInvoiceStatus(invoice.status ?? session?.status),
            paidAt: invoice.paidAt,
            expiresAt: invoice.expiresAt ?? session?.expiresAt ?? "",
            createdAt: invoice.createdAt ?? ""
        )
    }

    private static func normalizeInvoiceStatus(_ status: String?) -> String {
        let value = (status ?? "pending").lowercased()
        if value == "manual_review" { return "pending" }
        return ["pending", "paid", "failed", "expired"].contains(value) ? value : "pending"
    }

    private func mapGift(_ raw: AIGiftRaw?) -> AICreditGift {
        let claimedCount = raw?.claimedCount ?? raw?.claimsCount ?? 0
        let maxClaims = raw?.maxClaims
        return AICreditGift(
            id: raw?.id ?? "",
            audience: raw?.audience ?? raw?.targetType ?? "all",
            appId: raw?.appId ?? raw?.targetAppId,
            title: raw?.title ?? "",
            message: raw?.message ?? raw?.description,
            amountUnits: raw?.amountUnits?.value ?? raw?.credits?.value ?? "0",
            maxClaims: maxClaims,
            claimedCount: claimedCount,
            remainingClaims: raw?.remainingClaims
                ?? maxClaims.map { max(0, $0 - claimedCount) },
            startsAt: raw?.startsAt,
            expiresAt: raw?.expiresAt,
            status: raw?.status ?? (raw?.revokedAt != nil ? "revoked" : "active"),
            claimable: raw?.claimable ?? true
        )
    }

    private func mapGiftClaim(_ raw: AIGiftClaimRaw?) -> AIGiftClaim {
        AIGiftClaim(
            id: raw?.id ?? "",
            giftId: raw?.giftId ?? "",
            amountUnits: raw?.amountUnits?.value ?? raw?.credits?.value ?? "0",
            ledgerId: raw?.ledgerId ?? raw?.creditGrantId,
            claimedAt: raw?.claimedAt
        )
    }

    /// Poll the order until it reaches a terminal state. Transient network errors
    /// (e.g. when iOS suspends the app while the user switches to a Lightning wallet)
    /// are ignored so polling resumes automatically when returning to the app.
    public func waitForPayment(orderId: String, timeout: TimeInterval = 900) async throws -> AIOrder {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            try Task.checkCancellation()
            do {
                let order = try await order(id: orderId)
                if ["paid", "expired", "failed"].contains(order.status) { return order }
            } catch is CancellationError {
                throw CancellationError()
            } catch let error as AIError {
                if case .http(let status, _, _) = error, status == 404 || status == 403 {
                    throw error
                }
                // Transient server/auth error: keep polling.
            } catch {
                // Transient network / background suspension error: keep polling.
            }
            try await Task.sleep(for: .seconds(3))
        }
        throw AIError.invalidResponse("Timed out waiting for payment")
    }

    // MARK: - NIP-98

    /// Optional NIP-98 authorization header for stateless calls.
    public func nip98Header(path: String, method: String = "POST", body: Data = Data()) async throws -> String {
        let url = AIConfig.baseURL.appendingPathComponent(path)
        let payloadHash = body.isEmpty ? "" : SHA256.hash(data: body).map { String(format: "%02x", $0) }.joined()
        var tags = [["u", url.absoluteString], ["method", method.uppercased()]]
        if !payloadHash.isEmpty { tags.append(["payload", payloadHash]) }
        let signed = try await model.signEvent(
            kind: 27235,
            createdAt: Int64(Date().timeIntervalSince1970),
            tags: tags,
            content: ""
        )
        let encoded = try JSONEncoder().encode(signed)
        return "Nostr \(encoded.base64EncodedString())"
    }
}
