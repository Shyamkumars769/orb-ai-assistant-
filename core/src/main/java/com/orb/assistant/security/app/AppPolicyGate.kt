package com.orb.assistant.security.app

import com.orb.assistant.security.feature.FeatureGate

/**
 * Decides whether a specific feature may be used while a given app is in the foreground
 * (or is the target of an action).
 */
class AppPolicyGate(
    private val store: AppPolicyStore,
    private val featureGate: FeatureGate
) {

    sealed class Decision {
        data object Allowed : Decision()
        data class Denied(val reason: String) : Decision()
    }

    /**
     * Check whether [featureId] is allowed for the given [packageName].
     * Both the global FeatureGate and the per-app policy must allow it.
     */
    fun check(packageName: String, featureId: String): Decision {
        // First the global feature gate
        when (val fg = featureGate.check(featureId)) {
            is FeatureGate.Decision.Denied ->
                return Decision.Denied(fg.reason)
            is FeatureGate.Decision.RequiresBiometric ->
                return Decision.Denied(fg.reason)
            is FeatureGate.Decision.Allowed -> Unit
        }

        val policy = store.getPolicy(packageName)

        return when (policy.accessLevel) {
            AccessLevel.BLOCKED ->
                Decision.Denied("App is blocked: ${policy.label} ($packageName)")

            AccessLevel.FULL ->
                Decision.Allowed

            AccessLevel.READ_ONLY -> {
                val readOnlyFeatures = setOf("screen.read", "notification.read", "app.launch")
                if (featureId in readOnlyFeatures) {
                    Decision.Allowed
                } else {
                    Decision.Denied("App is READ_ONLY — feature $featureId not permitted")
                }
            }

            AccessLevel.CUSTOM -> {
                if (featureId in policy.allowedFeatures) {
                    Decision.Allowed
                } else {
                    Decision.Denied("Feature $featureId not in custom allow-list for ${policy.label}")
                }
            }
        }
    }

    fun isAllowed(packageName: String, featureId: String): Boolean =
        check(packageName, featureId) is Decision.Allowed

    fun getEffectiveLevel(packageName: String): AccessLevel =
        store.getPolicy(packageName).accessLevel
}
