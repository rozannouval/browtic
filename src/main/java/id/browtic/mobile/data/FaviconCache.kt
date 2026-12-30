package id.browtic.mobile.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class FaviconCache(
    context: Context,
    private val scope: CoroutineScope
) {
    private val cacheDir = File(context.cacheDir, "favicons").apply { mkdirs() }
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val _icons = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val icons: StateFlow<Map<String, Bitmap>> = _icons.asStateFlow()

    fun getOrFetch(hostOrUrl: String): Bitmap? {
        val host = if (hostOrUrl.contains("://")) {
            VisitTracker.extractHost(hostOrUrl) ?: return null
        } else {
            VisitTracker.normalizeHost(hostOrUrl)
        }
        if (host.isEmpty() || host.endsWith(".invalid")) return null

        _icons.value[host]?.let { return it }

        if (inFlight.add(host)) {
            scope.launch(Dispatchers.IO) {
                try {
                    val bmp = loadFromDisk(host) ?: fetchRemote(host)
                    if (bmp != null) {
                        _icons.update { it + (host to bmp) }
                    }
                } finally {
                    inFlight.remove(host)
                }
            }
        }
        return null
    }

    fun storeFromWebView(url: String, bitmap: Bitmap?) {
        if (bitmap == null || bitmap.width < 8 || bitmap.height < 8) return
        val host = VisitTracker.extractHost(url) ?: return
        if (host.endsWith(".invalid")) return
        val scaled = scaleBitmap(bitmap, 96)
        _icons.update { it + (host to scaled) }
        scope.launch(Dispatchers.IO) {
            saveToDisk(host, scaled)
        }
    }

    private fun hostFile(host: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(host.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(cacheDir, "$hash.png")
    }

    private fun loadFromDisk(host: String): Bitmap? {
        val file = hostFile(host)
        if (!file.exists() || file.length() == 0L) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun saveToDisk(host: String, bmp: Bitmap) {
        runCatching {
            FileOutputStream(hostFile(host)).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
        }
    }

    private fun fetchRemote(host: String): Bitmap? {
        val candidates = listOf(
            "https://www.google.com/s2/favicons?domain=$host&sz=128",
            "https://$host/favicon.ico"
        )
        for (urlStr in candidates) {
            val bmp = downloadBitmap(urlStr)
            if (bmp != null && bmp.width >= 12 && bmp.height >= 12) {
                val scaled = scaleBitmap(bmp, 96)
                saveToDisk(host, scaled)
                return scaled
            }
        }
        return null
    }

    private fun downloadBitmap(urlStr: String): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 Browtic/0.3")
            }
            if (conn.responseCode != 200) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty() || bytes.size > 512_000) return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun scaleBitmap(src: Bitmap, maxSize: Int): Bitmap {
        if (src.width <= maxSize && src.height <= maxSize) return src
        val ratio = maxSize.toFloat() / maxOf(src.width, src.height)
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
