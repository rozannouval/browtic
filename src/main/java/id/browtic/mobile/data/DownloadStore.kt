package id.browtic.mobile.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.URLUtil
import id.browtic.mobile.service.BrowticForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class DownloadStatus { PENDING, RUNNING, PAUSED, COMPLETED, FAILED }

data class PendingDownload(
    val url: String,
    val fileName: String,
    val domain: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimeType: String,
    val referer: String,
    val contentLength: Long
)

data class DownloadItem(
    val id: String,
    val fileName: String,
    val url: String,
    val domain: String,
    val mimeType: String,
    val status: DownloadStatus,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long = 0L,
    val localUri: String = "",
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Native streaming HTTP downloader replacing Android's DownloadManager (which frequently stalls
 * on "STATUS_PENDING / Menunggu..." for redirected or cookie-authenticated links).
 */
class DownloadStore(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val prefs = context.getSharedPreferences("downloads_v4", Context.MODE_PRIVATE)
    private val jobs = ConcurrentHashMap<String, Job>()

    private val _items = MutableStateFlow<List<DownloadItem>>(loadPersisted())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private val _pending = MutableStateFlow<PendingDownload?>(null)
    val pending: StateFlow<PendingDownload?> = _pending.asStateFlow()

    fun requestOrStartDownload(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        referer: String,
        contentLength: Long,
        confirmBeforeDownload: Boolean,
        onStartedImmediately: ((String) -> Unit)? = null
    ) {
        val guessed = sanitizeFileName(URLUtil.guessFileName(url, contentDisposition, mimeType))
        val domain = VisitTracker.extractHost(url) ?: url.take(40)
        val req = PendingDownload(
            url = url,
            fileName = guessed,
            domain = domain,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            referer = referer,
            contentLength = contentLength
        )
        if (confirmBeforeDownload) {
            _pending.value = req
        } else {
            startNow(req)
            onStartedImmediately?.invoke(guessed)
        }
    }

    fun dismissConfirmation() {
        _pending.value = null
    }

    fun confirmAndStart(req: PendingDownload): DownloadItem {
        _pending.value = null
        return startNow(req)
    }

    fun startNow(req: PendingDownload): DownloadItem {
        val id = UUID.randomUUID().toString()
        val initial = DownloadItem(
            id = id,
            fileName = req.fileName,
            url = req.url,
            domain = req.domain,
            mimeType = req.mimeType,
            status = DownloadStatus.RUNNING,
            bytesDownloaded = 0L,
            totalBytes = req.contentLength.coerceAtLeast(0L),
            createdAt = System.currentTimeMillis()
        )
        updateItems { listOf(initial) + it }
        launchStreamingJob(initial, req)
        return initial
    }

    fun retry(item: DownloadItem) {
        cancel(item)
        val req = PendingDownload(
            url = item.url,
            fileName = item.fileName,
            domain = item.domain,
            userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36",
            contentDisposition = "",
            mimeType = item.mimeType,
            referer = "",
            contentLength = item.totalBytes
        )
        updateItem(item.id) {
            it.copy(status = DownloadStatus.RUNNING, bytesDownloaded = 0L, speedBytesPerSec = 0L, errorMessage = "")
        }
        launchStreamingJob(item, req)
    }

    fun cancel(item: DownloadItem) {
        jobs.remove(item.id)?.cancel()
        updateItem(item.id) {
            if (it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PENDING) {
                it.copy(status = DownloadStatus.FAILED, speedBytesPerSec = 0L, errorMessage = "Dibatalkan")
            } else it
        }
        syncForegroundNotification()
    }

    fun delete(item: DownloadItem, deleteFile: Boolean) {
        jobs.remove(item.id)?.cancel()
        if (deleteFile && item.localUri.isNotBlank()) {
            runCatching {
                val uri = Uri.parse(item.localUri)
                if (uri.scheme == "content") context.contentResolver.delete(uri, null, null)
                else uri.path?.let { File(it).delete() }
            }
        }
        updateItems { list -> list.filterNot { it.id == item.id } }
        syncForegroundNotification()
    }

    fun openFile(item: DownloadItem): Boolean = runCatching {
        if (item.localUri.isBlank()) return false
        val uri = Uri.parse(item.localUri)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Buka ${item.fileName}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun shareFile(item: DownloadItem): Boolean = runCatching {
        val intent = if (item.localUri.isNotBlank()) {
            Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.localUri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, item.url)
            }
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan ${item.fileName}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    private fun launchStreamingJob(item: DownloadItem, req: PendingDownload) {
        val job = scope.launch(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            var targetUri: Uri? = null
            var outStream: OutputStream? = null
            var legacyFile: File? = null
            var isMediaStorePending = false

            try {
                syncForegroundNotification()
                var currentUrl = req.url
                var redirects = 0
                while (redirects < 8) {
                    val u = URL(currentUrl)
                    conn = (u.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        setRequestProperty("Accept", "*/*")
                        setRequestProperty(
                            "User-Agent",
                            req.userAgent.ifBlank {
                                "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
                            }
                        )
                        if (req.referer.isNotBlank()) setRequestProperty("Referer", req.referer)
                        runCatching {
                            CookieManager.getInstance().getCookie(currentUrl)?.takeIf { it.isNotBlank() }?.let {
                                setRequestProperty("Cookie", it)
                            }
                        }
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location")
                            ?: throw Exception("Redirect kosong (HTTP $code)")
                        currentUrl = URL(u, loc).toString()
                        conn.disconnect()
                        conn = null
                        redirects++
                        continue
                    }
                    if (code !in 200..299) {
                        throw Exception("Server menolak (HTTP $code)")
                    }
                    break
                }

                val activeConn = conn ?: throw Exception("Terlalu banyak pengalihan URL.")
                val responseDisp = activeConn.getHeaderField("Content-Disposition").orEmpty().ifBlank { req.contentDisposition }
                val responseMime = activeConn.contentType?.substringBefore(';')?.trim()?.ifBlank { req.mimeType } ?: req.mimeType
                val finalName = sanitizeFileName(URLUtil.guessFileName(currentUrl, responseDisp, responseMime))
                val totalLen = activeConn.contentLengthLong.takeIf { it > 0L } ?: req.contentLength.coerceAtLeast(0L)

                updateItem(item.id) {
                    it.copy(fileName = finalName, mimeType = responseMime, totalBytes = totalLen, status = DownloadStatus.RUNNING)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, finalName)
                        put(MediaStore.Downloads.MIME_TYPE, responseMime)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw Exception("Gagal membuat file di folder Download.")
                    targetUri = uri
                    isMediaStorePending = true
                    outStream = context.contentResolver.openOutputStream(uri)
                        ?: throw Exception("Gagal membuka aliran penulisan file.")
                } else {
                    @Suppress("DEPRECATION")
                    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
                    val file = uniqueFile(dir, finalName)
                    legacyFile = file
                    targetUri = Uri.fromFile(file)
                    outStream = FileOutputStream(file)
                }

                val buffer = ByteArray(32 * 1024)
                var downloaded = 0L
                var lastEmitTime = System.currentTimeMillis()
                var lastEmitBytes = 0L

                activeConn.inputStream.use { input ->
                    outStream.let { stream ->
                        stream ?: throw Exception("Aliran file tidak tersedia.")
                        stream.use { output ->
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastEmitTime
                            if (elapsed >= 300L) {
                                val speed = ((downloaded - lastEmitBytes) * 1000L) / elapsed.coerceAtLeast(1L)
                                lastEmitTime = now
                                lastEmitBytes = downloaded
                                updateItem(item.id) {
                                    it.copy(
                                        bytesDownloaded = downloaded,
                                        totalBytes = if (totalLen > 0L) totalLen else it.totalBytes,
                                        speedBytesPerSec = speed,
                                        status = DownloadStatus.RUNNING
                                    )
                                }
                                syncForegroundNotification()
                            }
                        }
                        output.flush()
                        }
                    }
                }

                if (!isActive) throw kotlinx.coroutines.CancellationException()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && targetUri != null) {
                    val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    context.contentResolver.update(targetUri, doneValues, null, null)
                    isMediaStorePending = false
                }

                updateItem(item.id) {
                    it.copy(
                        fileName = finalName,
                        status = DownloadStatus.COMPLETED,
                        bytesDownloaded = downloaded,
                        totalBytes = if (totalLen > 0L) totalLen else downloaded,
                        speedBytesPerSec = 0L,
                        localUri = targetUri?.toString().orEmpty(),
                        errorMessage = ""
                    )
                }
                BrowticForegroundService.postDoneNotification(
                    context,
                    title = "Unduhan selesai",
                    detail = finalName,
                    openDownloads = true,
                    notifId = BrowticForegroundService.DONE_NOTIF_BASE_ID + (item.id.hashCode() and 0x7F)
                )
            } catch (_: kotlinx.coroutines.CancellationException) {
                cleanupPartial(targetUri, legacyFile, isMediaStorePending)
                updateItem(item.id) {
                    it.copy(status = DownloadStatus.FAILED, speedBytesPerSec = 0L, errorMessage = "Dibatalkan")
                }
            } catch (e: Exception) {
                cleanupPartial(targetUri, legacyFile, isMediaStorePending)
                updateItem(item.id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message?.take(80) ?: "Gagal mengunduh"
                    )
                }
            } finally {
                runCatching { conn?.disconnect() }
                jobs.remove(item.id)
                syncForegroundNotification()
            }
        }
        jobs[item.id] = job
    }

    private fun cleanupPartial(uri: Uri?, legacyFile: File?, pendingMediaStore: Boolean) {
        if (pendingMediaStore && uri != null) {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
        if (legacyFile != null && legacyFile.exists()) {
            runCatching { legacyFile.delete() }
        }
    }

    private fun syncForegroundNotification() {
        val active = _items.value.filter { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PENDING }
        if (active.isEmpty()) {
            BrowticForegroundService.updateDownloadStatus(context, active = false)
            return
        }
        val first = active.first()
        val pct = if (first.totalBytes > 0L) ((first.bytesDownloaded * 100L) / first.totalBytes).toInt().coerceIn(0, 100) else -1
        val title = if (active.size == 1) "Mengunduh ${first.fileName}" else "Mengunduh ${active.size} file"
        val detail = if (pct >= 0) "$pct% · ${formatSpeed(first.speedBytesPerSec)}" else formatSpeed(first.speedBytesPerSec)
        BrowticForegroundService.updateDownloadStatus(context, active = true, title = title, detail = detail, progressPercent = pct)
    }

    private fun updateItem(id: String, transform: (DownloadItem) -> DownloadItem) {
        _items.update { list ->
            val next = list.map { if (it.id == id) transform(it) else it }
            persist(next)
            next
        }
    }

    private fun updateItems(transform: (List<DownloadItem>) -> List<DownloadItem>) {
        _items.update { list ->
            val next = transform(list)
            persist(next)
            next
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .take(120)
            .ifBlank { "unduhan_${System.currentTimeMillis()}" }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 1
        while (candidate.exists() && n < 200) {
            candidate = File(dir, "$base ($n)$ext")
            n++
        }
        return candidate
    }

    private fun loadPersisted(): List<DownloadItem> {
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val st = runCatching { DownloadStatus.valueOf(o.optString("status")) }.getOrDefault(DownloadStatus.FAILED)
                add(
                    DownloadItem(
                        id = o.optString("id"),
                        fileName = o.optString("fileName"),
                        url = o.optString("url"),
                        domain = o.optString("domain"),
                        mimeType = o.optString("mimeType", "application/octet-stream"),
                        status = if (st == DownloadStatus.RUNNING || st == DownloadStatus.PENDING) DownloadStatus.FAILED else st,
                        bytesDownloaded = o.optLong("soFar", 0L),
                        totalBytes = o.optLong("total", 0L),
                        localUri = o.optString("localUri", ""),
                        errorMessage = o.optString("error", ""),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                )
            }
        }
    }

    private fun persist(list: List<DownloadItem>) {
        val arr = JSONArray()
        list.take(150).forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("fileName", it.fileName)
                    .put("url", it.url)
                    .put("domain", it.domain)
                    .put("mimeType", it.mimeType)
                    .put("status", it.status.name)
                    .put("soFar", it.bytesDownloaded)
                    .put("total", it.totalBytes)
                    .put("localUri", it.localUri)
                    .put("error", it.errorMessage)
                    .put("createdAt", it.createdAt)
            )
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    companion object {
        fun formatSpeed(bps: Long): String {
            if (bps <= 0L) return "Menghubungkan…"
            val mb = bps / (1024.0 * 1024.0)
            return if (mb >= 1.0) "%.1f MB/s".format(mb) else "${(bps / 1024L).coerceAtLeast(1)} KB/s"
        }
    }
}
