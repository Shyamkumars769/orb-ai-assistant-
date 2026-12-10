package com.orb.assistant.brain

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.orb.assistant.security.SecurityContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URI

/**
 * One backend for every provider that speaks the OpenAI chat-completions dialect
 * (Groq, OpenRouter, OpenAI, Anthropic's OpenAI-compatible endpoint, Ollama / LM Studio / llama.cpp).
 * The endpoint (URL, key, model) is looked up from [ApiKeyPool] on every call, so key updates apply at once.
 */
class OpenAiCompatibleBackend(
    private val endpointId: String,
    private val pool: ApiKeyPool,
    private val client: OkHttpClient,
    private val gson: Gson,
    private val security: SecurityContext
) : BrainBackend {

    override val provider: Provider
        get() = pool.get(endpointId)?.provider ?: Provider.CUSTOM

    override fun isAvailable(): Boolean = pool.get(endpointId)?.enabled == true

    override suspend fun complete(request: BrainRequest): BrainResponse = withContext(Dispatchers.IO) {
        val ep = pool.get(endpointId) ?: throw IllegalStateException("Endpoint was removed")
        val isLocal = ep.provider == Provider.LOCAL
        val uri = URI(ep.baseUrl.trim())
        // Cloud providers: HTTPS only. Plain HTTP is for a model server on this device / LAN.
        if (!isLocal && uri.scheme != "https") throw IllegalStateException("Cloud endpoints must use https://")
        if (uri.scheme != "https" && uri.scheme != "http") throw IllegalStateException("Unsupported URL scheme")

        val body = JsonObject().apply {
            addProperty("model", ep.model)
            addProperty("temperature", request.temperature)
            addProperty("max_tokens", request.maxTokens)
            add("messages", messagesJson(request.messages, scrub = !isLocal))
            if (request.tools.isNotEmpty()) {
                add("tools", gson.toJsonTree(request.tools))
                addProperty("tool_choice", "auto")
            }
        }

        val builder = Request.Builder()
            .url(ep.baseUrl.trimEnd('/') + "/chat/completions")
            .post(gson.toJson(body).toRequestBody("application/json".toMediaType()))
        if (ep.apiKey.isNotBlank()) builder.header("Authorization", "Bearer ${ep.apiKey}")

        client.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            // Never put the request (and therefore the key) into an error message.
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: ${text.take(200)}")
            parse(text, ep)
        }
    }

    private fun messagesJson(messages: List<ChatMessage>, scrub: Boolean): JsonArray {
        val arr = JsonArray()
        for (m in messages) {
            val o = JsonObject()
            o.addProperty("role", m.role)
            // Secrets never leave the device for cloud models.
            o.addProperty("content", if (scrub) security.sanitizeEgress(m.content) else m.content)
            if (m.role == "tool") {
                m.toolCallId?.let { o.addProperty("tool_call_id", it) }
            }
            if (m.toolCalls.isNotEmpty()) {
                val calls = JsonArray()
                m.toolCalls.forEach { c ->
                    calls.add(JsonObject().apply {
                        addProperty("id", c.id)
                        addProperty("type", "function")
                        add("function", JsonObject().apply {
                            addProperty("name", c.name)
                            addProperty("arguments", c.argumentsJson)
                        })
                    })
                }
                o.add("tool_calls", calls)
            }
            arr.add(o)
        }
        return arr
    }

    private fun parse(text: String, ep: ApiEndpoint): BrainResponse {
        val root = JsonParser.parseString(text).asJsonObject
        val choice = root.getAsJsonArray("choices")?.firstOrNull()?.asJsonObject
            ?: throw IOException("Model returned no choices")
        val message = choice.getAsJsonObject("message")
        val content = message?.get("content")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        val calls = message?.getAsJsonArray("tool_calls")?.mapNotNull { el ->
            val c = el.asJsonObject
            val fn = c.getAsJsonObject("function") ?: return@mapNotNull null
            ToolCallRef(
                id = c.get("id")?.asString ?: java.util.UUID.randomUUID().toString(),
                name = fn.get("name")?.asString ?: return@mapNotNull null,
                argumentsJson = fn.get("arguments")?.asString ?: "{}"
            )
        }.orEmpty()
        return BrainResponse(
            content = content,
            model = root.get("model")?.asString ?: ep.model,
            provider = ep.provider,
            finishReason = choice.get("finish_reason")?.takeIf { !it.isJsonNull }?.asString ?: "stop",
            toolCalls = calls,
            usageTokens = root.getAsJsonObject("usage")?.get("total_tokens")?.asInt ?: 0,
            raw = ""
        )
    }
}
