import Foundation
import Observation
import AppSecurity
import RustBridge
import AICore

@MainActor
@Observable
public final class AIAssistantModel {
    public enum Role: String, Sendable {
        case user, assistant, tool, proposal
    }

    public struct ChatItem: Identifiable, Sendable {
        public var id = UUID()
        public var role: Role
        public var text: String = ""
        public var toolName: String?
        public var draft: AITransactionDraft?
        public var isStreaming = false
        public var saved = false
        public var imageDataURL: String?
    }

    public enum TopupPhase: Sendable {
        case idle, creating, pending, paid, expired, failed
    }

    public private(set) var messages: [ChatItem] = []
    public private(set) var isBusy = false
    public private(set) var balanceUnits: String?
    public private(set) var packs: [AICreditPack] = []
    public private(set) var packsLoading = false
    public private(set) var packsError: String?
    public private(set) var gifts: [AICreditGift] = []
    public private(set) var giftsLoading = false
    public private(set) var claimingGiftID: String?
    public private(set) var giftNotice: String?
    public private(set) var selectedPack: AICreditPack?
    public private(set) var topupOrderId: String?
    public private(set) var topupInvoice: String?
    public private(set) var topupStatus: String?
    public private(set) var topupPhase: TopupPhase = .idle
    public private(set) var checkingPayment = false
    public var errorMessage: String?
    public var showTopup = false

    public let appModel: AppModel
    private let client: AIClient
    private var history: [AIChatMessage] = []
    private var chatTask: Task<Void, Never>?
    private var paymentTask: Task<Void, Never>?

    public init(model: AppModel, vault: any SecretKeyVault) {
        self.appModel = model
        self.client = AIClient(model: model, vault: vault)
    }

    public var isConnected: Bool {
        client.hasSession
    }

    public var hasMessages: Bool {
        !messages.isEmpty
    }

    public func load() async {
        guard appModel.authenticated else { return }
        if client.hasSession {
            await refreshBalance()
        }
        if packs.isEmpty {
            packs = (try? await client.packs()) ?? []
        }
    }

    public func refreshBalance() async {
        guard appModel.authenticated else { return }
        do {
            let balance = try await client.balance()
            balanceUnits = balance.balanceUnits
        } catch {
            // Balance is supplementary; keep the chat usable when it fails.
            if let aiError = error as? AIError, aiError.isPaymentRequired {
                balanceUnits = "0"
            }
        }
    }

    public func clearSession() {
        chatTask?.cancel()
        paymentTask?.cancel()
        // Best effort server-side revoke; local state clears when it completes.
        Task { await client.logout() }
        history.removeAll()
        messages.removeAll()
        balanceUnits = nil
        topupInvoice = nil
        topupStatus = nil
        showTopup = false
    }

    public func send(_ text: String, imageDataURL: String? = nil) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let prompt = trimmed.isEmpty && imageDataURL != nil
            ? "What can you tell me from this image?"
            : trimmed
        guard !prompt.isEmpty, !isBusy, appModel.authenticated else { return }

        errorMessage = nil
        messages.append(ChatItem(role: .user, text: prompt, imageDataURL: imageDataURL))
        history.append(
            AIChatMessage(role: "user", content: prompt, imageDataURL: imageDataURL)
        )
        isBusy = true

