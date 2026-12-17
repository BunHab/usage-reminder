package com.vizzy.usagereminder.update

import org.json.JSONArray
import org.json.JSONObject

/** A published build discovered from GitHub Releases. */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkAssetName: String,
    val apkUrl: String,
    val sha256: String,
) {
    fun isNewerThan(currentVersionCode: Long): Boolean = versionCode > currentVersionCode
}

class UpdateException(
    message: String,
    val statusCode: Int? = null,
    val retryDownload: Boolean = true,
) : Exception(message)

/** Release feed constants shared with `.github/workflows/build.yml`. */
object UpdateFeed {
    const val OWNER = "SokvisalMong"
    const val REPO = "usage-reminder"
    const val RELEASES_API_URL = "https://api.github.com/repos/$OWNER/$REPO/releases?per_page=30"
    const val METADATA_ASSET = "update.json"
    const val APK_ASSET = "usage-reminder.apk"
    const val USER_AGENT = "UsageReminder-Android"
}

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
)

data class ReleaseCandidate(
    val tagName: String,
    val assets: List<ReleaseAsset>,
) {
    val metadataUrl: String? get() = assetNamed(UpdateFeed.METADATA_ASSET)

    fun assetNamed(name: String): String? = assets.firstOrNull { it.name == name }?.downloadUrl
}

data class UpdateMetadata(
    val versionCode: Long,
    val versionName: String,
    val apkAssetName: String,
    val sha256: String,
)

/**
 * Pure-JVM parsing for the GitHub Releases update feed. Kept free of Android/OkHttp imports so
 * the selection logic can be unit tested directly.
 */
object UpdateFeedParser {
    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")
    private const val MAX_VERSION_NAME_LENGTH = 64
    private const val MAX_ASSET_NAME_LENGTH = 128

    /**
     * Returns non-draft, non-archived-agnostic releases that carry both the update metadata and
     * the APK asset. Drafts and releases without updater assets are ignored.
     */
    fun parseReleases(jsonText: String): List<ReleaseCandidate> {
        val array = try {
            JSONArray(jsonText)
        } catch (_: Exception) {
            return emptyList()
        }
        val releases = mutableListOf<ReleaseCandidate>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (item.optBoolean("draft", false)) continue
            val assetsArray = item.optJSONArray("assets") ?: continue
            val assets = mutableListOf<ReleaseAsset>()
            for (assetIndex in 0 until assetsArray.length()) {
                val asset = assetsArray.optJSONObject(assetIndex) ?: continue
                val name = asset.optString("name", "").trim()
                val url = asset.optString("browser_download_url", "").trim()
                if (name.isNotEmpty() && url.startsWith("https://")) {
                    assets.add(ReleaseAsset(name, url))
                }
            }
            val candidate = ReleaseCandidate(tagName = item.optString("tag_name", ""), assets = assets)
            if (candidate.metadataUrl != null && candidate.assetNamed(UpdateFeed.APK_ASSET) != null) {
                releases.add(candidate)
            }
        }
        return releases
    }

    /** Parses the `update.json` asset. Returns null when required fields are missing or invalid. */
    fun parseMetadata(jsonText: String): UpdateMetadata? {
        val json = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            return null
        }
        val versionCode = when (val raw = json.opt("versionCode")) {
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull()
            else -> null
        } ?: return null
        if (versionCode <= 0L) return null
        val versionName = json.optString("versionName", "").trim()
        if (versionName.isEmpty() || versionName.length > MAX_VERSION_NAME_LENGTH) return null
        val apk = json.optString("apk", "").trim()
        if (apk.isEmpty() || apk.length > MAX_ASSET_NAME_LENGTH) return null
        val sha = json.optString("sha256", "").trim().lowercase()
        if (!SHA256_REGEX.matches(sha)) return null
        return UpdateMetadata(
            versionCode = versionCode,
            versionName = versionName,
            apkAssetName = apk,
            sha256 = sha,
        )
    }

    fun selectNewest(infos: List<UpdateInfo>): UpdateInfo? = infos.maxByOrNull { it.versionCode }

    /** Resolves parsed metadata against its release; null when the referenced asset is absent. */
    fun toUpdateInfo(metadata: UpdateMetadata, release: ReleaseCandidate): UpdateInfo? {
        val apkUrl = release.assetNamed(metadata.apkAssetName) ?: return null
        return UpdateInfo(
            versionCode = metadata.versionCode,
            versionName = metadata.versionName,
            apkAssetName = metadata.apkAssetName,
            apkUrl = apkUrl,
            sha256 = metadata.sha256,
        )
    }
}
