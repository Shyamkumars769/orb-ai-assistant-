package com.orb.assistant.brain

/**
 * Supported LLM / API providers.
 */
enum class Provider {
    LOCAL,
    GROQ,
    OPENROUTER,
    OPENAI,
    ANTHROPIC,
    CUSTOM
}

/**
 * Health status of a key / endpoint.
 */
enum class KeyHealth {
    UNKNOWN,
    HEALTHY,
    DEGRADED,       // intermittent failures
    RATE_LIMITED,
    AUTH_FAILED,
    QUOTA_EXCEEDED,
    UNREACHABLE
}

/**
 * One configured endpoint + key.
 */
data class ApiEndpoint(
    val id: String,
    val name: String,
    val provider: Provider,
    val baseUrl: String,
    val apiKey: String,                 // stored encrypted on Android side
    val model: String,
    val priority: Int = 100,            // lower = tried first
    val enabled: Boolean = true,
    val health: KeyHealth = KeyHealth.UNKNOWN,
    val lastCheckedMillis: Long = 0L,
    val failureCount: Int = 0,
    val supportsUncensored: Boolean = false,
    val maxTokens: Int = 4096
)

/**
 * Manages the pool of API keys / endpoints and their health.
 * Pure Kotlin — actual network calls happen in the Android layer or via injected HTTP client later.
 */
class ApiKeyPool {

    private val endpoints = mutableMapOf<String, ApiEndpoint>()

    fun add(endpoint: ApiEndpoint) {
        endpoints[endpoint.id] = endpoint
    }

    fun remove(id: String) {
        endpoints.remove(id)
    }

    fun get(id: String): ApiEndpoint? = endpoints[id]

    fun getAll(): List<ApiEndpoint> =
        endpoints.values.sortedBy { it.priority }

    fun getEnabled(): List<ApiEndpoint> =
        endpoints.values.filter { it.enabled }.sortedBy { it.priority }

    /**
     * Ordered failover list.
     * If [localOnly] is true, only LOCAL providers are returned.
     * If [preferUncensored] is true, uncensored-capable endpoints are preferred.
     */
    fun failoverChain(
        localOnly: Boolean = false,
        preferUncensored: Boolean = false
    ): List<ApiEndpoint> {
        var list = getEnabled()
            .filter { it.health != KeyHealth.AUTH_FAILED && it.health != KeyHealth.QUOTA_EXCEEDED }

        if (localOnly) {
            list = list.filter { it.provider == Provider.LOCAL }
        }

        if (preferUncensored) {
            list = list.sortedWith(
                compareByDescending<ApiEndpoint> { it.supportsUncensored }
                    .thenBy { it.priority }
            )
        }

        return list
    }

    fun markHealth(id: String, health: KeyHealth) {
        val existing = endpoints[id] ?: return
        val failures = when (health) {
            KeyHealth.HEALTHY -> 0
            KeyHealth.AUTH_FAILED, KeyHealth.QUOTA_EXCEEDED -> existing.failureCount + 1
            else -> existing.failureCount + 1
        }
        endpoints[id] = existing.copy(
            health = health,
            lastCheckedMillis = System.currentTimeMillis(),
            failureCount = failures,
            // Auto-disable after repeated hard failures
            enabled = when (health) {
                KeyHealth.AUTH_FAILED, KeyHealth.QUOTA_EXCEEDED -> false
                else -> existing.enabled
            }
        )
    }

    fun updateKey(id: String, apiKey: String) {
        val existing = endpoints[id] ?: return
        endpoints[id] = existing.copy(
            apiKey = apiKey,
            health = KeyHealth.UNKNOWN,
            failureCount = 0,
            enabled = true
        )
    }

    fun clear() {
        endpoints.clear()
    }
}
