package com.orb.assistant.update

/**
 * Downloads an APK asset to local storage.
 * Real HTTP + file I/O lives in the app module; this defines the contract.
 */
interface UpdateDownloader {

    /**
     * Download [url] to a local path. Report progress via [onProgress].
     * @return absolute path of the downloaded file, or null on failure
     */
    suspend fun download(
        url: String,
        fileName: String,
        expectedSizeBytes: Long = 0L,
        onProgress: (DownloadProgress) -> Unit = {}
    ): String?

    /**
     * Integrity check: size must match (when known) and the SHA-256 of the file must equal
     * [expectedSha256]. Must return false on any mismatch or I/O error.
     */
    fun verify(localPath: String, expectedSizeBytes: Long, expectedSha256: String): Boolean
}

/**
 * Stub downloader for unit tests / development without network.
 */
class StubUpdateDownloader : UpdateDownloader {
    override suspend fun download(
        url: String,
        fileName: String,
        expectedSizeBytes: Long,
        onProgress: (DownloadProgress) -> Unit
    ): String? {
        onProgress(DownloadProgress(DownloadState.FAILED, error = "Stub downloader — no network"))
        return null
    }

    override fun verify(localPath: String, expectedSizeBytes: Long, expectedSha256: String): Boolean = false
}
