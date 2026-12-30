package com.example.data

import com.example.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

/**
 * In-app update check.
 *
 * The latest version is published in Web/version.json on GitHub Pages.
 * Whenever a new APK is released, update that file (versionCode, versionName,
 * apkUrl, notes) and every installed app will see the update on next launch
 * or when the user taps "Check for update" in Settings.
 */
object UpdateChecker {
    // Both paths are tried: GitHub Pages may serve the Web folder as the
    // site root or the repository root, depending on deployment source.
    private val VERSION_URLS = listOf(
        "https://shivam100-coder.github.io/AirMedia-Server/version.json",
        "https://shivam100-coder.github.io/AirMedia-Server/Web/version.json"
    )

    suspend fun checkForUpdate(): UpdateInfo? {
        for (versionUrl in VERSION_URLS) {
            val info = fetchUpdateInfo(versionUrl)
            if (info != null) return info
        }
        return null
    }

    private suspend fun fetchUpdateInfo(versionUrl: String): UpdateInfo? =
        withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL("$versionUrl?t=${System.currentTimeMillis()}")
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val remoteCode = json.optInt("versionCode", 0)
            if (remoteCode <= BuildConfig.VERSION_CODE) return@withContext null
            val apkUrl = json.optString("apkUrl").trim()
            if (!apkUrl.startsWith("https://")) return@withContext null
            UpdateInfo(
                versionCode = remoteCode,
                versionName = json.optString("versionName", remoteCode.toString()),
                apkUrl = apkUrl,
                notes = json.optString("notes", "")
            )
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
