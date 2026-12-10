package com.orb.assistant.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Downloads the APK into the app's private cache. Every request hop (including redirects from
 * github.com to the asset host) is re-checked against [UpdatePolicy], and the size is capped.
 */
class HttpUpdateDownloader(
    private val context: Context,
    baseClient: OkHttpClient,
    private val config: UpdateConfig
) : UpdateDownloader {

    private val client: OkHttpClient = baseClient.newBuilder()
        .addNetworkInterceptor { chain ->
            val url = chain.request().url.toString()
            if (!UpdatePolicy.isTrustedDownloadUrl(url, config)) throw IOException("Blocked untrusted update host")
            chain.proceed(chain.request())
        }
        .build()

    override suspend fun download(
        url: String,
        fileName: String,
        expectedSizeBytes: Long,
        onProgress: (DownloadProgress) -> Unit
    ): String? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val safeName = File(fileName).name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "orb-update.apk" }
        val out = File(dir, safeName)
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("Empty response")
                val total = if (expectedSizeBytes > 0) expectedSizeBytes else body.contentLength()
                if (total > MAX_BYTES) throw IOException("APK is larger than the allowed maximum")
                var done = 0L
                body.byteStream().use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > MAX_BYTES) throw IOException("APK is larger than the allowed maximum")
                            output.write(buf, 0, n)
                            onProgress(DownloadProgress(DownloadState.DOWNLOADING, done, total))
                        }
                    }
                }
            }
            out.absolutePath
        } catch (e: Exception) {
            out.delete()
            onProgress(DownloadProgress(DownloadState.FAILED, error = e.message))
            null
        }
    }

    override fun verify(localPath: String, expectedSizeBytes: Long, expectedSha256: String): Boolean {
        val f = File(localPath)
        if (!f.isFile) return false
        if (expectedSizeBytes > 0 && f.length() != expectedSizeBytes) return false
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            val actual = md.digest().joinToString("") { "%02x".format(it) }
            // Constant-time-ish compare is unnecessary for a public checksum; case-insensitive equality is enough.
            actual.equals(expectedSha256.trim(), ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    private companion object {
        const val MAX_BYTES = 200L * 1024 * 1024
    }
}
