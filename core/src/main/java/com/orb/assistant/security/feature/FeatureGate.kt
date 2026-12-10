package com.orb.assistant.security.feature

import com.orb.assistant.security.BiometricSession

/**
 * Central gate that decides whether a feature may be used.
 * Callers must never bypass this class.
 */
class FeatureGate(
    private val store: FeatureStore,
    val session: BiometricSession = BiometricSession()
) {

    sealed class Decision {
        data object Allowed : Decision()
        data class Denied(val reason: String) : Decision()
        data class RequiresBiometric(val featureId: String, val reason: String) : Decision()
    }

    /**
     * Check whether the feature is allowed right now.
     * Does not perform biometric authentication itself — that is the caller's responsibility
     * when the result is [RequiresBiometric].
     */
    fun check(featureId: String): Decision {
        val def = Features.get(featureId)
            ?: return Decision.Denied("Unknown feature: $featureId")

        // Dependency check
        for (dep in def.dependsOn) {
            if (!store.isEnabled(dep)) {
                return Decision.Denied("Depends on disabled feature: $dep")
            }
        }

        if (!store.isEnabled(featureId)) {
            return Decision.Denied("Feature is disabled: $featureId")
        }

        // High / Critical *capability* features need a fresh biometric session to be used.
        // Protective features (local-only, TLS, auth...) only restrict Orb, so using them is free.
        if (!def.protective &&
            def.requiresBiometric &&
            (def.risk == RiskLevel.HIGH || def.risk == RiskLevel.CRITICAL) &&
            !session.isValid()
        ) {
            return Decision.RequiresBiometric(
                featureId = featureId,
                reason = "Feature ${def.id} (${def.risk}) requires biometric confirmation"
            )
        }

        return Decision.Allowed
    }

    /** Convenience: true only when fully allowed (no biometric needed). */
    fun isAllowed(featureId: String): Boolean = check(featureId) is Decision.Allowed

    /**
     * Enable a feature. Returns a Decision indicating whether biometric is required first.
     * The actual setEnabled call should only happen after biometric success.
     */
    fun requestEnable(featureId: String): Decision {
        val def = Features.get(featureId)
            ?: return Decision.Denied("Unknown feature: $featureId")

        if (def.requiresBiometric && !session.isValid()) {
            return Decision.RequiresBiometric(
                featureId = featureId,
                reason = "Enabling ${def.id} requires biometric confirmation"
            )
        }
        store.setEnabled(featureId, true)
        auditChange(featureId, "enabled", if (def.requiresBiometric) "biometric session" else "no biometric needed")
        return Decision.Allowed
    }

    /**
     * Called after successful biometric authentication.
     */
    fun confirmEnableAfterBiometric(featureId: String) {
        if (Features.get(featureId) == null) return
        session.grant()
        store.setEnabled(featureId, true)
        auditChange(featureId, "enabled", "biometric confirmed")
    }

    /**
     * Disable a feature. Turning off a protective feature (local-only, payment detection,
     * TLS/auth...) needs biometric, otherwise anything with UI access could weaken Orb.
     * Turning off a capability feature is always allowed (it only reduces power).
     */
    fun disable(featureId: String): Decision {
        val def = Features.get(featureId)
            ?: return Decision.Denied("Unknown feature: $featureId")
        if (def.protective && !session.isValid()) {
            return Decision.RequiresBiometric(
                featureId = featureId,
                reason = "Disabling protective feature ${def.id} requires biometric confirmation"
            )
        }
        store.setEnabled(featureId, false)
        auditChange(featureId, "disabled", null)
        return Decision.Allowed
    }

    /** Call after the user passes BiometricPrompt, before retrying a blocked action. */
    fun onBiometricSuccess() = session.grant()

    private fun auditChange(featureId: String, action: String, reason: String?) {
        store.recordAudit(
            FeatureAuditEntry(
                timestampMillis = System.currentTimeMillis(),
                featureId = featureId,
                action = action,
                reason = reason
            )
        )
    }

    /** Temporary elevation for a single turn (if the temp.enable feature itself is on). */
    fun requestTemporaryEnable(featureId: String): Decision {
        if (!store.isEnabled("temp.enable")) {
            return Decision.Denied("Temporary elevation is disabled")
        }
        val def = Features.get(featureId)
            ?: return Decision.Denied("Unknown feature: $featureId")

        if (def.risk == RiskLevel.CRITICAL) {
            return Decision.RequiresBiometric(
                featureId = featureId,
                reason = "Temporary enable of CRITICAL feature requires biometric"
            )
        }
        // Caller is expected to treat this as allowed only for the current turn
        store.recordAudit(
            FeatureAuditEntry(
                timestampMillis = System.currentTimeMillis(),
                featureId = featureId,
                action = "temp_enabled",
                reason = "single-turn elevation"
            )
        )
        return Decision.Allowed
    }
}
