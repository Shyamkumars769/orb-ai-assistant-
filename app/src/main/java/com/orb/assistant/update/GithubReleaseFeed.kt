package com.orb.assistant.update

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant

/**
 * Reads the latest GitHub release of the configured repo. The APK's SHA-256 comes from the asset's
 * `digest` field, or from a sibling `<apk>.sha256` asset published next to the APK.
 */
class GithubReleaseFeed(
    private val config: UpdateConfig,
    private val client: OkHttpClient
) : ReleaseFeed {

    override suspend fun fetchLatestRelease(): ReleaseInfo? = withContext(Dispatchers.IO) {
        val url = if (config.includePrereleases) config.releasesListApiUrl() else config.releasesApiUrl()
        val json = get(url) ?: return@withContext null
        val release: JsonObject = if (config.includePrereleases) {
            json.let { JsonParser.parseString(it).asJsonArray.firstOrNull()?.asJsonObject } ?: return@withContext null
        } else {
            JsonParser.parseString(json).asJsonObject
        }

        val tag = release.get("tag_name")?.asString ?: return@withContext null
        val assets = release.getAsJsonArray("assets")?.map { it.asJsonObject }.orEmpty()
        val apk = assets.firstOrNull { it.get("name")?.asString?.endsWith(".apk", ignoreCase = true) == true }

        var sha = apk?.get("digest")?.takeIf { !it.isJsonNull }?.asString
            ?.removePrefix("sha256:")?.takeIf { UpdatePolicy.isValidSha256(it) }
        if (sha == null && apk != null) {
            val shaAsset = assets.firstOrNull { it.get("name")?.asString == apk.get("name").asString + ".sha256" }
            val shaUrl = shaAsset?.get("browser_download_url")?.asString
            if (shaUrl != null && UpdatePolicy.isTrustedDownloadUrl(shaUrl, config)) {
                sha = get(shaUrl)?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { UpdatePolicy.isValidSha256(it) }
            }
        }

        val versionName = tag.removePrefix("v")
        ReleaseInfo(
            tag = tag,
            versionName = versionName,
            versionCode = VersionCodes.fromName(versionName),
            name = release.get("name")?.takeIf { !it.isJsonNull }?.asString ?: tag,
            body = release.get("body")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
            htmlUrl = release.get("html_url")?.asString.orEmpty(),
            publishedAtMillis = runCatching { Instant.parse(release.get("published_at").asString).toEpochMilli() }.getOrDefault(0L),
            apkAssetName = apk?.get("name")?.asString,
            apkDownloadUrl = apk?.get("browser_download_url")?.asString,
            apkSizeBytes = apk?.get("size")?.asLong ?: 0L,
            apkSha256 = sha,
            isPrerelease = release.get("prerelease")?.asBoolean ?: false
        )
    }

    private fun get(url: String): String? {
        val req = Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) throw IOException("GitHub returned HTTP ${resp.code}")
            return resp.body?.string()
        }
    }
}
