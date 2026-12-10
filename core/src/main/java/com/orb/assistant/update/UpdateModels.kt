package com.orb.assistant.update

/**
 * A release discovered on GitHub (or another configured feed).
 */
data class ReleaseInfo(
    val tag: String,                 // e.g. "v1.0.1"
    val versionName: String,         // e.g. "1.0.1"
    val versionCode: Int,            // numeric for comparison
    val name: String,                // release title
    val body: String,                // release notes
    val htmlUrl: String,
    val publishedAtMillis: Long,
    val apkAssetName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long = 0L,
    /** Lower- or upper-case hex SHA-256 of the APK. Updates without one are refused. */
    val apkSha256: String? = null,
    val isPrerelease: Boolean = false
)

enum class UpdateCheckResult {
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    ERROR
}

data class UpdateStatus(
    val result: UpdateCheckResult,
    val currentVersionName: String,
    val currentVersionCode: Int,
    val latest: ReleaseInfo? = null,
    val message: String = ""
)

enum class DownloadState {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    FAILED
}

data class DownloadProgress(
    val state: DownloadState,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val localPath: String? = null,
    val error: String? = null
) {
    val fraction: Float
        get() = if (totalBytes <= 0L) 0f else (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f)
}
