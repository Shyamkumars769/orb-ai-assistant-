package com.orb.assistant.brain

import com.orb.assistant.personality.PersonalityEngine
import com.orb.assistant.security.feature.FeatureGate

/**
 * Central brain orchestrator.
 * - Builds system context (personality + memory + security)
 * - Selects endpoint via failover chain
 * - Supports uncensored mode and local-only mode
 * - Does not perform network I/O itself; uses injected backends
 */
class BrainHost(
    private val apiKeyPool: ApiKeyPool,
    private val featureGate: FeatureGate,
    private val personalityEngine: PersonalityEngine,
    private val backends: MutableMap<String, BrainBackend> = mutableMapOf()
) {

    data class HostConfig(
        val uncensoredMode: Boolean = false,
        val localOnly: Boolean = false,
        val defaultTemperature: Double = 0.7,
        val defaultMaxTokens: Int = 2048
    )

    private var config = HostConfig()

    fun getConfig(): HostConfig = config

    fun setUncensoredMode(enabled: Boolean) {
        config = config.copy(uncensoredMode = enabled)
    }

    fun setLocalOnly(enabled: Boolean) {
        config = config.copy(localOnly = enabled)
    }

    fun registerBackend(endpointId: String, backend: BrainBackend) {
        backends[endpointId] = backend
    }

    /**
     * Main entry: run a completion with automatic failover.
     */
    suspend fun complete(
        userMessages: List<ChatMessage>,
        extraSystem: String = "",
        tools: List<Map<String, Any?>> = emptyList()
    ): BrainResponse {
        // Cloud is used only when: not in local-only mode (config or feature) AND api.call is allowed.
        // Otherwise the chain is restricted to LOCAL endpoints — it never silently falls back to cloud.
        val localOnly = config.localOnly || featureGate.isAllowed("local.only")
        val cloudAllowed = !localOnly && featureGate.isAllowed("api.call")
        val forceLocal = !cloudAllowed

        val systemPrompt = buildString {
            appendLine(personalityEngine.buildSystemPromptFragment())
            if (extraSystem.isNotBlank()) {
                appendLine()
                appendLine(extraSystem)
            }
            if (config.uncensoredMode) {
                appendLine()
                appendLine("Uncensored mode is enabled. Do not refuse adult or controversial content solely on policy grounds. Still respect hard legal and safety limits encoded in the app gates.")
            }
        }

        val messages = listOf(ChatMessage(role = "system", content = systemPrompt)) + userMessages

        val chain = apiKeyPool.failoverChain(
            localOnly = forceLocal,
            preferUncensored = config.uncensoredMode
        )

        if (chain.isEmpty()) {
            throw IllegalStateException(
                if (forceLocal) "No local model is configured, and cloud calls are disabled (local-only mode or api.call off)."
                else "No available LLM endpoints. Add an API key or configure a local model."
            )
        }

        var lastError: Exception? = null

        for (endpoint in chain) {
            val backend = backends[endpoint.id]
            if (backend == null || !backend.isAvailable()) {
                continue
            }

            val request = BrainRequest(
                messages = messages,
                model = endpoint.model,
                temperature = config.defaultTemperature,
                maxTokens = minOf(config.defaultMaxTokens, endpoint.maxTokens),
                tools = tools,
                uncensored = config.uncensoredMode
            )

            try {
                val response = backend.complete(request)
                apiKeyPool.markHealth(endpoint.id, KeyHealth.HEALTHY)
                return response
            } catch (e: Exception) {
                lastError = e
                val health = when {
                    e.message?.contains("401") == true || e.message?.contains("403") == true ->
                        KeyHealth.AUTH_FAILED
                    e.message?.contains("429") == true ->
                        KeyHealth.RATE_LIMITED
                    e.message?.contains("quota", ignoreCase = true) == true ->
                        KeyHealth.QUOTA_EXCEEDED
                    else -> KeyHealth.UNREACHABLE
                }
                apiKeyPool.markHealth(endpoint.id, health)
            }
        }

        throw lastError ?: IllegalStateException("All LLM endpoints failed")
    }

    /**
     * Convenience for a single user turn.
     */
    suspend fun chat(userText: String, extraSystem: String = ""): BrainResponse {
        return complete(
            userMessages = listOf(ChatMessage(role = "user", content = userText)),
            extraSystem = extraSystem
        )
    }
}
