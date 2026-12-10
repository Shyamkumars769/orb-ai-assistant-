package com.orb.assistant.security

/**
 * Short-lived proof that the user just passed biometric authentication.
 *
 * The UI layer calls [grant] after a successful BiometricPrompt. HIGH / CRITICAL
 * features are usable only while the session is valid, so a one-time unlock can
 * never become a permanent bypass.
 */
class BiometricSession(
    private val clock: () -> Long = System::currentTimeMillis,
    private val defaultDurationMillis: Long = 2 * 60 * 1000L
) {
    @Volatile
    private var validUntil: Long = 0L

    fun grant(durationMillis: Long = defaultDurationMillis) {
        validUntil = clock() + durationMillis.coerceIn(1_000L, 10 * 60 * 1000L)
    }

    fun revoke() {
        validUntil = 0L
    }

    fun isValid(): Boolean = clock() < validUntil
}
