package com.orb.assistant.voice

/**
 * Gate that decides whether the current speaker is allowed to proceed.
 * Used before high-risk actions or (when configured) before every turn.
 */
class VoiceLockGate(
    private val store: VoiceStore,
    private val verifier: VoiceVerifier
) {

    sealed class Decision {
        data object Allowed : Decision()
        data object VoiceLockDisabled : Decision()
        data class RequiresVoice(val reason: String) : Decision()
        data class RequiresBiometricFallback(val reason: String) : Decision()
        data class Denied(val reason: String) : Decision()
        data class LockedOut(val untilMillis: Long, val reason: String) : Decision()
    }

    /**
     * Quick check without audio: is voice lock even active?
     */
    fun isLockActive(): Boolean {
        val config = store.getConfig()
        if (!config.enabled) return false
        return store.getActiveProfiles().isNotEmpty()
    }

    /**
     * Evaluate whether the caller may proceed.
     * If a voice sample is available, pass [audioRef]; otherwise the gate
     * will demand one (or biometric fallback).
     */
    fun check(audioRef: String? = null, highRiskAction: Boolean = false): Decision {
        val config = store.getConfig()

        // Lock completely off
        if (!config.enabled || store.getActiveProfiles().isEmpty()) {
            return Decision.VoiceLockDisabled
        }

        // Only enforce on high-risk actions when configured that way
        if (!config.requireOnEveryTurn && !highRiskAction) {
            return Decision.Allowed
        }

        // Lockout check
        val now = System.currentTimeMillis()
        val lockoutUntil = store.getLockoutUntilMillis()
        if (now < lockoutUntil) {
            return Decision.LockedOut(
                untilMillis = lockoutUntil,
                reason = "Too many failed voice attempts — try again later"
            )
        }

        // No sample provided yet → ask for one
        if (audioRef.isNullOrBlank()) {
            return Decision.RequiresVoice("Voice verification required")
        }

        if (!verifier.isReady()) {
            return if (config.allowBiometricFallback) {
                Decision.RequiresBiometricFallback("Voice verifier not ready — use biometric")
            } else {
                Decision.Denied("Voice verifier not available")
            }
        }

        // Run verification
        return when (val result = verifier.verify(audioRef)) {
            is VerificationResult.Matched -> {
                if (result.confidence >= config.minConfidence) {
                    store.setFailedAttempts(0)
                    Decision.Allowed
                } else {
                    handleFailure(config, "Confidence too low (${result.confidence})")
                }
            }
            is VerificationResult.NotMatched -> {
                handleFailure(config, result.reason)
            }
            is VerificationResult.Error -> {
                if (config.allowBiometricFallback) {
                    Decision.RequiresBiometricFallback(result.message)
                } else {
                    Decision.Denied(result.message)
                }
            }
            is VerificationResult.Skipped -> Decision.Allowed
        }
    }

    private fun handleFailure(config: VoiceLockConfig, reason: String): Decision {
        val attempts = store.getFailedAttempts() + 1
        store.setFailedAttempts(attempts)

        if (attempts >= config.maxFailedAttempts) {
            val until = System.currentTimeMillis() + config.lockoutDurationMillis
            store.setLockoutUntilMillis(until)
            store.setFailedAttempts(0)
            return Decision.LockedOut(until, "Too many failed attempts — locked out")
        }

        return if (config.allowBiometricFallback) {
            Decision.RequiresBiometricFallback("Voice not recognised ($reason). You can use biometric instead.")
        } else {
            Decision.Denied("Voice not recognised: $reason")
        }
    }

    fun resetFailedAttempts() {
        store.setFailedAttempts(0)
        store.setLockoutUntilMillis(0L)
    }
}
