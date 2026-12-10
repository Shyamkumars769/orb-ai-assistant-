package com.orb.assistant.security.feature

/**
 * Persistent store for feature enable/disable state and audit history.
 * Android implementation will use EncryptedSharedPreferences.
 * This interface keeps the core module free of Android dependencies.
 */
interface FeatureStore {

    /** Returns true if the feature is currently enabled. */
    fun isEnabled(featureId: String): Boolean

    /** Enable or disable a feature. Auditing is done by FeatureGate; stores only persist state. */
    fun setEnabled(featureId: String, enabled: Boolean)

    /** Returns the full map of featureId → enabled. */
    fun getAllStates(): Map<String, Boolean>

    /** Append an audit entry. */
    fun recordAudit(entry: FeatureAuditEntry)

    /** Return the most recent audit entries (newest first). */
    fun getAuditLog(limit: Int = 100): List<FeatureAuditEntry>

    /** Clear all stored states (used for factory reset). */
    fun clear()
}

data class FeatureAuditEntry(
    val timestampMillis: Long,
    val featureId: String,
    val action: String,          // "enabled" | "disabled" | "blocked" | "temp_enabled"
    val reason: String? = null,
    val actor: String = "user"   // "user" | "system" | "skill"
)

/**
 * In-memory implementation useful for unit tests and early development.
 * Production Android code must use an encrypted implementation.
 */
class InMemoryFeatureStore : FeatureStore {

    private val states = mutableMapOf<String, Boolean>()
    private val audit = mutableListOf<FeatureAuditEntry>()

    init {
        // Seed with defaults
        Features.ALL.forEach { def ->
            states[def.id] = def.defaultEnabled
        }
    }

    override fun isEnabled(featureId: String): Boolean {
        return states[featureId] ?: Features.get(featureId)?.defaultEnabled ?: false
    }

    override fun setEnabled(featureId: String, enabled: Boolean) {
        states[featureId] = enabled
    }

    override fun getAllStates(): Map<String, Boolean> = states.toMap()

    override fun recordAudit(entry: FeatureAuditEntry) {
        audit.add(0, entry)
        if (audit.size > 1000) {
            audit.subList(1000, audit.size).clear()
        }
    }

    override fun getAuditLog(limit: Int): List<FeatureAuditEntry> =
        audit.take(limit)

    override fun clear() {
        states.clear()
        audit.clear()
        Features.ALL.forEach { def ->
            states[def.id] = def.defaultEnabled
        }
    }
}
