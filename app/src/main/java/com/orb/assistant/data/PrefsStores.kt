package com.orb.assistant.data

import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.orb.assistant.data.dto.StoredAudit
import com.orb.assistant.data.dto.StoredMemory
import com.orb.assistant.data.dto.StoredPolicy
import com.orb.assistant.memory.MemoryEntry
import com.orb.assistant.memory.MemoryStore
import com.orb.assistant.memory.MemoryType
import com.orb.assistant.security.app.AccessLevel
import com.orb.assistant.security.app.AppCategory
import com.orb.assistant.security.app.AppPolicy
import com.orb.assistant.security.app.AppPolicyStore
import com.orb.assistant.security.app.DefaultAppPolicies
import com.orb.assistant.security.feature.FeatureAuditEntry
import com.orb.assistant.security.feature.FeatureStore
import com.orb.assistant.security.feature.Features

private inline fun <reified T> Gson.fromJsonOrNull(json: String?): T? =
    if (json.isNullOrBlank()) null
    else try { fromJson<T>(json, object : TypeToken<T>() {}.type) } catch (_: Exception) { null }

/** Feature switches + audit log, persisted encrypted. */
class PrefsFeatureStore(
    private val prefs: SharedPreferences,
    private val gson: Gson
) : FeatureStore {

    private val lock = Any()
    private val states: MutableMap<String, Boolean> =
        (gson.fromJsonOrNull<Map<String, Boolean>>(prefs.getString(KEY_STATES, null)) ?: emptyMap()).toMutableMap()
    private val audit: MutableList<StoredAudit> =
        (gson.fromJsonOrNull<List<StoredAudit>>(prefs.getString(KEY_AUDIT, null)) ?: emptyList()).toMutableList()

    override fun isEnabled(featureId: String): Boolean = synchronized(lock) {
        states[featureId] ?: Features.get(featureId)?.defaultEnabled ?: false
    }

    override fun setEnabled(featureId: String, enabled: Boolean) = synchronized(lock) {
        if (Features.get(featureId) == null) return@synchronized
        states[featureId] = enabled
        prefs.edit().putString(KEY_STATES, gson.toJson(states)).apply()
    }

    override fun getAllStates(): Map<String, Boolean> = synchronized(lock) {
        Features.ALL.associate { it.id to (states[it.id] ?: it.defaultEnabled) }
    }

    override fun recordAudit(entry: FeatureAuditEntry) = synchronized(lock) {
        audit.add(0, StoredAudit(entry.timestampMillis, entry.featureId, entry.action, entry.reason, entry.actor))
        while (audit.size > MAX_AUDIT) audit.removeAt(audit.lastIndex)
        prefs.edit().putString(KEY_AUDIT, gson.toJson(audit)).apply()
    }

    override fun getAuditLog(limit: Int): List<FeatureAuditEntry> = synchronized(lock) {
        audit.take(limit).map { FeatureAuditEntry(it.t, it.feature, it.action, it.reason, it.actor) }
    }

    override fun clear() = synchronized(lock) {
        states.clear(); audit.clear()
        prefs.edit().remove(KEY_STATES).remove(KEY_AUDIT).apply()
    }

    private companion object {
        const val KEY_STATES = "features.states"
        const val KEY_AUDIT = "features.audit"
        const val MAX_AUDIT = 300
    }
}

