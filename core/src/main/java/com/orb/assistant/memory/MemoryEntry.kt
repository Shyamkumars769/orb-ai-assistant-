package com.orb.assistant.memory

/**
 * Types of durable memory Orb keeps about the user and itself.
 */
enum class MemoryType {
    /** Long-lived facts about the user (name, preferences, relationships, etc.). */
    FACT,

    /** User preference or setting that affects behaviour. */
    PREFERENCE,

    /** Summary or key point from a past conversation. */
    CONVERSATION,

    /** Orb's own notes / diary entries. */
    NOTE,

    /** Explicit instruction the user gave ("always do X", "never do Y"). */
    INSTRUCTION,

    /** Temporary context that expires (e.g. current task). */
    CONTEXT
}

/**
 * A single piece of durable memory.
 * All memory stays on-device unless the user explicitly enables a gated cloud sync.
 */
data class MemoryEntry(
    val id: String,
    val type: MemoryType,
    val key: String,                    // short stable key, e.g. "user.name", "pref.language"
    val content: String,                // the actual value / text
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val importance: Int = 5,            // 1 (low) … 10 (critical)
    val tags: Set<String> = emptySet(),
    val expiresAtMillis: Long? = null,  // null = never expires
    val source: String = "user"         // "user" | "system" | "inference" | "skill"
) {
    fun isExpired(now: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAtMillis ?: return false
        return now >= exp
    }
}