        chatTask = Task { [weak self] in
            await self?.runConversation()
        }
    }

    public func stop() {
        chatTask?.cancel()
        chatTask = nil
        isBusy = false
    }

    public func newChat() {
        chatTask?.cancel()
        chatTask = nil
        isBusy = false
        history.removeAll()
        messages.removeAll()
        errorMessage = nil
    }

    public func saveProposal(_ item: ChatItem) async {
        guard let draft = item.draft,
              let index = messages.firstIndex(where: { $0.id == item.id })
        else { return }
        let amount = Double(draft.amount) ?? 0
        guard amount > 0 else { return }

        let unit = draft.currency.uppercased() == "SAT" ? "SATS" : draft.currency.uppercased()
        let matchedAccount = appModel.accounts.first(where: { $0.currency.uppercased() == unit && $0.isDefault })
            ?? appModel.accounts.first(where: { $0.currency.uppercased() == unit })
        let resolvedCategory: String? = {
            guard let raw = draft.category?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty else {
                return nil
            }
            let lower = raw.lowercased()
            return appModel.categories.first(where: {
                ($0.id.lowercased() == lower || $0.name.lowercased() == lower)
                    && ($0.type == "expense" || $0.type == "both")
            })?.id
        }()
        let occurredMs: Int64 = {
            guard let raw = draft.occurredAt?.trimmingCharacters(in: .whitespacesAndNewlines), !raw.isEmpty else {
                return Int64(Date().timeIntervalSince1970 * 1000)
            }
            let iso = ISO8601DateFormatter()
            iso.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
            if let date = iso.date(from: raw) ?? ISO8601DateFormatter().date(from: raw) {
                return Int64(date.timeIntervalSince1970 * 1000)
            }
            let df = DateFormatter()
            df.locale = Locale(identifier: "en_US_POSIX")
            df.dateFormat = "yyyy-MM-dd"
            if let date = df.date(from: String(raw.prefix(10))) {
                return Int64(date.timeIntervalSince1970 * 1000)
            }
            return Int64(Date().timeIntervalSince1970 * 1000)
        }()

        let tx = TransactionDTO(
            owner: appModel.owner,
            type: "expense",
            amount: amount,
            unit: unit,
            description: draft.note,
            category: resolvedCategory,
            accountId: matchedAccount?.id,
            createdAt: occurredMs
        )
        if await appModel.saveTransaction(tx) {
            messages[index].saved = true
            messages[index].text = "Saved as an expense."
        }
    }

    public func discardProposal(_ item: ChatItem) {
        guard let index = messages.firstIndex(where: { $0.id == item.id }) else { return }
        messages.remove(at: index)
    }

    // MARK: - Billing

    public func loadTopup() async {
        paymentTask?.cancel()
        showTopup = true
        selectedPack = nil
        topupOrderId = nil
        topupInvoice = nil
        topupStatus = nil
        topupPhase = .idle
        checkingPayment = false
        errorMessage = nil
        giftNotice = nil
        if packs.isEmpty {
            await fetchPacks()
        }
        await fetchGifts()
        await refreshBalance()
    }

    public func retryLoadPacks() async {
        await fetchPacks()
        await fetchGifts()
        await refreshBalance()
    }

    private func fetchPacks() async {
        packsLoading = true
        packsError = nil
        do {
            packs = try await client.packs()
            packsLoading = false
        } catch {
            packsLoading = false
            packsError = error.localizedDescription
        }
    }

    /// Gifts are additive; a failure must not block top-ups.
    private func fetchGifts() async {
        giftsLoading = true
        do {
            gifts = try await client.gifts()
        } catch {
            // Keep the pack flow usable when the gifts endpoint is unavailable.
        }
        giftsLoading = false
    }

    public func retryLoadGifts() async {
        await fetchGifts()
    }

    public func claimGift(_ gift: AICreditGift) async {
        guard claimingGiftID == nil else { return }
        claimingGiftID = gift.id
        giftNotice = nil
        errorMessage = nil
        do {
            let result = try await client.claimGift(id: gift.id)
            gifts.removeAll { $0.id == gift.id }
            balanceUnits = result.balanceUnits
            giftNotice = result.applied
                ? "Gift claimed — \(Self.formatCredits(result.claim.amountUnits)) credits added."
                : "Gift already claimed."
        } catch {
            errorMessage = error.localizedDescription
        }
        claimingGiftID = nil
    }

    public func backToPacks() {
        paymentTask?.cancel()
        paymentTask = nil
        selectedPack = nil
        topupOrderId = nil
        topupInvoice = nil
        topupStatus = nil
        topupPhase = .idle
        checkingPayment = false
        errorMessage = nil
    }

    public func cancelTopupPolling() {
        paymentTask?.cancel()
        paymentTask = nil
    }

    public func closeTopup() {
        cancelTopupPolling()
        showTopup = false
        giftNotice = nil
    }

    public func createTopup(pack: AICreditPack) async {
        guard topupPhase != .creating else { return }
        do {
            selectedPack = pack
            topupPhase = .creating
            topupStatus = "Creating Lightning invoice…"
            errorMessage = nil
            let result = try await client.createLightningTopup(packId: pack.id)
            topupOrderId = result.order.id
            topupInvoice = result.invoice
            topupPhase = .pending
            topupStatus = "Waiting for payment…"
            startPaymentPolling(orderId: result.order.id)
        } catch {
            selectedPack = nil
            topupPhase = .idle
            topupStatus = nil
            errorMessage = error.localizedDescription
        }
    }

    private func startPaymentPolling(orderId: String) {
        paymentTask?.cancel()
        paymentTask = Task { [weak self] in
            guard let self else { return }
            do {
                let order = try await self.client.waitForPayment(orderId: orderId)
                await self.applyOrderStatus(order.status)
            } catch is CancellationError {
                // Sheet dismissed.
            } catch {
                self.topupPhase = .failed
                self.topupStatus = error.localizedDescription
            }
        }
    }

    public func recheckTopup() async {
        guard let orderId = topupOrderId, !checkingPayment, topupPhase != .paid else { return }
        checkingPayment = true
        defer { checkingPayment = false }
        do {
            let order = try await client.order(id: orderId)
            if ["paid", "expired", "failed"].contains(order.status) {
                paymentTask?.cancel()
                paymentTask = nil
                await applyOrderStatus(order.status)
            } else {
                topupPhase = .pending
                topupStatus = "Waiting for payment…"
                if paymentTask == nil || paymentTask?.isCancelled == true {
                    startPaymentPolling(orderId: orderId)
                }
                await refreshBalance()
            }
        } catch is CancellationError {
            // Ignored.
        } catch {
            topupStatus = error.localizedDescription
        }
    }

    private func applyOrderStatus(_ status: String) async {
        switch status {
        case "paid":
            topupPhase = .paid
            topupStatus = "Paid — credits added"
            await refreshBalance()
        case "expired":
            topupPhase = .expired
            topupStatus = "Invoice expired"
        default:
            topupPhase = .failed
            topupStatus = "Payment failed"
        }
    }

    public static func formatCredits(_ raw: String?) -> String {
        guard let raw, let number = Double(raw) else { return raw ?? "—" }
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.maximumFractionDigits = 0
        return formatter.string(from: NSNumber(value: number)) ?? raw
    }

    // MARK: - Chat loop

    private func runConversation() async {
        defer { isBusy = false }

        for _ in 0..<6 {
            if Task.isCancelled { break }

            let assistantId = UUID()
            messages.append(ChatItem(id: assistantId, role: .assistant, isStreaming: true))

            do {
                let result = try await client.chat(
                    messages: history,
                    lang: currentLanguage(),
                    context: AITools.context()
                ) { [weak self] delta in
                    self?.appendDelta(id: assistantId, text: delta)
                }

                setAssistantText(id: assistantId, text: result.text, streaming: false)

                if result.toolCalls.isEmpty {
                    history.append(AIChatMessage(role: "assistant", content: result.text))
                    await refreshBalanceIfNeeded()
                    return
                }

                if result.text.isEmpty, let index = messages.firstIndex(where: { $0.id == assistantId }) {
                    messages.remove(at: index)
                }

                history.append(
                    AIChatMessage(
                        role: "assistant",
                        content: result.text,
                        toolCalls: result.toolCalls
                    )
                )

                for call in result.toolCalls {
                    let outcome = AITools.execute(
                        name: call.name,
                        arguments: call.arguments,
                        model: appModel
                    )
                    history.append(
                        AIChatMessage(
                            role: "tool",
                            content: outcome.content,
                            toolCallId: call.id,
                            name: call.name
                        )
                    )
                    messages.append(ChatItem(role: .tool, toolName: call.name))
                    if let draft = outcome.proposal {
                        messages.append(ChatItem(role: .proposal, draft: draft))
                    }
                }
            } catch {
                if Task.isCancelled {
                    break
                }
                if let aiError = error as? AIError, aiError.isPaymentRequired {
                    if AIConfig.isStoreBuild {
                        messages.append(
                            ChatItem(role: .assistant, text: "Your AI credits are empty. Try again later.")
                        )
                    } else {
                        messages.append(
                            ChatItem(role: .assistant, text: "Your AI credits are empty. Top up to keep chatting.")
                        )
                        await loadTopup()
                    }
                } else {
                    messages.append(ChatItem(role: .assistant, text: error.localizedDescription))
                }
                return
            }
        }
    }

    private func appendDelta(id: UUID, text: String) {
        guard let index = messages.firstIndex(where: { $0.id == id }) else { return }
        messages[index].text += text
    }

    private func setAssistantText(id: UUID, text: String, streaming: Bool) {
        guard let index = messages.firstIndex(where: { $0.id == id }) else { return }
        messages[index].text = text
        messages[index].isStreaming = streaming
    }

    private func refreshBalanceIfNeeded() async {
        if balanceUnits == nil { await refreshBalance() }
    }

    private func currentLanguage() -> String {
        let code = Locale.current.language.languageCode?.identifier ?? "en"
        return ["lo", "th", "en"].contains(code) ? code : "en"
    }
}
