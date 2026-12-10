package com.orb.assistant.voice

/**
 * Status of a voice enrollment.
 */
enum class EnrollmentStatus {
    /** User has not enrolled any voice yet. */
    NONE,
    /** Enrollment in progress (collecting samples). */
    IN_PROGRESS,
    /** At least one voice profile is active. */
    ACTIVE,
    /** Enrollment exists but has been disabled by the user. */
    DISABLED
}

/**
 * A single enrolled voice profile.
 * The actual audio embeddings / model data live in the Android layer;
 * this holds only metadata so the core module stays pure Kotlin.
 */
data class VoiceProfile(
    val id: String,
    val label: String,                    // e.g. "Primary", "Backup"
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val sampleCount: Int = 0,             // how many utterances were used
    val isActive: Boolean = true,
    /** Opaque reference to the on-device model / embedding store (Android side). */
    val modelRef: String? = null
)

/**
 * Result of a verification attempt.
 */
sealed class VerificationResult {
    data class Matched(
        val profileId: String,
        val confidence: Float             // 0.0 – 1.0
    ) : VerificationResult()

    data class NotMatched(
        val reason: String,
        val bestConfidence: Float = 0f
    ) : VerificationResult()

    data class Error(val message: String) : VerificationResult()

    data object Skipped : VerificationResult()  // voice lock disabled
}

/**
 * Overall voice-lock configuration.
 */
data class VoiceLockConfig(
    val enabled: Boolean = false,
    val requireOnEveryTurn: Boolean = true,   // if false, only on high-risk actions
    val minConfidence: Float = 0.72f,         // threshold to accept a match
    val allowBiometricFallback: Boolean = true,
    val maxFailedAttempts: Int = 5,
    val lockoutDurationMillis: Long = 5 * 60 * 1000L  // 5 minutes
)
