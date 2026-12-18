package space.bitos.pocketzap.core.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

class AiException(
    val status: Int,
    val code: String,
    override val message: String,
) : Exception(message) {
    val isPaymentRequired: Boolean
        get() = status == 402 ||
            code.equals("payment_required", ignoreCase = true) ||
            code.equals("insufficient_credits", ignoreCase = true)
}

@Serializable
data class AiToolCall(
    val id: String = "",
    val name: String = "",
    val arguments: String = "{}",
)

@Serializable
data class AiChatMessage(
    val role: String,
    val content: String,
    val toolCallId: String? = null,
    val name: String? = null,
    val toolCalls: List<AiToolCall>? = null,
    @Transient val imageDataUrl: String? = null,
)

data class AiChatResult(
    val text: String,
    val toolCalls: List<AiToolCall>,
    val usage: Map<String, String>,
    val sessionId: String?,
)

@Serializable
data class AiChallenge(val challenge: String, val expiresAt: String = "")

@Serializable
data class AiTokens(
    val accessToken: String = "",
    val refreshToken: String = "",
    val accessExpiresIn: Int = 0,
    val refreshExpiresIn: Int = 0,
)

@Serializable
data class AiTokenEnvelope(val tokens: AiTokens)

@Serializable
data class AiBalance(
    val balanceUnits: String = "0",
    val accountId: String? = null,
    val scope: String? = null,
)

@Serializable
data class AiCreditPack(
    val id: String,
    val label: String,
    val credits: String,
    val prices: Map<String, String> = emptyMap(),
)

@Serializable
data class AiPacksResponse(val packs: List<AiCreditPack> = emptyList())

@Serializable
data class AiCreditGift(
    val id: String,
    val audience: String = "all",
    val appId: String? = null,
    val title: String = "",
    val message: String? = null,
    val amountUnits: String = "0",
    val maxClaims: Int? = null,
    val claimedCount: Int = 0,
    val remainingClaims: Int? = null,
    val startsAt: String? = null,
    val expiresAt: String? = null,
    val status: String = "active",
    val claimable: Boolean = false,
)

@Serializable
data class AiGiftClaim(
    val id: String,
    val giftId: String,
    val amountUnits: String = "0",
    val ledgerId: String? = null,
    val claimedAt: String? = null,
)

@Serializable
data class AiGiftsResponse(
    val gifts: List<AiCreditGift> = emptyList(),
    val claimed: List<AiGiftClaim> = emptyList(),
)

@Serializable
data class AiGiftClaimResult(
    val gift: AiCreditGift,
    val claim: AiGiftClaim,
    val applied: Boolean = false,
    val balanceUnits: String = "0",
    val scope: String? = null,
)

@Serializable
data class AiOrder(
    val id: String,
    val rail: String = "",
    val provider: String = "",
    val currency: String = "",
    val amountMinor: String = "",
    val creditsToGrant: String = "0",
    val externalRef: String = "",
    val qrOrInvoice: String? = null,
    val status: String = "pending",
    val paidAt: String? = null,
    val expiresAt: String = "",
    val createdAt: String = "",
)

@Serializable
data class AiTopupResponse(
    val order: AiOrder,
    val invoice: String,
    val provider: String = "",
)

@Serializable
data class AiOrderResponse(val order: AiOrder)

@Serializable
data class AiErrorBody(val code: String = "ai_error", val message: String = "")
@Serializable
data class AiErrorEnvelope(val error: AiErrorBody, val requestId: String? = null)

@Serializable
data class AiTransactionDraft(
    val amount: String,
    val currency: String,
    val category: String? = null,
    val note: String? = null,
    val occurredAt: String? = null,
)

data class AiToolOutcome(
    val content: String,
    val proposal: AiTransactionDraft? = null,
)

@Serializable
internal data class StoredAiSession(
    val refreshToken: String,
    val refreshExpiresAt: Long,
    val workspaceId: String? = null,
)

@Serializable
data class AiApiKey(
    val id: String,
    val name: String,
    val appId: String,
    val appName: String,
    val prefix: String,
    val createdAt: String,
    val lastUsedAt: String? = null,
    val expiresAt: String? = null,
)

@Serializable
data class AiApiKeyApp(
    val id: String,
    val name: String,
)

@Serializable
data class AiApiKeyList(
    val keys: List<AiApiKey>,
    val availableApps: List<AiApiKeyApp>,
)

@Serializable
data class AiCreatedApiKey(
    val key: AiApiKey,
    val apiKey: String,
)
