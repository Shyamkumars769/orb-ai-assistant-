package com.orb.assistant.memory

import java.util.UUID

/**
 * High-level API for reading and writing Orb's durable memory.
 * All writes go through here so we can enforce importance, expiry, and audit later.
 */
class MemoryManager(
    private val store: MemoryStore
) {

    /** Remember a long-lived fact about the user. */
    fun rememberFact(
        key: String,
        content: String,
        importance: Int = 7,
        tags: Set<String> = emptySet()
    ): MemoryEntry {
        return upsert(
            type = MemoryType.FACT,
            key = key,
            content = content,
            importance = importance.coerceIn(1, 10),
            tags = tags,
            source = "user"
        )
    }

    /** Store a user preference. */
    fun setPreference(key: String, value: String, importance: Int = 6): MemoryEntry {
        return upsert(
            type = MemoryType.PREFERENCE,
            key = "pref.$key",
            content = value,
            importance = importance.coerceIn(1, 10),
            source = "user"
        )
    }

    fun getPreference(key: String): String? =
        store.getByKey("pref.$key")?.content

    /** Record an explicit instruction from the user. */
    fun rememberInstruction(instruction: String, importance: Int = 9): MemoryEntry {
        return upsert(
            type = MemoryType.INSTRUCTION,
            key = "instruction.${System.currentTimeMillis()}",
            content = instruction,
            importance = importance.coerceIn(1, 10),
            source = "user"
        )
    }

    /** Add a note / diary entry written by Orb itself. */
    fun addNote(content: String, importance: Int = 4, tags: Set<String> = emptySet()): MemoryEntry {
        return upsert(
            type = MemoryType.NOTE,
            key = "note.${System.currentTimeMillis()}",
            content = content,
            importance = importance.coerceIn(1, 10),
            tags = tags,
            source = "system"
        )
    }

    /**
     * Memory the *model* asked to save (e.g. via the remember tool). It is stored as an
     * unverified low-importance note and can never become an instruction, so text injected
     * from a web page cannot plant permanent behaviour.
     */
    fun rememberFromModel(key: String, value: String): MemoryEntry =
        upsert(
            type = MemoryType.NOTE,
            key = "model.${key.take(60)}",
            content = value.take(500),
            importance = 3,
            source = "inference"
        )

    /** Store a short summary of a conversation turn or session. */
    fun rememberConversation(
        summary: String,
        importance: Int = 5,
        tags: Set<String> = emptySet()
    ): MemoryEntry {
        return upsert(
            type = MemoryType.CONVERSATION,
            key = "conv.${System.currentTimeMillis()}",
            content = summary,
            importance = importance.coerceIn(1, 10),
            tags = tags,
            source = "inference"
        )
    }

    /** Temporary context that expires after [ttlMillis]. */
    fun setContext(
        key: String,
        content: String,
        ttlMillis: Long = 30 * 60 * 1000L // 30 minutes default
    ): MemoryEntry {
        val now = System.currentTimeMillis()
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            type = MemoryType.CONTEXT,
            key = "ctx.$key",
            content = content,
            createdAtMillis = now,
            updatedAtMillis = now,
            importance = 3,
            expiresAtMillis = now + ttlMillis,
            source = "system"
        )
        store.put(entry)
        return entry
    }

    fun getFact(key: String): String? = store.getByKey(key)?.content

    fun getAllFacts(): List<MemoryEntry> = store.getByType(MemoryType.FACT)

    fun getAllInstructions(): List<MemoryEntry> = store.getByType(MemoryType.INSTRUCTION)

    fun search(query: String, limit: Int = 15): List<MemoryEntry> =
        store.search(query, limit)

    fun forget(key: String) {
        store.removeByKey(key)
        store.removeByKey("pref.$key")
        store.removeByKey("ctx.$key")
    }

    fun forgetId(id: String) {
        store.remove(id)
    }

    /** Build a compact context string suitable for injection into a system prompt. */
    fun buildContextSnippet(maxChars: Int = 2000): String {
        store.clearExpired()
        val important = store.getAll()
            .sortedWith(compareByDescending<MemoryEntry> { it.importance }
                .thenByDescending { it.updatedAtMillis })
            .take(40)

        val sb = StringBuilder()
        for (e in important) {
            // Only the user can create standing instructions.
            if (e.type == MemoryType.INSTRUCTION && e.source != "user") continue
            val line = if (e.source == "inference" && e.type == MemoryType.NOTE) {
                "Unverified note (saved by the assistant, not the user): ${e.content}"
            } else when (e.type) {
                MemoryType.FACT -> "Fact: ${e.key} = ${e.content}"
                MemoryType.PREFERENCE -> "Preference: ${e.key.removePrefix("pref.")} = ${e.content}"
                MemoryType.INSTRUCTION -> "Instruction: ${e.content}"
                MemoryType.NOTE -> "Note: ${e.content}"
                MemoryType.CONVERSATION -> "Past: ${e.content}"
                MemoryType.CONTEXT -> "Context: ${e.content}"
            }
            if (sb.length + line.length + 1 > maxChars) break
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
        }
        return sb.toString()
    }

    private fun upsert(
        type: MemoryType,
        key: String,
        content: String,
        importance: Int,
        tags: Set<String> = emptySet(),
        source: String
    ): MemoryEntry {
        val now = System.currentTimeMillis()
        val existing = store.getByKey(key)
        val entry = if (existing != null) {
            existing.copy(
                content = content,
                updatedAtMillis = now,
                importance = importance,
                tags = tags,
                source = source
            )
        } else {
            MemoryEntry(
                id = UUID.randomUUID().toString(),
                type = type,
                key = key,
                content = content,
                createdAtMillis = now,
                updatedAtMillis = now,
                importance = importance,
                tags = tags,
                source = source
            )
        }
        store.put(entry)
        return entry
    }
}
