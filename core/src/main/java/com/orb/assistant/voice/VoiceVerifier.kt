package com.orb.assistant.voice

/**
 * Interface for the actual speaker-verification engine.
 * The real implementation (on-device model, Android API, or third-party SDK)
 * lives in the app module and is injected here.
 *
 * Core only defines the contract so the rest of the system can stay pure.
 */
interface VoiceVerifier {

    /**
     * Verify a raw audio sample (or a pre-computed embedding) against
     * the active enrolled profiles.
     *
     * @param audioRef opaque reference provided by the Android capture layer
     *                 (file path, byte array id, embedding id, etc.)
     */
    fun verify(audioRef: String): VerificationResult

    /**
     * Optional: check whether the verifier is ready (model loaded, etc.).
     */
    fun isReady(): Boolean = true
}

/**
 * Stub verifier used during development and unit tests.
 * Always returns NotMatched so that real behaviour must be supplied later.
 */
class StubVoiceVerifier : VoiceVerifier {
    override fun verify(audioRef: String): VerificationResult {
        return VerificationResult.NotMatched(
            reason = "Stub verifier — no real speaker model attached",
            bestConfidence = 0f
        )
    }

    override fun isReady(): Boolean = false
}
