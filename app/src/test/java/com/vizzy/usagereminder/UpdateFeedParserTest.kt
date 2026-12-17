package com.vizzy.usagereminder

import com.vizzy.usagereminder.update.UpdateFeed
import com.vizzy.usagereminder.update.UpdateFeedParser
import com.vizzy.usagereminder.update.UpdateInfo
import com.vizzy.usagereminder.update.UpdateMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateFeedParserTest {
    private val sha = "a1b2c3d4".repeat(8)

    @Test
    fun parsesReleasesWithUpdaterAssetsAndSkipsOthers() {
        val json = """
            [
              {
                "tag_name": "latest",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {"name": "usage-reminder.apk", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/latest/usage-reminder.apk"},
                  {"name": "update.json", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/latest/update.json"}
                ]
              },
              {
                "tag_name": "v1.0.0",
                "draft": false,
                "assets": [
                  {"name": "usage-reminder.apk", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/v1.0.0/usage-reminder.apk"},
                  {"name": "update.json", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/v1.0.0/update.json"}
                ]
              },
              {
                "tag_name": "v0.9.0",
                "draft": true,
                "assets": [
                  {"name": "usage-reminder.apk", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/v0.9.0/usage-reminder.apk"},
                  {"name": "update.json", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/v0.9.0/update.json"}
                ]
              },
              {
                "tag_name": "legacy-debug",
                "draft": false,
                "assets": [
                  {"name": "usage-reminder-debug.apk", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/legacy/usage-reminder-debug.apk"}
                ]
              },
              {
                "tag_name": "insecure",
                "draft": false,
                "assets": [
                  {"name": "usage-reminder.apk", "browser_download_url": "http://example.com/usage-reminder.apk"},
                  {"name": "update.json", "browser_download_url": "https://example.com/update.json"}
                ]
              }
            ]
        """.trimIndent()

        val releases = UpdateFeedParser.parseReleases(json)

        assertEquals(listOf("latest", "v1.0.0"), releases.map { it.tagName })
        assertEquals(
            "https://github.com/SokvisalMong/usage-reminder/releases/download/latest/update.json",
            releases.first().metadataUrl,
        )
        assertEquals(
            "https://github.com/SokvisalMong/usage-reminder/releases/download/latest/usage-reminder.apk",
            releases.first().assetNamed(UpdateFeed.APK_ASSET),
        )
    }

    @Test
    fun invalidReleaseListReturnsEmpty() {
        assertTrue(UpdateFeedParser.parseReleases("not json").isEmpty())
        assertTrue(UpdateFeedParser.parseReleases("{\"message\":\"Not Found\"}").isEmpty())
        assertTrue(UpdateFeedParser.parseReleases("[]").isEmpty())
    }

    @Test
    fun parsesValidUpdateMetadata() {
        val metadata = UpdateFeedParser.parseMetadata(
            """{"versionCode": 42, "versionName": " 1.0.42 ", "apk": "usage-reminder.apk", "sha256": "${sha.uppercase()}"}""",
        )

        assertNotNull(metadata)
        assertEquals(42L, metadata!!.versionCode)
        assertEquals("1.0.42", metadata.versionName)
        assertEquals("usage-reminder.apk", metadata.apkAssetName)
        assertEquals(sha, metadata.sha256)
    }

    @Test
    fun acceptsStringVersionCode() {
        val metadata = UpdateFeedParser.parseMetadata(
            """{"versionCode": "7", "versionName": "1.0.7", "apk": "usage-reminder.apk", "sha256": "$sha"}""",
        )

        assertEquals(7L, metadata?.versionCode)
    }

    @Test
    fun rejectsInvalidUpdateMetadata() {
        assertNull(UpdateFeedParser.parseMetadata("not json"))
        assertNull(UpdateFeedParser.parseMetadata("""{"versionName": "1.0.1", "apk": "usage-reminder.apk", "sha256": "$sha"}"""))
        assertNull(UpdateFeedParser.parseMetadata("""{"versionCode": 0, "versionName": "1.0.1", "apk": "usage-reminder.apk", "sha256": "$sha"}"""))
        assertNull(UpdateFeedParser.parseMetadata("""{"versionCode": 3, "versionName": " ", "apk": "usage-reminder.apk", "sha256": "$sha"}"""))
        assertNull(UpdateFeedParser.parseMetadata("""{"versionCode": 3, "versionName": "1.0.3", "apk": "", "sha256": "$sha"}"""))
        assertNull(UpdateFeedParser.parseMetadata("""{"versionCode": 3, "versionName": "1.0.3", "apk": "usage-reminder.apk", "sha256": "abc"}"""))
        assertNull(UpdateFeedParser.parseMetadata("""{"versionCode": 3, "versionName": "1.0.3", "apk": "usage-reminder.apk", "sha256": "${"z".repeat(64)}"}"""))
    }

    @Test
    fun resolvesMetadataToReleaseAssetUrl() {
        val json = """
            [
              {
                "tag_name": "latest",
                "assets": [
                  {"name": "usage-reminder.apk", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/latest/usage-reminder.apk"},
                  {"name": "update.json", "browser_download_url": "https://github.com/SokvisalMong/usage-reminder/releases/download/latest/update.json"}
                ]
              }
            ]
        """.trimIndent()
        val release = UpdateFeedParser.parseReleases(json).single()
        val metadata = UpdateMetadata(12, "1.0.12", "usage-reminder.apk", sha)

        val info = UpdateFeedParser.toUpdateInfo(metadata, release)

        assertNotNull(info)
        assertEquals(12L, info!!.versionCode)
        assertEquals("1.0.12", info.versionName)
        assertEquals(
            "https://github.com/SokvisalMong/usage-reminder/releases/download/latest/usage-reminder.apk",
            info.apkUrl,
        )
        assertEquals(sha, info.sha256)

        assertNull(
            UpdateFeedParser.toUpdateInfo(
                metadata.copy(apkAssetName = "other.apk"),
                release,
            ),
        )
    }

    @Test
    fun selectsNewestBuildByVersionCode() {
        val older = UpdateInfo(5, "1.0.5", "usage-reminder.apk", "https://example.com/5.apk", sha)
        val newest = UpdateInfo(42, "1.0.42", "usage-reminder.apk", "https://example.com/42.apk", sha)
        val middle = UpdateInfo(10, "v1.1.0", "usage-reminder.apk", "https://example.com/10.apk", sha).copy(versionCode = 10)

        assertNull(UpdateFeedParser.selectNewest(emptyList()))
        assertEquals(newest, UpdateFeedParser.selectNewest(listOf(older, newest, middle)))
        assertTrue(newest.isNewerThan(41))
        assertFalse(newest.isNewerThan(42))
        assertFalse(older.isNewerThan(42))
    }
}
