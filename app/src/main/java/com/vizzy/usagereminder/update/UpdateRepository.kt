package com.vizzy.usagereminder.update

import android.content.Context
import com.vizzy.usagereminder.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Manual GitHub Releases update feed. Nothing here runs on a schedule or in the background:
 * [fetchLatestRelease] and [downloadUpdate] only execute when the user taps the buttons in
 * Settings.
 */
class UpdateRepository(context: Context) {
    private val appContext = context.applicationContext

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Returns the newest published build, or null when no release has updater assets yet. */
    suspend fun fetchLatestRelease(): UpdateInfo? = withContext(Dispatchers.IO) {
        val releasesJson = getText(apiClient, UpdateFeed.RELEASES_API_URL, "application/vnd.github+json")
        val candidates = UpdateFeedParser.parseReleases(releasesJson)
        if (candidates.isEmpty()) return@withContext null

        val infos = coroutineScope {
            candidates.map { candidate ->
                async {
                    val metadataUrl = candidate.metadataUrl ?: return@async null
                    val metadataJson = try {
                        getText(apiClient, metadataUrl, "application/json")
                    } catch (_: UpdateException) {
                        // A single release with a missing/corrupt metadata file shouldn't hide others.
                        return@async null
                    }
                    val metadata = UpdateFeedParser.parseMetadata(metadataJson) ?: return@async null
                    UpdateFeedParser.toUpdateInfo(metadata, candidate)
                }
            }.awaitAll().filterNotNull()
        }
        UpdateFeedParser.selectNewest(infos)
    }

    /**
     * Downloads the APK to the app cache, reporting progress in 0..1 (null while the total size
     * is unknown). The SHA-256 of the finished file must match the release's `update.json`.
     */
    suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Float?) -> Unit): File =
        withContext(Dispatchers.IO) {
            val updatesDir = File(appContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
            val partFile = File(updatesDir, "$APK_FILE_NAME.part")
            val targetFile = downloadedApkFile()
            partFile.delete()

            val request = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", "${UpdateFeed.USER_AGENT}/${BuildConfig.VERSION_NAME}")
                .build()
            val call = downloadClient.newCall(request)
            val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                onProgress(null)
                val digest = MessageDigest.getInstance("SHA-256")
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw UpdateException("Download failed (HTTP ${response.code}).")
                    }
                    val body = response.body
                    val totalBytes = body.contentLength().takeIf { it > 0L }
                    var downloaded = 0L
                    var lastPercent = -1
                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                if (totalBytes != null) {
                                    val percent = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        onProgress(percent / 100f)
                                    }
                                }
                            }
                            output.fd.sync()
                        }
                    }
                    if (downloaded == 0L) {
                        throw UpdateException("Download failed: the update file was empty.")
                    }
                }
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha.equals(info.sha256, ignoreCase = true)) {
                    throw UpdateException("The downloaded update failed its integrity check. Please try again.")
                }
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                targetFile
            } catch (e: Exception) {
                partFile.delete()
                if (e is CancellationException) throw e
                if (e is UpdateException) throw e
                if (!coroutineContext.isActive) throw CancellationException("Update download cancelled", e)
                throw e
            } finally {
                cancelHandle?.dispose()
            }
        }

    fun downloadedApkFile(): File = File(File(appContext.cacheDir, UPDATES_DIR), APK_FILE_NAME)

    /** Verifies package name, signer, and version before the installer is opened. */
    suspend fun verifyDownloadedUpdate(file: File, expected: UpdateInfo) {
        withContext(Dispatchers.IO) {
            ApkVerifier.verify(appContext, file, expected)
        }
    }

    private fun getText(client: OkHttpClient, url: String, accept: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "${UpdateFeed.USER_AGENT}/${BuildConfig.VERSION_NAME}")
            .header("Accept", accept)
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                val message = when (response.code) {
                    404 -> "Update feed not found. The GitHub repository must be public for in-app updates."
                    403, 429 -> "GitHub is limiting update checks right now. Try again in a few minutes."
                    else -> "GitHub returned HTTP ${response.code}. Try again later."
                }
                throw UpdateException(message, response.code)
            }
            return body
        }
    }

    private companion object {
        const val UPDATES_DIR = "updates"
        const val APK_FILE_NAME = "usage-reminder-update.apk"
    }
}
