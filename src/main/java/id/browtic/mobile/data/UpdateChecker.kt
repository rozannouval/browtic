package id.browtic.mobile.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val hasUpdate: Boolean,
    val latestVersion: String,
    val releaseUrl: String,
    val releaseNotes: String,
    val apkDownloadUrl: String = ""
)

object UpdateChecker {
    private const val RELEASES_API = "https://api.github.com/repos/rozannouval/browtic/releases/latest"
    const val RELEASES_PAGE = "https://github.com/rozannouval/browtic/releases"

    suspend fun checkLatestRelease(currentVersion: String): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Browtic/$currentVersion")
            }
            try {
                if (conn.responseCode != 200) {
                    throw Exception("Gagal mengecek pembaruan (HTTP ${conn.responseCode})")
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(raw)
                val tag = json.optString("tag_name", "").trim()
                val htmlUrl = json.optString("html_url", RELEASES_PAGE)
                val notes = json.optString("body", "").take(600)
                var apkUrl = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }
                UpdateInfo(
                    hasUpdate = isNewerVersion(tag, currentVersion),
                    latestVersion = tag.removePrefix("v").removePrefix("V").ifBlank { currentVersion },
                    releaseUrl = htmlUrl,
                    releaseNotes = notes,
                    apkDownloadUrl = apkUrl
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseParts(remoteTag)
        val localParts = parseParts(currentVersion)
        val len = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until len) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseParts(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        if (clean.isEmpty()) return listOf(0)
        return clean.split('.').map { it.toIntOrNull() ?: 0 }
    }
}
