package com.orb.assistant.memory

/**
 * Persistent store for Orb's on-device memory.
 * Android implementation will use EncryptedSharedPreferences or an encrypted Room database.
 * This interface keeps the core module free of Android dependencies.
 */
interface MemoryStore {

    fun get(id: String): MemoryEntry?

    fun getByKey(key: String): MemoryEntry?

    fun getByType(type: MemoryType): List<MemoryEntry>

    fun getAll(): List<MemoryEntry>

    fun search(query: String, limit: Int = 20): List<MemoryEntry>

    fun put(entry: MemoryEntry)

    fun remove(id: String)

    fun removeByKey(key: String)

    fun clearExpired(now: Long = System.currentTimeMillis())

    fun clear()
}

/**
 * In-memory implementation for tests and early development.
 * Production must use an encrypted store.
 */
class InMemoryMemoryStore : MemoryStore {

    private val entries = mutableMapOf<String, MemoryEntry>()

    override fun get(id: String): MemoryEntry? = entries[id]

    override fun getByKey(key: String): MemoryEntry? =
        entries.values.firstOrNull { it.key == key && !it.isExpired() }

    override fun getByType(type: MemoryType): List<MemoryEntry> =
        entries.values.filter { it.type == type && !it.isExpired() }
            .sortedByDescending { it.importance }

    override fun getAll(): List<MemoryEntry> =
        entries.values.filter { !it.isExpired() }
            .sortedByDescending { it.updatedAtMillis }

    override fun search(query: String, limit: Int): List<MemoryEntry> {
        val q = query.lowercase()
        return entries.values
            .filter { !it.isExpired() }
            .filter {
                it.key.lowercase().contains(q) ||
                it.content.lowercase().contains(q) ||
                it.tags.any { tag -> tag.lowercase().contains(q) }
            }
            .sortedByDescending { it.importance }
            .take(limit)
    }

    override fun put(entry: MemoryEntry) {
        entries[entry.id] = entry
    }

    override fun remove(id: String) {
        entries.remove(id)
    }

    override fun removeByKey(key: String) {
        val toRemove = entries.filter { it.value.key == key }.keys
        toRemove.forEach { entries.remove(it) }
    }

    override fun clearExpired(now: Long) {
        val expired = entries.filter { it.value.isExpired(now) }.keys
        expired.forEach { entries.remove(it) }
    }

    override fun clear() {
        entries.clear()
    }
}
