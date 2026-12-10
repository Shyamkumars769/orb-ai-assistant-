package com.orb.assistant.brain

/**
 * Configuration for a local inference endpoint (Ollama, LM Studio, llama.cpp server, etc.).
 */
data class LocalBrainConfig(
    val enabled: Boolean = false,
    /** Emulator loopback or LAN IP of the local server. */
    val baseUrl: String = "http://10.0.2.2:11434",
    val model: String = "llama3.2",
    val apiKey: String = "",            // some local servers accept a token
    val timeoutMillis: Long = 120_000L
)

/**
 * Describes a chat message in the OpenAI-compatible format.
 */
data class ChatMessage(
    val role: String,                   // "system" | "user" | "assistant" | "tool"
    val content: String,
    val name: String? = null,
    val toolCallId: String? = null,
    /** Set on assistant messages that requested tools (needed to replay the turn to the API). */
    val toolCalls: List<ToolCallRef> = emptyList()
)

/**
 * Request sent to any brain backend.
 */
data class BrainRequest(
    val messages: List<ChatMessage>,
    val model: String? = null,
    val temperature: Double = 0.7,
    val maxTokens: Int = 2048,
    val tools: List<Map<String, Any?>> = emptyList(),
    val uncensored: Boolean = false
)

/**
 * Response from a brain backend.
 */
data class BrainResponse(
    val content: String,
    val model: String,
    val provider: Provider,
    val finishReason: String = "stop",
    val toolCalls: List<ToolCallRef> = emptyList(),
    val usageTokens: Int = 0,
    val raw: String = ""
)

data class ToolCallRef(
    val id: String,
    val name: String,
    val argumentsJson: String
)

/**
 * Abstraction over a single inference backend.
 * Real HTTP is implemented in the app module; this keeps core pure.
 */
interface BrainBackend {
    val provider: Provider
    suspend fun complete(request: BrainRequest): BrainResponse
    fun isAvailable(): Boolean
}

/**
 * Placeholder local backend. Real implementation will call the configured local URL.
 */
class LocalBrainBackend(
    private val config: LocalBrainConfig
) : BrainBackend {

    override val provider: Provider = Provider.LOCAL

    override fun isAvailable(): Boolean = config.enabled && config.baseUrl.isNotBlank()

    override suspend fun complete(request: BrainRequest): BrainResponse {
        if (!isAvailable()) {
            throw IllegalStateException("Local brain is not configured or disabled")
        }
        // Placeholder — Android layer supplies the real OkHttp/Ktor call.
        return BrainResponse(
            content = "[LocalBrain placeholder] Configure a real local endpoint to receive model output.",
            model = config.model,
            provider = Provider.LOCAL,
            finishReason = "placeholder"
        )
    }
}