/** Per-app policies. Only the user's overrides are stored; defaults come from [DefaultAppPolicies]. */
class PrefsAppPolicyStore(
    private val prefs: SharedPreferences,
    private val gson: Gson
) : AppPolicyStore {

    private val lock = Any()
    private val overrides: MutableMap<String, StoredPolicy> =
        (gson.fromJsonOrNull<List<StoredPolicy>>(prefs.getString(KEY, null)) ?: emptyList())
            .associateBy { it.pkg }.toMutableMap()

    private fun StoredPolicy.toPolicy() = AppPolicy(
        packageName = pkg,
        label = label.ifBlank { pkg },
        category = runCatching { AppCategory.valueOf(category) }.getOrDefault(AppCategory.UNKNOWN),
        // A corrupted level fails closed.
        accessLevel = runCatching { AccessLevel.valueOf(level) }.getOrDefault(AccessLevel.BLOCKED),
        allowedFeatures = features.toSet(),
        userModified = true
    )

    override fun getPolicy(packageName: String): AppPolicy = synchronized(lock) {
        overrides[packageName]?.toPolicy() ?: DefaultAppPolicies.getOrDefault(packageName)
    }

    override fun setPolicy(policy: AppPolicy) = synchronized(lock) {
        overrides[policy.packageName] = StoredPolicy(
            policy.packageName, policy.label, policy.category.name, policy.accessLevel.name, policy.allowedFeatures.toList()
        )
        save()
    }

    override fun getAllPolicies(): List<AppPolicy> = synchronized(lock) {
        val merged = DefaultAppPolicies.DEFAULTS.associateBy { it.packageName }.toMutableMap()
        overrides.values.forEach { merged[it.pkg] = it.toPolicy() }
        merged.values.sortedBy { it.label.lowercase() }
    }

    override fun removePolicy(packageName: String) = synchronized(lock) {
        overrides.remove(packageName); save()
    }

    override fun clear() = synchronized(lock) {
        overrides.clear(); save()
    }

    private fun save() = prefs.edit().putString(KEY, gson.toJson(overrides.values.toList())).apply()

    private companion object { const val KEY = "apps.overrides" }
}

/** Durable memory, persisted encrypted. */
class PrefsMemoryStore(
    private val prefs: SharedPreferences,
    private val gson: Gson
) : MemoryStore {

    private val lock = Any()
    private val entries: MutableMap<String, MemoryEntry> =
        (gson.fromJsonOrNull<List<StoredMemory>>(prefs.getString(KEY, null)) ?: emptyList())
            .map {
                MemoryEntry(
                    id = it.id,
                    type = runCatching { MemoryType.valueOf(it.type) }.getOrDefault(MemoryType.NOTE),
                    key = it.key, content = it.content,
                    createdAtMillis = it.created, updatedAtMillis = it.updated,
                    importance = it.importance, tags = it.tags.toSet(),
                    expiresAtMillis = it.expires, source = it.source
                )
            }.associateBy { it.id }.toMutableMap()

    private fun save() {
        val list = entries.values.map {
            StoredMemory(it.id, it.type.name, it.key, it.content, it.createdAtMillis, it.updatedAtMillis,
                it.importance, it.tags.toList(), it.expiresAtMillis, it.source)
        }
        prefs.edit().putString(KEY, gson.toJson(list)).apply()
    }

    override fun get(id: String) = synchronized(lock) { entries[id] }
    override fun getByKey(key: String) = synchronized(lock) { entries.values.firstOrNull { it.key == key && !it.isExpired() } }
    override fun getByType(type: MemoryType) = synchronized(lock) {
        entries.values.filter { it.type == type && !it.isExpired() }.sortedByDescending { it.importance }
    }
    override fun getAll() = synchronized(lock) { entries.values.filter { !it.isExpired() }.sortedByDescending { it.updatedAtMillis } }
    override fun search(query: String, limit: Int) = synchronized(lock) {
        val q = query.lowercase()
        entries.values.filter { !it.isExpired() }
            .filter { it.key.lowercase().contains(q) || it.content.lowercase().contains(q) || it.tags.any { t -> t.lowercase().contains(q) } }
            .sortedByDescending { it.importance }.take(limit)
    }
    override fun put(entry: MemoryEntry) = synchronized(lock) { entries[entry.id] = entry; save() }
    override fun remove(id: String) = synchronized(lock) { entries.remove(id); save() }
    override fun removeByKey(key: String) = synchronized(lock) {
        entries.values.removeAll { it.key == key }; save()
    }
    override fun clearExpired(now: Long) = synchronized(lock) {
        if (entries.values.removeAll { it.isExpired(now) }) save()
    }
    override fun clear() = synchronized(lock) { entries.clear(); save() }

    private companion object { const val KEY = "memory.entries" }
}
