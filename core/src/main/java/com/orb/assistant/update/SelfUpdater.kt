package com.orb.assistant.update

/**
 * Orchestrates check → download → verify → hand off to installer.
 * Installation itself requires Android PackageInstaller / Intent and lives in the app module.
 *
 * Security stance:
 * - Updates are never silent.
 * - User must explicitly confirm install.
 * - Prefer releases from the configured GitHub repo only.
 * - Optional signature verification is performed on the Android side before install.
 */
class SelfUpdater(
    private val checker: UpdateChecker,
    private val downloader: UpdateDownloader,
    private val config: UpdateConfig = UpdateConfig()
) {

    sealed class Step {
        data object Idle : Step()
        data class Checking(val message: String = "Checking for updates…") : Step()
        data class Available(val status: UpdateStatus) : Step()
        data class UpToDate(val status: UpdateStatus) : Step()
        data class Downloading(val progress: DownloadProgress) : Step()
        data class Ready(val localPath: String, val release: ReleaseInfo) : Step()
        data class Failed(val message: String) : Step()
    }

    /**
     * Check for an update. Does not download.
     */
    suspend fun checkForUpdate(): Step {
        if (!config.enabled) return Step.Failed("Self-update is turned off")
        val status = checker.check()
        return when (status.result) {
            UpdateCheckResult.UPDATE_AVAILABLE -> Step.Available(status)
            UpdateCheckResult.UP_TO_DATE -> Step.UpToDate(status)
            UpdateCheckResult.ERROR -> Step.Failed(status.message)
        }
    }

    /**
     * Download the APK for [release]. Caller must already have user confirmation.
     */
    suspend fun downloadUpdate(
        release: ReleaseInfo,
        onProgress: (DownloadProgress) -> Unit = {}
    ): Step {
        if (!config.enabled) return Step.Failed("Self-update is turned off")
        val url = release.apkDownloadUrl
            ?: return Step.Failed("Release has no APK asset")
        if (!UpdatePolicy.isTrustedDownloadUrl(url, config)) {
            return Step.Failed("Refusing to download from an untrusted URL")
        }
        val sha = release.apkSha256
        if (!UpdatePolicy.isValidSha256(sha)) {
            return Step.Failed("Release has no SHA-256 checksum; refusing to install an unverifiable APK")
        }
        val name = release.apkAssetName ?: "orb-update.apk"

        onProgress(DownloadProgress(DownloadState.DOWNLOADING))
        val path = downloader.download(
            url = url,
            fileName = name,
            expectedSizeBytes = release.apkSizeBytes,
            onProgress = onProgress
        ) ?: return Step.Failed("Download failed")

        onProgress(DownloadProgress(DownloadState.VERIFYING, localPath = path))
        if (!downloader.verify(path, release.apkSizeBytes, sha!!)) {
            return Step.Failed("Verification failed: checksum or size does not match")
        }

        onProgress(
            DownloadProgress(
                state = DownloadState.READY_TO_INSTALL,
                localPath = path,
                totalBytes = release.apkSizeBytes,
                bytesDownloaded = release.apkSizeBytes
            )
        )
        return Step.Ready(localPath = path, release = release)
    }
}

/**
 * Default GitHub repo coordinates for Orb releases.
 * Override in Settings if the user forks the project.
 */
data class UpdateConfig(
    val owner: String = "Shyamkumars769",
    val repo: String = "orb-ai-assistant-",
    val includePrereleases: Boolean = false,
    /** Feature gate: self-update must be allowed by the user. */
    val enabled: Boolean = true
) {
    fun releasesApiUrl(): String =
        "https://api.github.com/repos/$owner/$repo/releases/latest"

    fun releasesListApiUrl(): String =
        "https://api.github.com/repos/$owner/$repo/releases"
}

/** Rules for what the updater may download. */
object UpdatePolicy {
    private val GITHUB_ASSET_HOSTS = setOf(
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )
    private val SHA256 = Regex("[0-9a-fA-F]{64}")

    fun isValidSha256(value: String?): Boolean = value != null && SHA256.matches(value)

    /** https only; GitHub release assets of the configured repo only. */
    fun isTrustedDownloadUrl(url: String, config: UpdateConfig): Boolean {
        val uri = try { java.net.URI(url) } catch (_: Exception) { return false }
        if (uri.scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return when {
            host == "github.com" ->
                uri.path.startsWith("/${config.owner}/${config.repo}/releases/download/")
            host in GITHUB_ASSET_HOSTS -> true
            else -> false
        }
    }
}
