package space.bitos.pocketzap.core.ai

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.security.SecretVault

private fun JsonObject.text(key: String): String? =
    this[key]?.let { element -> runCatching { element.jsonPrimitive.contentOrNull }.getOrNull() }

private const val BASE_URL = AiServiceConfig.BASE_URL
private const val APP_ID = AiServiceConfig.APP_ID
private const val APP_KEY = AiServiceConfig.APP_KEY
private const val REFRESH_SKEW_MS = AiServiceConfig.REFRESH_SKEW_MS

class AiClient(
    private val repository: PocketZapRepository,
    private val vault: SecretVault,
) {
    companion object {
        val TOOL_NAMES = listOf(
            "get_monthly_budget_status",
            "get_spending_by_category",
            "get_zap_summary",
            "search_journal_notes",
            "propose_transaction",
        )
    }

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val authMutex = Mutex()
    private var accessToken: String? = null
    private var accessExpiresAt: Long = 0L
    private var refreshToken: String? = null
    private var refreshExpiresAt: Long = 0L
    private var workspaceId: String? = null

    init {
        vault.readAiSession()?.let { raw ->
            runCatching { json.decodeFromString<StoredAiSession>(raw) }.getOrNull()?.let { stored ->
                refreshToken = stored.refreshToken
                refreshExpiresAt = stored.refreshExpiresAt
                workspaceId = stored.workspaceId
            }
        }
    }

    val hasSession: Boolean
        get() = (accessToken != null && System.currentTimeMillis() < accessExpiresAt) ||
            (refreshToken != null && System.currentTimeMillis() < refreshExpiresAt)

    fun clear() {
        accessToken = null
        accessExpiresAt = 0
        refreshToken = null
        refreshExpiresAt = 0
        workspaceId = null
        vault.clearAiSession()
    }

    /**
     * Revoke the refresh session server-side, then clear local credentials.
     * Best effort: local state is always cleared, even when offline.
     */
    suspend fun logout() {
        val token = refreshToken
        if (token != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val body = buildJsonObject { put("refreshToken", token) }.toString()
                    http("POST", "/v1/auth/logout", body, authenticated = false)
                }
            }
        }
        clear()
    }

    // ---- Personal API keys (CLI tools) --------------------------------------

    /** OpenAI-compatible base URL for external CLI configuration. */
    val apiKeyBaseUrl: String
        get() = if (BASE_URL.endsWith("/v1")) BASE_URL else "$BASE_URL/v1"

    private fun persistSession() {
        val token = refreshToken ?: return
        val stored = StoredAiSession(token, refreshExpiresAt, workspaceId)
        runCatching {
            vault.saveAiSession(json.encodeToString(StoredAiSession.serializer(), stored))
        }
    }

    private suspend fun ensureWorkspaceId(): String {
        workspaceId?.takeIf { it.isNotBlank() }?.let { return it }
        val listed = dataElement(authorized("GET", "/v1/workspaces"))
        val array = when (listed) {
            is JsonArray -> listed
            else -> runCatching { listed.jsonObject["workspaces"] as? JsonArray }.getOrNull()
                ?: JsonArray(emptyList())
        }
        val workspaces = array.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
        val owned = workspaces.filter {
            val role = it.text("role")
            role == null || role == "owner"
        }
        var chosen = owned.firstOrNull { it.text("slug")?.startsWith("personal-") == true }
            ?: owned.firstOrNull()
        if (chosen == null) {
            val body = buildJsonObject { put("name", "Personal") }.toString()
            chosen = dataObject(authorized("POST", "/v1/workspaces", body))
        }
        val id = chosen?.text("id").orEmpty()
        if (id.isEmpty()) throw AiException(0, "ai_error", "AI service returned no workspace")
        workspaceId = id
        persistSession()
        return id
    }

    private fun appDisplayName(appId: String): String = when (appId) {
        "pocketzap" -> "PocketZap"
        "cli" -> "Bitdigo CLI"
        "" -> "Bitdigo"
        else -> appId
    }

    private fun parseApiKey(obj: JsonObject?): AiApiKey? {
        obj ?: return null
        val appId = obj.text("appId") ?: APP_ID
        return AiApiKey(
            id = obj.text("id").orEmpty(),
            name = obj.text("name").orEmpty(),
            appId = appId,
            appName = obj.text("appName") ?: appDisplayName(appId),
            prefix = obj.text("prefix").orEmpty(),
            createdAt = obj.text("createdAt").orEmpty(),
            lastUsedAt = obj.text("lastUsedAt"),
            expiresAt = obj.text("expiresAt"),
        )
    }

    suspend fun listApiKeys(): AiApiKeyList = withContext(Dispatchers.IO) {
        ensureWorkspaceId()
        val element = dataElement(authorized("GET", "/v1/keys"))
        val array = when (element) {
            is JsonArray -> element
            else -> runCatching { element.jsonObject["keys"] as? JsonArray }.getOrNull()
                ?: JsonArray(emptyList())
        }
        val keys = array.mapNotNull { entry ->
            parseApiKey(runCatching { entry.jsonObject }.getOrNull())
        }
        AiApiKeyList(
            keys = keys,
            availableApps = listOf(AiApiKeyApp(id = APP_ID, name = appDisplayName(APP_ID))),
        )
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun createApiKey(
        name: String,
        appId: String,
        expiresInDays: Int? = null,
    ): AiCreatedApiKey = withContext(Dispatchers.IO) {
        ensureWorkspaceId()
        val body = buildJsonObject {
            put("name", name.trim())
            putJsonArray("scopes") {
                add("ai:read")
                add("ai:agents")
            }
            put("env", "live")
            if (expiresInDays != null && expiresInDays > 0) {
                put("expiresAt", Instant.now().plusSeconds(expiresInDays * 86_400L).toString())
            }
        }
        val obj = dataObject(authorized("POST", "/v1/keys", body.toString()))
        val key = parseApiKey(obj) ?: AiApiKey(
            id = obj.text("id").orEmpty(),
            name = obj.text("name").orEmpty(),
            appId = APP_ID,
            appName = appDisplayName(APP_ID),
            prefix = obj.text("prefix").orEmpty(),
            createdAt = obj.text("createdAt").orEmpty(),
            lastUsedAt = null,
            expiresAt = obj.text("expiresAt"),
        )
        AiCreatedApiKey(key = key, apiKey = obj.text("key").orEmpty())
    }

    suspend fun revokeApiKey(id: String): Unit = withContext(Dispatchers.IO) {
        ensureWorkspaceId()
        authorized("DELETE", "/v1/keys/${URLEncoder.encode(id, "UTF-8")}")
    }

    // ---- Auth ---------------------------------------------------------------

    private suspend fun ensureAccessToken(force: Boolean = false): String = authMutex.withLock {
        val current = accessToken
        if (!force && current != null && System.currentTimeMillis() < accessExpiresAt) {
            return@withLock current
        }
        val refresh = refreshToken
        if (refresh != null && System.currentTimeMillis() < refreshExpiresAt) {
            try {
                return@withLock refresh(refresh)
            } catch (_: Throwable) {
                clear()
            }
        }
        login()
    }

    private fun dataElement(body: String): JsonElement {
        val root = json.parseToJsonElement(body).jsonObject
        return root["data"] ?: root
    }

    private fun dataObject(body: String): JsonObject {
        val element = dataElement(body)
        return runCatching { element.jsonObject }.getOrNull() ?: JsonObject(emptyMap())
    }

    private fun parseChallenge(body: String): String = dataObject(body).text("challenge").orEmpty()

    private fun parseTokens(body: String): AiTokens {
        val data = dataObject(body)
        val tokens = data["tokens"]?.let { element ->
            runCatching { element.jsonObject }.getOrNull()
        } ?: data
        return AiTokens(
            accessToken = tokens.text("accessToken").orEmpty(),
            refreshToken = tokens.text("refreshToken").orEmpty(),
            accessExpiresIn = tokens.text("accessExpiresIn")?.toIntOrNull() ?: 0,
            refreshExpiresIn = tokens.text("refreshExpiresIn")?.toIntOrNull() ?: 0,
        )
    }

    private suspend fun login(): String = withContext(Dispatchers.IO) {
        val challengeBody = buildJsonObject { put("appId", APP_ID) }.toString()
        val challengeText = http(
            method = "POST",
            path = "/v1/auth/challenge",
            body = challengeBody,
            authenticated = false,
        ).body
        val challenge = parseChallenge(challengeText)

        val signed = repository.signEvent(
            kind = 22242,
            createdAt = Instant.now().epochSecond,
            tags = listOf(
                listOf("challenge", challenge),
                listOf("domain", URL(BASE_URL).host),
            ),
            content = "Sign in to Bitdigo AI",
        )

        val verify = buildJsonObject {
            put("event", signed)
            put("appId", APP_ID)
        }
        val verified = http(
            method = "POST",
            path = "/v1/auth/verify",
            body = verify.toString(),
            authenticated = false,
        ).body
        accept(parseTokens(verified))
    }

    private suspend fun refresh(token: String): String = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("refreshToken", token) }.toString()
        val refreshed = http(
            method = "POST",
            path = "/v1/auth/refresh",
            body = body,
            authenticated = false,
        ).body
        accept(parseTokens(refreshed))
    }

    private fun accept(tokens: AiTokens): String {
        accessToken = tokens.accessToken
        accessExpiresAt = System.currentTimeMillis() +
            maxOf(0L, tokens.accessExpiresIn * 1000L - REFRESH_SKEW_MS)
        refreshToken = tokens.refreshToken
        refreshExpiresAt = System.currentTimeMillis() + tokens.refreshExpiresIn * 1000L
        persistSession()
        return tokens.accessToken
    }

    // ---- HTTP ---------------------------------------------------------------

    private data class HttpResult(val status: Int, val body: String)

    private suspend fun authorized(
        method: String,
        path: String,
        body: String? = null,
        retry: Boolean = true,
    ): String {
        val token = ensureAccessToken()
        val result = withContext(Dispatchers.IO) {
            http(method, path, body, authenticated = true, bearer = token)
        }
        if (result.status == 401 && retry) {
            ensureAccessToken(force = true)
            return authorized(method, path, body, retry = false)
        }
        if (result.status !in 200..299) throw error(result)
        return result.body
    }

    private fun http(
        method: String,
        path: String,
        body: String?,
        authenticated: Boolean,
        bearer: String? = null,
    ): HttpResult {
        val connection = (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 120_000
            useCaches = false
            setRequestProperty("X-App-Id", APP_ID)
            if (APP_KEY.isNotBlank()) setRequestProperty("X-App-Key", APP_KEY)
            if (body != null) setRequestProperty("Content-Type", "application/json")
            if (authenticated) {
                if (bearer != null) setRequestProperty("Authorization", "Bearer $bearer")
                workspaceId?.takeIf { it.isNotBlank() }?.let {
                    setRequestProperty("X-Workspace-Id", it)
                }
            }
        }
        if (body != null) {
            connection.doOutput = true
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        connection.disconnect()
        return HttpResult(status, text)
    }

    private fun AiChatMessage.toRequestJson(): JsonObject = buildJsonObject {
        put("role", role)
        if (!imageDataUrl.isNullOrBlank()) {
            putJsonArray("content") {
                if (content.isNotEmpty()) {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", content)
                        }
                    )
                }
                add(
                    buildJsonObject {
                        put("type", "image_url")
                        putJsonObject("image_url") { put("url", imageDataUrl) }
                    }
                )
            }
        } else {
            put("content", content)
        }
        toolCallId?.let { put("toolCallId", it) }
        name?.let { put("name", it) }
        toolCalls?.let { put("toolCalls", json.encodeToJsonElement(it)) }
    }

    private fun error(result: HttpResult): AiException {
        val envelope = runCatching {
            json.decodeFromString<AiErrorEnvelope>(result.body)
        }.getOrNull()
        return AiException(
            status = result.status,
            code = envelope?.error?.code ?: "ai_error",
            message = envelope?.error?.message ?: "AI request failed (${result.status})",
        )
    }

    // ---- Chat (SSE) ---------------------------------------------------------

    suspend fun chat(
        messages: List<AiChatMessage>,
        lang: String,
        context: String,
        onDelta: suspend (String) -> Unit,
    ): AiChatResult = withContext(Dispatchers.IO) {
        val token = ensureAccessToken()
        val payload = buildJsonObject {
            put("messages", buildJsonArray { messages.forEach { add(it.toRequestJson()) } })
            put("lang", lang)
            put("toolNames", json.encodeToJsonElement(TOOL_NAMES))
            put("context", context)
            put("zeroRetention", true)
            put("saveSession", false)
        }
        val connection = (URL("$BASE_URL/v1/ai/chat").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            useCaches = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("X-App-Id", APP_ID)
            if (APP_KEY.isNotBlank()) setRequestProperty("X-App-Key", APP_KEY)
            workspaceId?.takeIf { it.isNotBlank() }?.let {
                setRequestProperty("X-Workspace-Id", it)
            }
            setRequestProperty("Authorization", "Bearer $token")
        }
        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

        if (connection.responseCode !in 200..299) {
            val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val status = connection.responseCode
            connection.disconnect()
            throw error(HttpResult(status, body))
        }

        var text = ""
        val toolCalls = mutableListOf<AiToolCall>()
        val usage = mutableMapOf<String, String>()
        var sessionId: String? = null
        var event = "message"
        val data = mutableListOf<String>()

        suspend fun consume() {
            if (data.isEmpty()) {
                event = "message"
                return
            }
            val raw = data.joinToString("\n")
            data.clear()
            val currentEvent = event
            event = "message"
            val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return
            when (currentEvent) {
                "delta" -> {
                    val chunk = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    text += chunk
                    if (chunk.isNotEmpty()) onDelta(chunk)
                }
                "tool_call" -> toolCalls += AiToolCall(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    arguments = obj["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}",
                )
                "usage" -> obj.forEach { (key, value) ->
                    value.jsonPrimitive.contentOrNull?.let { usage[key] = it }
                }
                "session" -> sessionId = obj["sessionId"]?.jsonPrimitive?.contentOrNull
                "error" -> throw AiException(
                    status = 502,
                    code = obj["code"]?.jsonPrimitive?.contentOrNull ?: "provider_error",
                    message = obj["message"]?.jsonPrimitive?.contentOrNull ?: "AI chat failed",
                )
            }
        }

        connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader: BufferedReader ->
            while (true) {
                val line = reader.readLine() ?: break
                when {
                    line.isEmpty() -> consume()
                    line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                    line.startsWith("data:") -> data += line.removePrefix("data:").trimStart()
                }
            }
        }
        consume()
        connection.disconnect()
        AiChatResult(text = text, toolCalls = toolCalls, usage = usage, sessionId = sessionId)
    }

    // ---- Billing ------------------------------------------------------------

    suspend fun balance(): AiBalance = withContext(Dispatchers.IO) {
        val root = dataObject(authorized("GET", "/v1/credits/balance"))
        val units = root.text("balanceUnits") ?: root.text("available") ?: "0"
        AiBalance(
            balanceUnits = units,
            accountId = root.text("accountId") ?: root.text("walletId"),
            scope = root.text("scope"),
        )
    }

    private fun parseGift(element: JsonElement?): AiCreditGift? {
        val obj = element?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
        val claimedCount = obj.text("claimedCount")?.toIntOrNull()
            ?: obj.text("claimsCount")?.toIntOrNull()
            ?: 0
        val maxClaims = obj.text("maxClaims")?.toIntOrNull()
        return AiCreditGift(
            id = obj.text("id").orEmpty(),
            audience = obj.text("audience") ?: obj.text("targetType") ?: "all",
            appId = obj.text("appId") ?: obj.text("targetAppId"),
            title = obj.text("title").orEmpty(),
            message = obj.text("message") ?: obj.text("description"),
            amountUnits = obj.text("amountUnits") ?: obj.text("credits") ?: "0",
            maxClaims = maxClaims,
            claimedCount = claimedCount,
            remainingClaims = obj.text("remainingClaims")?.toIntOrNull()
                ?: maxClaims?.let { maxOf(0, it - claimedCount) },
            startsAt = obj.text("startsAt"),
            expiresAt = obj.text("expiresAt"),
            status = obj.text("status")
                ?: if (obj.text("revokedAt") != null) "revoked" else "active",
            claimable = obj.text("claimable")?.toBooleanStrictOrNull() ?: true,
        )
    }

    private fun parseGiftClaim(element: JsonElement?): AiGiftClaim {
        val obj = element?.let { runCatching { it.jsonObject }.getOrNull() }
            ?: return AiGiftClaim(id = "", giftId = "")
        return AiGiftClaim(
            id = obj.text("id").orEmpty(),
            giftId = obj.text("giftId").orEmpty(),
            amountUnits = obj.text("amountUnits") ?: obj.text("credits") ?: "0",
            ledgerId = obj.text("ledgerId") ?: obj.text("creditGrantId"),
            claimedAt = obj.text("claimedAt"),
        )
    }

    suspend fun packs(): List<AiCreditPack> = withContext(Dispatchers.IO) {
        val element = dataElement(authorized("GET", "/v1/billing/packs"))
        val array = when (element) {
            is JsonArray -> element
            else -> runCatching { element.jsonObject["packs"] as? JsonArray }.getOrNull()
                ?: JsonArray(emptyList())
        }
        array.mapNotNull { entry ->
            val obj = runCatching { entry.jsonObject }.getOrNull() ?: return@mapNotNull null
            val prices = obj["prices"]?.let { raw ->
                runCatching { raw.jsonObject }.getOrNull()
            }?.mapValues { (_, value) ->
                runCatching { value.jsonPrimitive.contentOrNull }.getOrNull() ?: value.toString()
            } ?: emptyMap()
            AiCreditPack(
                id = obj.text("id").orEmpty(),
                label = obj.text("label").orEmpty(),
                credits = obj.text("credits") ?: "0",
                prices = prices,
            )
        }
    }

    /** Claimable gifts for this user/app. */
    suspend fun gifts(): List<AiCreditGift> = withContext(Dispatchers.IO) {
        val element = dataElement(authorized("GET", "/v1/billing/gifts"))
        val array = when (element) {
            is JsonArray -> element
            else -> runCatching { element.jsonObject["gifts"] as? JsonArray }.getOrNull()
                ?: JsonArray(emptyList())
        }
        array.mapNotNull { parseGift(it) }
    }

    /** Claim one gift; the service credits the personal account exactly once. */
    suspend fun claimGift(id: String): AiGiftClaimResult = withContext(Dispatchers.IO) {
        val root = dataObject(
            authorized(
                "POST",
                "/v1/billing/gifts/${URLEncoder.encode(id, "UTF-8")}/claim",
            ),
        )
        val gift = parseGift(root["gift"]) ?: AiCreditGift(id = "")
        val claim = parseGiftClaim(root["claim"])
        val applied = root.text("applied")?.toBooleanStrictOrNull() ?: false
        val balanceUnits = root.text("balanceUnits")
            ?: runCatching { balance().balanceUnits }.getOrNull()
            ?: "0"
        AiGiftClaimResult(
            gift = gift,
            claim = claim,
            applied = applied,
            balanceUnits = balanceUnits,
            scope = root.text("scope"),
        )
    }

    private fun normalizeStatus(status: String?): String {
        val value = (status ?: "pending").lowercase()
        if (value == "manual_review") return "pending"
        return if (value in setOf("pending", "paid", "failed", "expired")) value else "pending"
    }

    private fun mapOrder(invoice: JsonObject?, session: JsonObject? = null): AiOrder {
        val inv = invoice ?: JsonObject(emptyMap())
        return AiOrder(
            id = inv.text("id").orEmpty(),
            rail = inv.text("paymentRail") ?: session?.text("rail") ?: "bitos_pay",
            provider = inv.text("provider") ?: session?.text("provider").orEmpty(),
            currency = inv.text("currency") ?: "SAT",
            amountMinor = inv.text("amountMinor") ?: "0",
            creditsToGrant = inv.text("creditsToGrant") ?: "0",
            externalRef = inv.text("externalRef") ?: session?.text("sessionId").orEmpty(),
            qrOrInvoice = session?.text("qrString")
                ?: inv.text("qrString")
                ?: session?.text("paymentUrl")
                ?: inv.text("paymentUrl"),
            status = normalizeStatus(inv.text("status") ?: session?.text("status")),
            paidAt = inv.text("paidAt"),
            expiresAt = inv.text("expiresAt") ?: session?.text("expiresAt").orEmpty(),
            createdAt = inv.text("createdAt").orEmpty(),
        )
    }

    suspend fun createLightningTopup(packId: String): AiTopupResponse = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("rail", "bitos_pay")
            put("currency", "SAT")
            put("packId", packId)
            put("idempotencyKey", UUID.randomUUID().toString())
        }.toString()
        val root = dataObject(authorized("POST", "/v1/billing/checkout", body))
        val invoice = root["invoice"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val session = root["session"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val order = mapOrder(invoice, session)
        val invoiceText = session?.text("qrString")
            ?: invoice?.text("qrString")
            ?: invoice?.text("paymentUrl")
            ?: session?.text("paymentUrl")
            ?: ""
        AiTopupResponse(order = order, invoice = invoiceText, provider = order.provider)
    }

    suspend fun order(id: String): AiOrder = withContext(Dispatchers.IO) {
        val invoice = dataObject(
            authorized("GET", "/v1/billing/invoices/${URLEncoder.encode(id, "UTF-8")}"),
        )
        mapOrder(invoice)
    }

    suspend fun waitForPayment(orderId: String, timeoutMs: Long = 900_000L): AiOrder {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            try {
                val current = order(orderId)
                if (current.status in setOf("paid", "expired", "failed")) return current
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AiException) {
                if (e.status == 404 || e.status == 403) throw e
                // Transient server/auth hiccup: keep polling.
            } catch (_: Throwable) {
                // Transient network error (e.g. app backgrounded while paying in Lightning wallet): keep polling.
            }
            kotlinx.coroutines.delay(3_000)
        }
        throw AiException(0, "timeout", "Timed out waiting for payment")
    }

    // ---- NIP-98 -------------------------------------------------------------

    suspend fun nip98Header(path: String, method: String = "POST", body: ByteArray = ByteArray(0)): String {
        val url = "$BASE_URL$path"
        val payloadHash = if (body.isEmpty()) "" else sha256Hex(body)
        val tags = buildList {
            add(listOf("u", url))
            add(listOf("method", method.uppercase()))
            if (payloadHash.isNotEmpty()) add(listOf("payload", payloadHash))
        }
        val signed = repository.signEvent(
            kind = 27235,
            createdAt = Instant.now().epochSecond,
            tags = tags,
            content = "",
        )
        val encoded = Base64.getEncoder().encodeToString(signed.toString().toByteArray(Charsets.UTF_8))
        return "Nostr $encoded"
    }

    private fun sha256Hex(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
}
