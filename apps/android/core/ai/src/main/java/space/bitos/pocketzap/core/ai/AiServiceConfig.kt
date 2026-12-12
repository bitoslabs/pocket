package space.bitos.pocketzap.core.ai

/** Shared bdgo-ai-service configuration for the AI core module. */
internal object AiServiceConfig {
    const val BASE_URL = "https://ai.bitdigo.com"
    const val APP_ID = "pocketzap"
    // Set when the service enables REQUIRE_APP_KEYS; distribute via a build
    // config field or keep empty for deployments that do not enforce app keys.
    const val APP_KEY = ""
    const val REFRESH_SKEW_MS = 30_000L
}
