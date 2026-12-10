package com.orb.assistant.security.app

/**
 * Persistent store for per-app access policies.
 * Android implementation will use EncryptedSharedPreferences.
 */
interface AppPolicyStore {

    fun getPolicy(packageName: String): AppPolicy

    fun setPolicy(policy: AppPolicy)

    fun getAllPolicies(): List<AppPolicy>

    fun removePolicy(packageName: String)

    fun clear()
}

/**
 * In-memory implementation for tests and early development.
 * Seeds itself with the default classifications.
 */
class InMemoryAppPolicyStore : AppPolicyStore {

    private val policies = mutableMapOf<String, AppPolicy>()

    init {
        DefaultAppPolicies.DEFAULTS.forEach { policy ->
            policies[policy.packageName] = policy
        }
    }

    override fun getPolicy(packageName: String): AppPolicy {
        return policies[packageName]
            ?: DefaultAppPolicies.getOrDefault(packageName)
    }

    override fun setPolicy(policy: AppPolicy) {
        policies[policy.packageName] = policy.copy(userModified = true)
    }

    override fun getAllPolicies(): List<AppPolicy> {
        return policies.values.sortedBy { it.label.lowercase() }
    }

    override fun removePolicy(packageName: String) {
        policies.remove(packageName)
    }

    override fun clear() {
        policies.clear()
        DefaultAppPolicies.DEFAULTS.forEach { policy ->
            policies[policy.packageName] = policy
        }
    }
}
