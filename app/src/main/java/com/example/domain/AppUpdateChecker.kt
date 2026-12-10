package com.example.domain

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class AppUpdateManifest(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val releaseDate: String = "",
    val downloadUrl: String,
    val apkSizeLabel: String = "",
    val releaseNotes: List<String> = emptyList()
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val versionName: String, val versionCode: Int) : AppUpdateUiState
    data class UpdateAvailable(val manifest: AppUpdateManifest) : AppUpdateUiState
    data class Unavailable(val reason: String, val isUnconfigured: Boolean = false) : AppUpdateUiState
}

object AppUpdateChecker {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_MANIFEST_BYTES = 32 * 1024 // Cap at 32 KB for ultra-low data usage

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 512) return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        return try {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun normalizeManifestUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            return trimmed
        }
        return if (withScheme.endsWith(".json", ignoreCase = true)) {
            withScheme
        } else {
            "${withScheme.trimEnd('/')}/downloads/version.json"
        }
    }

    fun parseManifestJson(rawJson: String): AppUpdateManifest? {
        if (rawJson.isBlank() || rawJson.length > MAX_MANIFEST_BYTES) return null
        return try {
            val json = JSONObject(rawJson)
            val versionCode = json.optInt("latestVersionCode", -1)
            val versionName = json.optString("latestVersionName", "").trim().take(32)
            val releaseDate = json.optString("releaseDate", "").trim().take(32)
            val downloadUrl = json.optString("downloadUrl", "").trim()
            val apkSizeLabel = json.optString("apkSizeLabel", "").trim().take(32)

            if (versionCode < 1 || versionName.isBlank() || !isValidHttpsUrl(downloadUrl)) {
                return null
            }

            val notes = buildList {
                val arr = json.optJSONArray("releaseNotes")
                if (arr != null) {
                    val limit = minOf(arr.length(), 8)
                    for (i in 0 until limit) {
                        val line = arr.optString(i, "").trim().take(200)
                        if (line.isNotEmpty()) add(line)
                    }
                }
            }

            AppUpdateManifest(
                latestVersionCode = versionCode,
                latestVersionName = versionName,
                releaseDate = releaseDate,
                downloadUrl = downloadUrl,
                apkSizeLabel = apkSizeLabel,
                releaseNotes = notes
            )
        } catch (_: Exception) {
            null
        }
    }

    fun isUpdateAvailable(installedVersionCode: Int, manifest: AppUpdateManifest): Boolean =
        manifest.latestVersionCode > installedVersionCode

    suspend fun checkForUpdate(
        manifestUrl: String,
        installedVersionCode: Int,
        installedVersionName: String
    ): AppUpdateUiState = withContext(Dispatchers.IO) {
        val normalized = normalizeManifestUrl(manifestUrl)
        if (normalized.isBlank()) {
            return@withContext AppUpdateUiState.Unavailable(
                reason = "Set your official website HTTPS URL below to enable online update checks.",
                isUnconfigured = true
            )
        }
        if (!isValidHttpsUrl(normalized)) {
            return@withContext AppUpdateUiState.Unavailable(
                reason = "Update URL must use a valid https:// address."
            )
        }

        var connection: HttpsURLConnection? = null
        try {
            connection = (URL(normalized).openConnection() as? HttpsURLConnection)
                ?: return@withContext AppUpdateUiState.Unavailable("Only HTTPS update links are allowed.")

            connection.apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext AppUpdateUiState.Unavailable("Update server returned HTTP $code.")
            }

            // Ensure redirect target (if any) stayed on HTTPS
            if (!isValidHttpsUrl(connection.url.toString())) {
                return@withContext AppUpdateUiState.Unavailable("Blocked insecure redirect from update server.")
            }

            val body = BufferedInputStream(connection.inputStream).use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(2048)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > MAX_MANIFEST_BYTES) {
                        return@withContext AppUpdateUiState.Unavailable("Version manifest exceeded size limit.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }

            val manifest = parseManifestJson(body)
                ?: return@withContext AppUpdateUiState.Unavailable("Update manifest format was invalid.")

            if (isUpdateAvailable(installedVersionCode, manifest)) {
                AppUpdateUiState.UpdateAvailable(manifest)
            } else {
                AppUpdateUiState.UpToDate(
                    versionName = installedVersionName,
                    versionCode = installedVersionCode
                )
            }
        } catch (_: Exception) {
            AppUpdateUiState.Unavailable("Could not reach update server. Check your internet connection.")
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Opens the verified HTTPS update URL in the system browser via Intent.ACTION_VIEW.
     * Avoids REQUEST_INSTALL_PACKAGES and keeps the app 100% Google Play policy compliant.
     */
    fun openVerifiedDownloadUrl(context: Context, downloadUrl: String): Boolean {
        if (!isValidHttpsUrl(downloadUrl)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}

class AppUpdatePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getManifestUrl(defaultFromBuildConfig: String): String {
        val custom = prefs.getString(KEY_CUSTOM_MANIFEST_URL, null)?.trim().orEmpty()
        return custom.ifBlank { defaultFromBuildConfig.trim() }
    }

    fun setCustomManifestUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_CUSTOM_MANIFEST_URL).apply()
        } else {
            prefs.edit().putString(KEY_CUSTOM_MANIFEST_URL, AppUpdateChecker.normalizeManifestUrl(trimmed)).apply()
        }
    }

    fun shouldRunAutoCheck(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val last = prefs.getLong(KEY_LAST_CHECK_MILLIS, 0L)
        return (nowMillis - last) >= CHECK_INTERVAL_MILLIS
    }

    fun recordChecked(nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_CHECK_MILLIS, nowMillis).apply()
    }

    fun snoozeVersion(versionCode: Int, nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putInt(KEY_SNOOZED_VERSION_CODE, versionCode)
            .putLong(KEY_SNOOZED_UNTIL_MILLIS, nowMillis + SNOOZE_DURATION_MILLIS)
            .apply()
    }

    fun isVersionSnoozed(versionCode: Int, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val snoozedCode = prefs.getInt(KEY_SNOOZED_VERSION_CODE, -1)
        val until = prefs.getLong(KEY_SNOOZED_UNTIL_MILLIS, 0L)
        return snoozedCode == versionCode && nowMillis < until
    }

    companion object {
        private const val PREFS_NAME = "mas_billcraft_app_updates"
        private const val KEY_CUSTOM_MANIFEST_URL = "custom_manifest_url"
        private const val KEY_LAST_CHECK_MILLIS = "last_check_millis"
        private const val KEY_SNOOZED_VERSION_CODE = "snoozed_version_code"
        private const val KEY_SNOOZED_UNTIL_MILLIS = "snoozed_until_millis"

        const val CHECK_INTERVAL_MILLIS = 24L * 60L * 60L * 1000L // 24 hours
        const val SNOOZE_DURATION_MILLIS = 24L * 60L * 60L * 1000L // 24 hours
    }
}
