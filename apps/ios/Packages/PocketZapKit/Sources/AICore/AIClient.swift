import Foundation
import CryptoKit
import AppSecurity
import RustBridge

private struct AIChallenge: Decodable { var challenge: String; var expiresAt: String }
private struct AITokenEnvelope: Decodable { var tokens: AITokens }
private struct AIVerifyResponse: Decodable { var tokens: AITokens }
private struct AIErrorBody: Decodable { var code: String; var message: String }
private struct AIErrorEnvelope: Decodable { var error: AIErrorBody; var requestId: String? }
private struct AIUsage: Decodable {
    var model: String?
    var provider: String?
    var promptTokens: Int?
    var completionTokens: Int?
    var costUnits: String?
    var balanceUnits: String?
}
private struct AIOrderResponse: Decodable { var order: AIOrder }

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
    var challenge: String
    var appId: String
}

private struct AIRefreshRequest: Encodable { var refreshToken: String }
private struct AITopupRequest: Encodable { var packId: String }

private struct StoredAISession: Codable, Sendable {
    var refreshToken: String
    var refreshExpiresAt: TimeInterval
}

/// Nostr-authenticated client for `bdgo-ai-service`.
///
/// The access token lives only in memory. The refresh token is stored as a
/// generic password in the platform vault supplied by the app (Keychain on
/// Apple platforms). All requests are scoped to `X-App-Id: pocketzap`.
@MainActor
public final class AIClient {
    public static let toolNames = [
        "get_monthly_budget_status",
        "get_spending_by_category",
        "get_zap_summary",
        "search_journal_notes",
        "propose_transaction",
    ]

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
        let challenge: AIChallenge = try await request(
            path: "/v1/auth/challenge",
            method: "POST",
            body: nil,
            authenticated: false
        )

        let signed = try await model.signEvent(
            kind: 22242,
            createdAt: Int64(Date().timeIntervalSince1970),
            tags: [
                ["challenge", challenge.challenge],
                ["domain", AIConfig.baseURL.host ?? "ai.bitdigo.com"],
            ],
            content: "Sign in to bdgo-ai-service"
        )

        let verify = AIVerifyRequest(
            event: signed,
            challenge: challenge.challenge,
            appId: AIConfig.appId
        )
        let verified: AIVerifyResponse = try await request(
            path: "/v1/auth/verify",
            method: "POST",
            body: try JSONEncoder().encode(verify),
            authenticated: false
        )
        return accept(verified.tokens)
    }

    private func refresh(_ token: String) async throws -> String {
        let body = try JSONEncoder().encode(AIRefreshRequest(refreshToken: token))
        let refreshed: AITokenEnvelope = try await request(
            path: "/v1/auth/refresh",
            method: "POST",
            body: body,
            authenticated: false
        )
        return accept(refreshed.tokens)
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

    public func listApiKeys() async throws -> AIApiKeyList {
        try await request(
            path: "v1/api-keys",
            body: nil,
            includeWorkspace: false
        )
    }

    public func createApiKey(
        name: String,
        appId: String,
        expiresInDays: Int? = nil
    ) async throws -> AICreatedApiKey {
        struct Body: Encodable {
            let name: String
            let appId: String
            let expiresInDays: Int?
        }
        let data = try JSONEncoder().encode(
            Body(name: name, appId: appId, expiresInDays: expiresInDays)
        )
        return try await request(
            path: "v1/api-keys",
            method: "POST",
            body: data,
            includeWorkspace: false
        )
    }

    public func revokeApiKey(id: String) async throws {
        _ = try await send(
            path: "v1/api-keys/\(id)",
            method: "DELETE",
            body: nil,
            authenticated: true,
            includeWorkspace: false
        )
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
               let workspace = UserDefaults.standard.string(forKey: "pocketzap.aiWorkspaceId"),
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
        try await request(path: "/v1/billing/balance", method: "GET", body: nil)
    }

    public func packs() async throws -> [AICreditPack] {
        let response: AIPacksResponse = try await request(path: "/v1/billing/packs", method: "GET", body: nil)
        return response.packs
    }

    /// Claimable gifts for this user/app.
    public func gifts() async throws -> [AICreditGift] {
        let response: AIGiftsResponse = try await request(
            path: "/v1/billing/gifts",
            method: "GET",
            body: nil
        )
        return response.gifts
    }

    /// Claim one gift; the service credits the personal account exactly once.
    public func claimGift(id: String) async throws -> AIGiftClaimResult {
        let encoded = id.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? id
        return try await request(
            path: "/v1/billing/gifts/\(encoded)/claim",
            method: "POST",
            body: nil
        )
    }

    public func createLightningTopup(packId: String) async throws -> AITopupResponse {
        let body = try JSONEncoder().encode(AITopupRequest(packId: packId))
        return try await request(path: "/v1/billing/topup/lightning", method: "POST", body: body)
    }

    public func order(id: String) async throws -> AIOrder {
        let response: AIOrderResponse = try await request(
            path: "/v1/billing/orders/\(id)",
            method: "GET",
            body: nil
        )
        return response.order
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
