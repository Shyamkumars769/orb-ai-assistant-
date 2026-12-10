package com.orb.assistant.data.dto

/**
 * Plain storage shapes serialized with Gson. Enums are stored as strings so renaming or
 * reordering enum entries (or R8 minification) can never corrupt saved data.
 * Kept by proguard-rules.pro.
 */
data class StoredAudit(
    val t: Long = 0L,
    val feature: String = "",
    val action: String = "",
    val reason: String? = null,
    val actor: String = "user"
)

data class StoredPolicy(
    val pkg: String = "",
    val label: String = "",
    val category: String = "UNKNOWN",
    val level: String = "READ_ONLY",
    val features: List<String> = emptyList()
)

data class StoredMemory(
    val id: String = "",
    val type: String = "NOTE",
    val key: String = "",
    val content: String = "",
    val created: Long = 0L,
    val updated: Long = 0L,
    val importance: Int = 5,
    val tags: List<String> = emptyList(),
    val expires: Long? = null,
    val source: String = "user"
)

data class StoredEndpoint(
    val id: String = "",
    val name: String = "",
    val provider: String = "CUSTOM",
    val baseUrl: String = "",
    val model: String = "",
    val priority: Int = 100,
    val enabled: Boolean = true,
    val supportsUncensored: Boolean = false,
    val maxTokens: Int = 4096
)
