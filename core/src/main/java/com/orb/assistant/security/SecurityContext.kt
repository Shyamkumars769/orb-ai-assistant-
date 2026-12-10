package com.orb.assistant.security

import com.orb.assistant.security.app.AppPolicyGate
import com.orb.assistant.security.app.AppPolicyStore
import com.orb.assistant.security.app.InMemoryAppPolicyStore
import com.orb.assistant.security.feature.FeatureGate
import com.orb.assistant.security.feature.FeatureStore
import com.orb.assistant.security.feature.InMemoryFeatureStore
import com.orb.assistant.security.sanitize.ContentSanitizer
import com.orb.assistant.security.sanitize.RuleCategory
import com.orb.assistant.security.sanitize.SanitizeResult

/**
 * Wires the security pillars together. Provided as a singleton via Hilt in the app.
 */
class SecurityContext(
    val featureStore: FeatureStore = InMemoryFeatureStore(),
    val appPolicyStore: AppPolicyStore = InMemoryAppPolicyStore(),
    val biometricSession: BiometricSession = BiometricSession()
) {
    val featureGate: FeatureGate = FeatureGate(featureStore, biometricSession)
    val appPolicyGate: AppPolicyGate = AppPolicyGate(appPolicyStore, featureGate)

    /**
     * Single entry point used by the dispatcher before any tool runs.
     * Returns true only if the feature gate (including a valid biometric session for
     * HIGH/CRITICAL features) and the per-app policy both allow it.
     */
    fun canUseFeature(packageName: String?, featureId: String): Boolean {
        if (featureGate.check(featureId) !is FeatureGate.Decision.Allowed) return false
        return if (packageName != null) appPolicyGate.isAllowed(packageName, featureId) else true
    }

    /** Human-readable reason a feature is blocked, or null if it is allowed. */
    fun denyReason(packageName: String?, featureId: String): String? {
        when (val d = featureGate.check(featureId)) {
            is FeatureGate.Decision.Denied -> return d.reason
            is FeatureGate.Decision.RequiresBiometric -> return d.reason
            is FeatureGate.Decision.Allowed -> Unit
        }
        if (packageName != null) {
            val d = appPolicyGate.check(packageName, featureId)
            if (d is AppPolicyGate.Decision.Denied) return d.reason
        }
        return null
    }

    /**
     * Sanitize text before it goes to any model. Honors the content.sanitize and
     * injection.detect toggles at call time (they are read from the store every time,
     * so changing a toggle takes effect immediately).
     */
    fun sanitizeForModel(text: String, currentPackage: String? = null): SanitizeResult {
        val master = featureStore.isEnabled("content.sanitize")
        val categories = RuleCategory.entries.filter {
            it != RuleCategory.INJECTION || featureStore.isEnabled("injection.detect")
        }.toSet()
        return ContentSanitizer(enabledCategories = categories, masterEnabled = master)
            .sanitize(text, currentPackage)
    }

    /**
     * Last line of defence before text leaves the device for a cloud model: removes
     * secrets (credentials, financial numbers, crypto keys / seed phrases). Personal data
     * the user typed on purpose (names, emails) is left alone. Honors data.egress.sanitize.
     */
    fun sanitizeEgress(text: String): String {
        if (!featureStore.isEnabled("data.egress.sanitize")) return text
        return ContentSanitizer(
            enabledCategories = setOf(RuleCategory.CREDENTIAL, RuleCategory.FINANCIAL, RuleCategory.CRYPTO),
            masterEnabled = true
        ).sanitize(text).sanitizedText
    }
}
