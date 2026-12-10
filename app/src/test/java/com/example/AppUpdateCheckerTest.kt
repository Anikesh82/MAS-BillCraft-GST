package com.example

import com.example.domain.AppUpdateChecker
import com.example.domain.AppUpdatePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateCheckerTest {

    @Test
    fun parsesValidHttpsManifestAndDetectsNewerVersion() {
        val raw = """
            {
              "latestVersionCode": 3,
              "latestVersionName": "1.2",
              "releaseDate": "2026-12-20",
              "apkSizeLabel": "~25 MB",
              "downloadUrl": "https://billcraft.example.com/downloads/mas-billcraft-gst.apk",
              "releaseNotes": [
                "Faster PDF export",
                "Improved Non-GST ledger filters"
              ]
            }
        """.trimIndent()

        val manifest = AppUpdateChecker.parseManifestJson(raw)
        assertNotNull(manifest)
        assertEquals(3, manifest!!.latestVersionCode)
        assertEquals("1.2", manifest.latestVersionName)
        assertEquals(2, manifest.releaseNotes.size)
        assertTrue(AppUpdateChecker.isUpdateAvailable(installedVersionCode = 2, manifest = manifest))
        assertFalse(AppUpdateChecker.isUpdateAvailable(installedVersionCode = 3, manifest = manifest))
    }

    @Test
    fun rejectsInsecureHttpDownloadUrlAndMalformedJson() {
        val insecureJson = """
            {
              "latestVersionCode": 5,
              "latestVersionName": "2.0",
              "downloadUrl": "http://insecure.example.com/app.apk"
            }
        """.trimIndent()

        assertNull(AppUpdateChecker.parseManifestJson(insecureJson))
        assertNull(AppUpdateChecker.parseManifestJson("not valid json"))
        assertFalse(AppUpdateChecker.isValidHttpsUrl("http://example.com/version.json"))
        assertFalse(AppUpdateChecker.isValidHttpsUrl("javascript:alert(1)"))
        assertTrue(AppUpdateChecker.isValidHttpsUrl("https://my-site.onrender.com/downloads/version.json"))
    }

    @Test
    fun normalizesBaseSiteUrlToDownloadsVersionJson() {
        assertEquals(
            "https://my-site.onrender.com/downloads/version.json",
            AppUpdateChecker.normalizeManifestUrl("https://my-site.onrender.com/")
        )
        assertEquals(
            "https://my-site.onrender.com/custom/version.json",
            AppUpdateChecker.normalizeManifestUrl("https://my-site.onrender.com/custom/version.json")
        )
    }

    @Test
    fun snoozeSilencesVersionFor24HoursThenExpires() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = AppUpdatePreferences(context)
        val t0 = 1_700_000_000_000L

        assertFalse(prefs.isVersionSnoozed(versionCode = 3, nowMillis = t0))
        prefs.snoozeVersion(versionCode = 3, nowMillis = t0)
        assertTrue(prefs.isVersionSnoozed(versionCode = 3, nowMillis = t0 + 1_000L))
        assertFalse(prefs.isVersionSnoozed(versionCode = 4, nowMillis = t0 + 1_000L))
        assertFalse(
            prefs.isVersionSnoozed(
                versionCode = 3,
                nowMillis = t0 + AppUpdatePreferences.SNOOZE_DURATION_MILLIS + 1L
            )
        )
    }
}
