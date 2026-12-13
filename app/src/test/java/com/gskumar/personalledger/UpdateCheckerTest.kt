package com.gskumar.personalledger

import com.gskumar.personalledger.data.UpdateCheckResult
import com.gskumar.personalledger.data.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun isNewerVersion_comparesSemverCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("v1.0.4", "1.0.3"))
        assertTrue(UpdateChecker.isNewerVersion("v1.1.0", "1.0.9"))
        assertTrue(UpdateChecker.isNewerVersion("v2.0.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.3", "1.0.3"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.2", "1.0.3"))
    }

    @Test
    fun parseLatestReleaseJson_returnsUpdateAvailableWithApkUrl() {
        val json = """
            {
              "tag_name": "v1.0.4",
              "html_url": "https://github.com/gskumar-lab/personal-ledger-mobile/releases/tag/v1.0.4",
              "body": "Added check for updates.",
              "assets": [
                {
                  "name": "personal-ledger-v1.0.4.apk",
                  "browser_download_url": "https://github.com/gskumar-lab/personal-ledger-mobile/releases/download/v1.0.4/personal-ledger-v1.0.4.apk"
                }
              ]
            }
        """.trimIndent()

        val result = UpdateChecker.parseLatestReleaseJson(json, "1.0.3").getOrThrow()
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val avail = result as UpdateCheckResult.UpdateAvailable
        assertEquals("v1.0.4", avail.latestVersion)
        assertEquals("Added check for updates.", avail.releaseNotes)
        assertEquals(
            "https://github.com/gskumar-lab/personal-ledger-mobile/releases/download/v1.0.4/personal-ledger-v1.0.4.apk",
            avail.apkUrl
        )
    }

    @Test
    fun parseLatestReleaseJson_returnsUpToDateWhenSameOrOlder() {
        val json = """
            {
              "tag_name": "v1.0.3",
              "html_url": "https://github.com/gskumar-lab/personal-ledger-mobile/releases/tag/v1.0.3",
              "body": "Notes",
              "assets": []
            }
        """.trimIndent()

        val result = UpdateChecker.parseLatestReleaseJson(json, "1.0.3").getOrThrow()
        assertTrue(result is UpdateCheckResult.UpToDate)
    }

    @Test
    fun parseLatestReleaseJson_handlesMissingApkAsset() {
        val json = """
            {
              "tag_name": "v1.0.5",
              "html_url": "https://github.com/gskumar-lab/personal-ledger-mobile/releases/tag/v1.0.5",
              "body": "Release without APK",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://example.com/checksums.txt"
                }
              ]
            }
        """.trimIndent()

        val result = UpdateChecker.parseLatestReleaseJson(json, "1.0.3").getOrThrow()
        val avail = result as UpdateCheckResult.UpdateAvailable
        assertNull(avail.apkUrl)
    }
}
