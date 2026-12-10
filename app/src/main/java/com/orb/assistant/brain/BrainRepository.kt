package com.orb.assistant.brain

import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.orb.assistant.data.dto.StoredEndpoint
import com.orb.assistant.security.SecurityContext
import okhttp3.OkHttpClient

/**
 * Persists endpoints (URL / model in the encrypted prefs file, API key under its own encrypted
 * entry) and keeps [ApiKeyPool] and [BrainHost] in sync with them.
 */
class BrainRepository(
    private val prefs: SharedPreferences,
    private val gson: Gson,
    val pool: ApiKeyPool,
    val host: BrainHost,
    private val client: OkHttpClient,
    private val security: SecurityContext
) {
    init {
        val stored: List<StoredEndpoint> = try {
            gson.fromJson(prefs.getString(KEY, null) ?: "[]", object : TypeToken<List<StoredEndpoint>>() {}.type)
        } catch (_: Exception) { emptyList() }
        stored.forEach { register(it.toEndpoint(prefs.getString(keyFor(it.id), "") ?: "")) }
    }

    fun endpoints(): List<ApiEndpoint> = pool.getAll()

    fun save(endpoint: ApiEndpoint) {
        prefs.edit().putString(keyFor(endpoint.id), endpoint.apiKey).apply()
        register(endpoint)
        persistList()
    }

    fun remove(id: String) {
        pool.remove(id)
        prefs.edit().remove(keyFor(id)).apply()
        persistList()
    }

    fun setEnabled(id: String, enabled: Boolean) {
        val ep = pool.get(id) ?: return
        save(ep.copy(enabled = enabled, health = KeyHealth.UNKNOWN, failureCount = 0))
    }

    private fun register(ep: ApiEndpoint) {
        pool.add(ep)
        host.registerBackend(ep.id, OpenAiCompatibleBackend(ep.id, pool, client, gson, security))
    }

    private fun persistList() {
        val list = pool.getAll().map {
            StoredEndpoint(it.id, it.name, it.provider.name, it.baseUrl, it.model, it.priority, it.enabled, it.supportsUncensored, it.maxTokens)
        }
        prefs.edit().putString(KEY, gson.toJson(list)).apply()
    }

    private fun StoredEndpoint.toEndpoint(key: String) = ApiEndpoint(
        id = id, name = name,
        provider = runCatching { Provider.valueOf(provider) }.getOrDefault(Provider.CUSTOM),
        baseUrl = baseUrl, apiKey = key, model = model, priority = priority, enabled = enabled,
        supportsUncensored = supportsUncensored, maxTokens = maxTokens
    )

    companion object {
        private const val KEY = "brain.endpoints"
        private fun keyFor(id: String) = "brain.key.$id"

        /** Defaults offered in the API Keys screen. */
        val PRESETS: List<Triple<Provider, String, String>> = listOf(
            Triple(Provider.LOCAL, "http://10.0.2.2:11434/v1", "llama3.2"),
            Triple(Provider.GROQ, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
            Triple(Provider.OPENROUTER, "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
            Triple(Provider.OPENAI, "https://api.openai.com/v1", "gpt-4o-mini"),
            Triple(Provider.ANTHROPIC, "https://api.anthropic.com/v1", "claude-sonnet-5-5")
        )
    }
}
