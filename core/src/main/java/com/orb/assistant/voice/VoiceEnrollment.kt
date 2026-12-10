package com.orb.assistant.voice

import java.util.UUID

/**
 * Manages enrollment and re-enrollment of the user's voice.
 *
 * Actual audio capture and embedding extraction happen on the Android side.
 * This class only orchestrates metadata and state transitions.
 */
class VoiceEnrollment(
    private val store: VoiceStore
) {

    sealed class EnrollmentState {
        data object NotEnrolled : EnrollmentState()
        data class InProgress(
            val profileId: String,
            val samplesCollected: Int,
            val samplesRequired: Int
        ) : EnrollmentState()
        data class Ready(val profileCount: Int) : EnrollmentState()
        data class Disabled(val profileCount: Int) : EnrollmentState()
    }

    fun currentState(samplesRequired: Int = 3): EnrollmentState {
        val profiles = store.getProfiles()
        val active = profiles.filter { it.isActive }

        return when {
            profiles.isEmpty() -> EnrollmentState.NotEnrolled
            active.isEmpty() -> EnrollmentState.Disabled(profiles.size)
            else -> EnrollmentState.Ready(active.size)
        }
    }

    /**
     * Start a new enrollment session.
     * Returns the new profile id that the Android layer should attach audio samples to.
     */
    fun startEnrollment(label: String = "Primary"): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val profile = VoiceProfile(
            id = id,
            label = label.ifBlank { "Primary" },
            createdAtMillis = now,
            updatedAtMillis = now,
            sampleCount = 0,
            isActive = false,          // becomes active only after enough samples
            modelRef = null
        )
        store.putProfile(profile)
        return id
    }

    /**
     * Called by the Android layer after each successful sample is processed.
     */
    fun recordSample(profileId: String, modelRef: String? = null): VoiceProfile? {
        val existing = store.getProfile(profileId) ?: return null
        val updated = existing.copy(
            sampleCount = existing.sampleCount + 1,
            updatedAtMillis = System.currentTimeMillis(),
            modelRef = modelRef ?: existing.modelRef
        )
        store.putProfile(updated)
        return updated
    }

    /**
     * Finalize enrollment once enough samples have been collected.
     */
    fun completeEnrollment(profileId: String, minSamples: Int = 3): Boolean {
        val profile = store.getProfile(profileId) ?: return false
        if (profile.sampleCount < minSamples) return false

        val activated = profile.copy(
            isActive = true,
            updatedAtMillis = System.currentTimeMillis()
        )
        store.putProfile(activated)

        // Enable voice lock once we have at least one active profile
        val config = store.getConfig()
        if (!config.enabled) {
            store.setConfig(config.copy(enabled = true))
        }
        return true
    }

    /**
     * Re-enroll / replace an existing profile (user wants to change their voice).
     */
    fun reEnroll(oldProfileId: String, newLabel: String? = null): String {
        store.removeProfile(oldProfileId)
        return startEnrollment(newLabel ?: "Primary")
    }

    fun disableProfile(profileId: String) {
        val profile = store.getProfile(profileId) ?: return
        store.putProfile(profile.copy(isActive = false, updatedAtMillis = System.currentTimeMillis()))
    }

    fun enableProfile(profileId: String) {
        val profile = store.getProfile(profileId) ?: return
        store.putProfile(profile.copy(isActive = true, updatedAtMillis = System.currentTimeMillis()))
    }

    fun deleteProfile(profileId: String) {
        store.removeProfile(profileId)
        if (store.getActiveProfiles().isEmpty()) {
            // No active voices left → turn lock off
            store.setConfig(store.getConfig().copy(enabled = false))
        }
    }

    fun setEnabled(enabled: Boolean) {
        store.setConfig(store.getConfig().copy(enabled = enabled))
    }

    fun isEnabled(): Boolean = store.getConfig().enabled
}
