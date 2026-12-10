package com.orb.assistant.update

/**
 * Checks a release feed (default: GitHub Releases API) for a newer APK.
 * Network I/O is performed by an injected [ReleaseFeed] so core stays pure.
 */
interface ReleaseFeed {
    /**
     * Returns the newest non-prerelease release that has an APK asset, or null.
     */
    suspend fun fetchLatestRelease(): ReleaseInfo?
}

class UpdateChecker(
    private val feed: ReleaseFeed,
    private val currentVersionName: String,
    private val currentVersionCode: Int
) {

    suspend fun check(): UpdateStatus {
        return try {
            val latest = feed.fetchLatestRelease()
            if (latest == null) {
                UpdateStatus(
                    result = UpdateCheckResult.ERROR,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    message = "No release found"
                )
            } else if (latest.versionCode > currentVersionCode) {
                UpdateStatus(
                    result = UpdateCheckResult.UPDATE_AVAILABLE,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    latest = latest,
                    message = "Update available: ${latest.versionName}"
                )
            } else {
                UpdateStatus(
                    result = UpdateCheckResult.UP_TO_DATE,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    latest = latest,
                    message = "You are on the latest version"
                )
            }
        } catch (e: Exception) {
            UpdateStatus(
                result = UpdateCheckResult.ERROR,
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode,
                message = e.message ?: "Update check failed"
            )
        }
    }
}

/**
 * Parses a simple version string like "1.2.3" into a comparable integer (1_002_003).
 * Falls back to 0 on parse failure.
 */
object VersionCodes {
    fun fromName(versionName: String): Int {
        val parts = versionName.trim().removePrefix("v")
            .split('.')
            .mapNotNull { it.toIntOrNull() }
        if (parts.isEmpty()) return 0
        val major = parts.getOrElse(0) { 0 }
        val minor = parts.getOrElse(1) { 0 }
        val patch = parts.getOrElse(2) { 0 }
        return major * 1_000_000 + minor * 1_000 + patch
    }
}
