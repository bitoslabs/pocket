package space.bitos.pocketzap.feature.assistant

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.bitos.pocketzap.core.ai.AiChatMessage
import space.bitos.pocketzap.core.ai.AiClient
import space.bitos.pocketzap.core.ai.AiCreditGift
import space.bitos.pocketzap.core.ai.AiCreditPack
import space.bitos.pocketzap.core.ai.AiException
import space.bitos.pocketzap.core.ai.AiToolCall
import space.bitos.pocketzap.core.ai.AiTools
import space.bitos.pocketzap.core.ai.AiTransactionDraft
import space.bitos.pocketzap.core.ai.BuildConfig
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.Transaction
import space.bitos.pocketzap.core.rustbridge.TxTypes
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.security.SecretVault
import space.bitos.pocketzap.core.ui.formatAmount

data class AssistantMessage(
    val id: Long,
    val role: Role,
    val text: String = "",
    val toolName: String? = null,
    val draft: AiTransactionDraft? = null,
    val streaming: Boolean = false,
    val saved: Boolean = false,
    val imageDataUrl: String? = null,
) {
    enum class Role { USER, ASSISTANT, TOOL, PROPOSAL }
}

enum class TopupPhase { IDLE, CREATING, PENDING, PAID, EXPIRED, FAILED }

