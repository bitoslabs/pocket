package space.bitos.pocketzap.core.ai

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import space.bitos.pocketzap.core.security.SecretVault

/**
 * Revokes the AI refresh session stored in the vault when the caller has no
 * [AiClient] instance (for example, account identity switches in AuthViewModel).
 *
 * Best effort: callers still clear the vault afterwards, even when offline.
 */
object AiSessionRevoker {
    suspend fun revoke(vault: SecretVault) {
        revokeRaw(runCatching { vault.readAiSession() }.getOrNull())
    }

    /** Revoke a session JSON payload captured before the vault was cleared. */
    suspend fun revokeRaw(raw: String?) {
        val payload = raw?.takeIf { it.isNotBlank() } ?: return
        val refreshToken = runCatching {
            Json.parseToJsonElement(payload).jsonObject["refreshToken"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return

        withContext(Dispatchers.IO) {
            runCatching {
                val body = buildJsonObject { put("refreshToken", refreshToken) }.toString()
                val url = URL("${AiServiceConfig.BASE_URL}/v1/auth/logout")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    useCaches = false
                    setRequestProperty("X-App-Id", AiServiceConfig.APP_ID)
                    if (AiServiceConfig.APP_KEY.isNotBlank()) {
                        setRequestProperty("X-App-Key", AiServiceConfig.APP_KEY)
                    }
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                try {
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    connection.responseCode
                } finally {
                    connection.disconnect()
                }
            }
        }
    }
}
