package com.orb.assistant.voice

/**
 * Persistent store for voice profiles and lock configuration.
 * Android implementation will keep embeddings in encrypted storage / Keystore-backed files.
 */
interface VoiceStore {

    fun getConfig(): VoiceLockConfig

    fun setConfig(config: VoiceLockConfig)

    fun getProfiles(): List<VoiceProfile>

    fun getActiveProfiles(): List<VoiceProfile>

    fun getProfile(id: String): VoiceProfile?

    fun putProfile(profile: VoiceProfile)

    fun removeProfile(id: String)

    fun clearAll()

    fun getFailedAttempts(): Int

    fun setFailedAttempts(count: Int)

    fun getLockoutUntilMillis(): Long

    fun setLockoutUntilMillis(until: Long)
}

/**
 * In-memory implementation for development and tests.
 */
class InMemoryVoiceStore : VoiceStore {

    private var config = VoiceLockConfig()
    private val profiles = mutableMapOf<String, VoiceProfile>()
    private var failedAttempts = 0
    private var lockoutUntil = 0L

    override fun getConfig(): VoiceLockConfig = config

    override fun setConfig(config: VoiceLockConfig) {
        this.config = config
    }

    override fun getProfiles(): List<VoiceProfile> =
        profiles.values.sortedBy { it.createdAtMillis }

    override fun getActiveProfiles(): List<VoiceProfile> =
        profiles.values.filter { it.isActive }.sortedBy { it.createdAtMillis }

    override fun getProfile(id: String): VoiceProfile? = profiles[id]

    override fun putProfile(profile: VoiceProfile) {
        profiles[profile.id] = profile
    }

    override fun removeProfile(id: String) {
        profiles.remove(id)
    }

    override fun clearAll() {
        profiles.clear()
        failedAttempts = 0
        lockoutUntil = 0L
        config = VoiceLockConfig()
    }

    override fun getFailedAttempts(): Int = failedAttempts

    override fun setFailedAttempts(count: Int) {
        failedAttempts = count.coerceAtLeast(0)
    }

    override fun getLockoutUntilMillis(): Long = lockoutUntil

    override fun setLockoutUntilMillis(until: Long) {
        lockoutUntil = until
    }
}