data class AssistantUiState(
    val authenticated: Boolean = false,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val connected: Boolean = false,
    val messages: List<AssistantMessage> = emptyList(),
    val balance: String? = null,
    val packs: List<AiCreditPack> = emptyList(),
    val packsLoading: Boolean = false,
    val packsError: String? = null,
    val gifts: List<AiCreditGift> = emptyList(),
    val giftsLoading: Boolean = false,
    val claimingGiftId: String? = null,
    val giftNotice: String? = null,
    val showTopup: Boolean = false,
    val selectedPack: AiCreditPack? = null,
    val topupOrderId: String? = null,
    val invoice: String? = null,
    val topupStatus: String? = null,
    val topupPhase: TopupPhase = TopupPhase.IDLE,
    val checkingPayment: Boolean = false,
    val error: String? = null,
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PocketZapRepository()
    private val vault = SecretVault.create(application)
    private val client = AiClient(repository, vault)
    private val tools = AiTools(repository)

    private var nextId = 1L
    private var history = mutableListOf<AiChatMessage>()
    private var chatJob: Job? = null
    private var paymentJob: Job? = null

    var state by mutableStateOf(AssistantUiState())
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val auth = runCatching { repository.authInfo() }.getOrNull()
            state = state.copy(
                authenticated = auth?.authenticated == true,
                loading = false,
                connected = client.hasSession,
                error = if (repository.isCoreAvailable) null else "Local core unavailable",
            )
            if (auth?.authenticated == true) {
                refreshBalance()
                if (client.hasSession) loadPacks()
            }
        }
    }

    fun clearError() {
        state = state.copy(error = null)
    }

    fun refreshBalance() {
        viewModelScope.launch {
            try {
                val balance = client.balance()
                state = state.copy(balance = balance.balanceUnits, connected = true)
            } catch (e: AiException) {
                if (e.isPaymentRequired) state = state.copy(balance = "0")
            } catch (_: Throwable) {
                // Balance is supplementary.
            }
        }
    }

    private suspend fun loadPacks() {
        state = state.copy(packsLoading = true, packsError = null)
        try {
            val loaded = client.packs()
            state = state.copy(packs = loaded, packsLoading = false, packsError = null)
        } catch (t: Throwable) {
            state = state.copy(
                packsLoading = false,
                packsError = t.message ?: "Could not load credit packs",
            )
        }
    }

    fun retryLoadPacks() {
        viewModelScope.launch {
            loadPacks()
            loadGifts()
            refreshBalance()
        }
    }

    /** Gifts are additive; a failure must not block top-ups. */
    private suspend fun loadGifts() {
        state = state.copy(giftsLoading = true)
        try {
            val loaded = client.gifts()
            state = state.copy(gifts = loaded, giftsLoading = false)
        } catch (_: Throwable) {
            state = state.copy(giftsLoading = false)
        }
    }

    fun retryLoadGifts() {
        viewModelScope.launch { loadGifts() }
    }

    fun claimGift(gift: AiCreditGift) {
        if (state.claimingGiftId != null) return
        viewModelScope.launch {
            state = state.copy(claimingGiftId = gift.id, error = null, giftNotice = null)
            try {
                val result = client.claimGift(gift.id)
                state = state.copy(
                    gifts = state.gifts.filterNot { it.id == gift.id },
                    balance = result.balanceUnits,
                    claimingGiftId = null,
                    giftNotice = if (result.applied) {
                        "Gift claimed — ${formatCredits(result.claim.amountUnits)} credits added."
                    } else {
                        "Gift already claimed."
                    },
                )
            } catch (t: Throwable) {
                state = state.copy(
                    claimingGiftId = null,
                    error = t.message ?: "Could not claim gift",
                )
            }
        }
    }

    fun send(text: String, imageDataUrl: String? = null) {
        val trimmed = text.trim()
        val prompt = if (trimmed.isEmpty() && imageDataUrl != null) {
            "What can you tell me from this image?"
        } else {
            trimmed
        }
        if (prompt.isEmpty() || state.busy || !state.authenticated) return
        append(
            AssistantMessage(
                id = nextId++,
                role = AssistantMessage.Role.USER,
                text = prompt,
                imageDataUrl = imageDataUrl,
            )
        )
        history += AiChatMessage(role = "user", content = prompt, imageDataUrl = imageDataUrl)
        state = state.copy(busy = true, error = null)
        chatJob = viewModelScope.launch { runConversation() }
    }

    fun stop() {
        chatJob?.cancel()
        chatJob = null
        state = state.copy(busy = false)
    }

    fun newChat() {
        chatJob?.cancel()
        chatJob = null
        history.clear()
        state = state.copy(messages = emptyList(), busy = false, error = null)
    }

    fun saveProposal(message: AssistantMessage) {
        val draft = message.draft ?: return
        val amount = draft.amount.toDoubleOrNull() ?: return
        viewModelScope.launch {
            try {
                val auth = repository.authInfo()
                val unit = if (draft.currency.uppercase() == "SAT") "SATS" else draft.currency.uppercase()
                val accounts = runCatching { repository.accounts() }.getOrDefault(emptyList())
                val matchedAccount = accounts.firstOrNull { it.currency.equals(unit, ignoreCase = true) && it.isDefault }
                    ?: accounts.firstOrNull { it.currency.equals(unit, ignoreCase = true) }
                val categories = runCatching { repository.categories() }.getOrDefault(emptyList())
                val rawCat = draft.category?.trim().orEmpty()
                val resolvedCategory = if (rawCat.isEmpty()) {
                    null
                } else {
                    categories.firstOrNull {
                        (it.id.equals(rawCat, ignoreCase = true) || it.name.equals(rawCat, ignoreCase = true)) &&
                            (it.type == "expense" || it.type == "both")
                    }?.id
                }
                val now = System.currentTimeMillis()
                val occurredMs = draft.occurredAt?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                    runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
                        ?: runCatching {
                            java.time.LocalDate.parse(raw.take(10))
                                .atStartOfDay(java.time.ZoneId.systemDefault())
                                .toInstant()
                                .toEpochMilli()
                        }.getOrNull()
                } ?: now

                repository.upsertTransaction(
                    Transaction(
                        id = newRecordId("tx"),
                        owner = auth.owner,
                        type = TxTypes.EXPENSE,
                        amount = amount,
                        unit = unit,
                        description = draft.note,
                        category = resolvedCategory,
                        accountId = matchedAccount?.id,
                        isManual = true,
                        createdAt = occurredMs,
                        updatedAt = now,
                    )
                )
                state = state.copy(
                    messages = state.messages.map {
                        if (it.id == message.id) it.copy(saved = true, text = "Saved as an expense.") else it
                    }
                )
            } catch (t: Throwable) {
                state = state.copy(error = t.message ?: "Could not save transaction")
            }
        }
    }

    fun discardProposal(message: AssistantMessage) {
        state = state.copy(messages = state.messages.filterNot { it.id == message.id })
    }

    fun openTopup() {
        // Play and the App Store require their own billing for in-app digital
        // goods; store builds keep the free tier and hide the Lightning flow.
        if (BuildConfig.STORE_BUILD) {
            state = state.copy(error = "Your AI credits are empty. Try again later.")
            return
        }
        paymentJob?.cancel()
        state = state.copy(
            showTopup = true,
            selectedPack = null,
            topupOrderId = null,
            invoice = null,
            topupStatus = null,
            topupPhase = TopupPhase.IDLE,
            checkingPayment = false,
            error = null,
            giftNotice = null,
        )
        viewModelScope.launch {
            if (state.packs.isEmpty()) loadPacks()
            loadGifts()
            refreshBalance()
        }
    }

    fun backToPacks() {
        paymentJob?.cancel()
        state = state.copy(
            selectedPack = null,
            topupOrderId = null,
            invoice = null,
            topupStatus = null,
            topupPhase = TopupPhase.IDLE,
            checkingPayment = false,
            error = null,
        )
    }

    fun closeTopup() {
        paymentJob?.cancel()
        state = state.copy(
            showTopup = false,
            selectedPack = null,
            topupOrderId = null,
            invoice = null,
            topupStatus = null,
            topupPhase = TopupPhase.IDLE,
            checkingPayment = false,
            giftNotice = null,
        )
    }

    fun createTopup(pack: AiCreditPack) {
        if (state.topupPhase == TopupPhase.CREATING) return
        viewModelScope.launch {
            try {
                state = state.copy(
                    selectedPack = pack,
                    topupPhase = TopupPhase.CREATING,
                    topupStatus = "Creating Lightning invoice…",
                    error = null,
                )
                val result = client.createLightningTopup(pack.id)
                state = state.copy(
                    topupOrderId = result.order.id,
                    invoice = result.invoice,
                    topupPhase = TopupPhase.PENDING,
                    topupStatus = "Waiting for payment…",
                    connected = true,
                )
                startPaymentPolling(result.order.id)
            } catch (t: AiException) {
                state = state.copy(
                    selectedPack = null,
                    topupPhase = TopupPhase.IDLE,
                    topupStatus = null,
                    error = t.message,
                )
            } catch (t: Throwable) {
                state = state.copy(
                    selectedPack = null,
                    topupPhase = TopupPhase.IDLE,
                    topupStatus = null,
                    error = t.message ?: "Could not create invoice",
                )
            }
        }
    }

    private fun startPaymentPolling(orderId: String) {
        paymentJob?.cancel()
        paymentJob = viewModelScope.launch {
            try {
                val order = client.waitForPayment(orderId)
                applyOrderStatus(order.status)
            } catch (t: Throwable) {
                if (t !is CancellationException) {
                    state = state.copy(
                        topupPhase = TopupPhase.FAILED,
                        topupStatus = t.message ?: "Payment check failed — tap Check payment",
                    )
                }
            }
        }
    }

    fun recheckTopup() {
        val orderId = state.topupOrderId ?: return
        if (state.checkingPayment || state.topupPhase == TopupPhase.PAID) return
        viewModelScope.launch {
            state = state.copy(checkingPayment = true)
            try {
                val order = client.order(orderId)
                if (order.status in setOf("paid", "expired", "failed")) {
                    paymentJob?.cancel()
                    applyOrderStatus(order.status)
                } else {
                    state = state.copy(
                        topupPhase = TopupPhase.PENDING,
                        topupStatus = "Waiting for payment…",
                    )
                    if (paymentJob?.isActive != true) {
                        startPaymentPolling(orderId)
                    }
                    refreshBalance()
                }
            } catch (t: Throwable) {
                if (t !is CancellationException) {
                    state = state.copy(
                        topupStatus = t.message ?: "Could not reach server — try again",
                    )
                }
            } finally {
                state = state.copy(checkingPayment = false)
            }
        }
    }

    private fun applyOrderStatus(status: String) {
        val (phase, label) = when (status) {
            "paid" -> TopupPhase.PAID to "Paid — credits added"
            "expired" -> TopupPhase.EXPIRED to "Invoice expired"
            else -> TopupPhase.FAILED to "Payment failed"
        }
        state = state.copy(topupPhase = phase, topupStatus = label)
        if (status == "paid") refreshBalance()
    }

    private suspend fun runConversation() {
        try {
            repeat(6) {
                val assistantId = nextId++
                append(AssistantMessage(id = assistantId, role = AssistantMessage.Role.ASSISTANT, streaming = true))
                val result = client.chat(
                    messages = history,
                    lang = currentLanguage(),
                    context = tools.context(),
                ) { delta ->
                    withContext(Dispatchers.Main.immediate) {
                        state = state.copy(
                            messages = state.messages.map {
                                if (it.id == assistantId) it.copy(text = it.text + delta) else it
                            }
                        )
                    }
                }

                updateMessage(assistantId) { it.copy(text = result.text, streaming = false) }

                if (result.toolCalls.isEmpty()) {
                    history += AiChatMessage(role = "assistant", content = result.text)
                    return
                }

                if (result.text.isEmpty()) {
                    state = state.copy(messages = state.messages.filterNot { it.id == assistantId })
                }
                history += AiChatMessage(
                    role = "assistant",
                    content = result.text,
                    toolCalls = result.toolCalls,
                )
                for (call in result.toolCalls) {
                    runTool(call)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            if (e.isPaymentRequired) {
                val message = if (BuildConfig.STORE_BUILD) {
                    "Your AI credits are empty. Try again later."
                } else {
                    "Your AI credits are empty. Top up to keep chatting."
                }
                append(AssistantMessage(id = nextId++, role = AssistantMessage.Role.ASSISTANT, text = message))
                if (!BuildConfig.STORE_BUILD) openTopup()
            } else {
                state = state.copy(error = e.message)
            }
        } catch (t: Throwable) {
            state = state.copy(error = t.message ?: "The assistant could not answer")
        } finally {
            state = state.copy(busy = false)
        }
    }

    private suspend fun runTool(call: AiToolCall) {
        val outcome = try {
            tools.execute(call.name, call.arguments)
        } catch (t: Throwable) {
            space.bitos.pocketzap.core.ai.AiToolOutcome(
                content = """{"error":"${t.message ?: "Tool failed"}"}""",
            )
        }
        history += AiChatMessage(
            role = "tool",
            content = outcome.content,
            toolCallId = call.id,
            name = call.name,
        )
        append(AssistantMessage(id = nextId++, role = AssistantMessage.Role.TOOL, toolName = call.name))
        outcome.proposal?.let { draft ->
            append(AssistantMessage(id = nextId++, role = AssistantMessage.Role.PROPOSAL, draft = draft))
        }
    }

    private fun append(message: AssistantMessage) {
        state = state.copy(messages = state.messages + message)
    }

    private fun updateMessage(id: Long, transform: (AssistantMessage) -> AssistantMessage) {
        state = state.copy(messages = state.messages.map { if (it.id == id) transform(it) else it })
    }

    private fun currentLanguage(): String {
        val code = Locale.getDefault().language
        return if (code in setOf("lo", "th", "en")) code else "en"
    }

    fun formatCredits(value: String): String = formatAmount(value.toDoubleOrNull() ?: 0.0)
}
