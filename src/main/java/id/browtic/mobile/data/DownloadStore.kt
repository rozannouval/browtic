package id.browtic.mobile.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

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
    val dmId: Long,
    val fileName: String,
    val url: String,
    val domain: String,
    val mimeType: String,
    val status: DownloadStatus,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localUri: String,
    val createdAt: Long
)

class DownloadStore(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val prefs = context.getSharedPreferences("downloads_v3", Context.MODE_PRIVATE)
    private val dm = context.getSystemService(DownloadManager::class.java)

    private val _items = MutableStateFlow<List<DownloadItem>>(loadPersisted())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private val _pending = MutableStateFlow<PendingDownload?>(null)
    val pending: StateFlow<PendingDownload?> = _pending.asStateFlow()

    private var pollJob: Job? = null

    init {
        refreshFromSystem()
        if (hasActiveDownloads()) startPolling()
    }

    fun requestConfirmation(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        referer: String,
        contentLength: Long
    ) {
        val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .ifBlank { "unduhan_${System.currentTimeMillis()}" }
        val domain = VisitTracker.extractHost(url) ?: url.take(40)
        _pending.value = PendingDownload(
            url = url,
            fileName = guessed,
            domain = domain,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            referer = referer,
            contentLength = contentLength
        )
    }

    fun dismissConfirmation() {
        _pending.value = null
    }

    fun confirmAndStart(req: PendingDownload): Result<DownloadItem> {
        _pending.value = null
        return enqueue(req)
    }

    private fun enqueue(req: PendingDownload): Result<DownloadItem> = runCatching {
        val uri = Uri.parse(req.url)
        val dmReq = DownloadManager.Request(uri).apply {
            setTitle(req.fileName)
            setDescription("Browtic · ${req.domain}")
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, req.fileName)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            if (req.mimeType.isNotBlank()) setMimeType(req.mimeType)
            if (req.userAgent.isNotBlank()) addRequestHeader("User-Agent", req.userAgent)
            if (req.referer.isNotBlank()) addRequestHeader("Referer", req.referer)
            runCatching {
                CookieManager.getInstance().getCookie(req.url)?.takeIf { it.isNotBlank() }?.let {
                    addRequestHeader("Cookie", it)
                }
            }
        }
        val dmId = dm.enqueue(dmReq)
        val item = DownloadItem(
            id = UUID.randomUUID().toString(),
            dmId = dmId,
            fileName = req.fileName,
            url = req.url,
            domain = req.domain,
            mimeType = req.mimeType,
            status = DownloadStatus.PENDING,
            bytesDownloaded = 0L,
            totalBytes = req.contentLength.coerceAtLeast(0L),
            localUri = "",
            createdAt = System.currentTimeMillis()
        )
        val updated = listOf(item) + _items.value
        _items.value = updated
        persist(updated)
        startPolling()
        item
    }

    fun retry(item: DownloadItem): Result<DownloadItem> {
        return enqueue(
            PendingDownload(
                url = item.url,
                fileName = item.fileName,
                domain = item.domain,
                userAgent = "Mozilla/5.0 Browtic/0.3",
                contentDisposition = "",
                mimeType = item.mimeType,
                referer = "",
                contentLength = item.totalBytes
            )
        )
    }

    fun cancel(item: DownloadItem) {
        if (item.dmId > 0L) runCatching { dm.remove(item.dmId) }
        val updated = _items.value.map {
            if (it.id == item.id) it.copy(status = DownloadStatus.FAILED) else it
        }
        _items.value = updated
        persist(updated)
    }

    fun delete(item: DownloadItem, deleteFile: Boolean) {
        if (deleteFile && item.dmId > 0L) {
            runCatching { dm.remove(item.dmId) }
        }
        val updated = _items.value.filterNot { it.id == item.id }
        _items.value = updated
        persist(updated)
    }

    fun openFile(item: DownloadItem): Boolean = runCatching {
        val uri = resolveUri(item) ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Buka ${item.fileName}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun shareFile(item: DownloadItem): Boolean = runCatching {
        val uri = resolveUri(item)
        val intent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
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

    private fun resolveUri(item: DownloadItem): Uri? {
        if (item.dmId > 0L) {
            runCatching { dm.getUriForDownloadedFile(item.dmId) }.getOrNull()?.let { return it }
        }
        return item.localUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
    }

    fun refreshFromSystem() {
        val current = _items.value
        if (current.isEmpty()) return
        val ids = current.map { it.dmId }.filter { it > 0L }.toLongArray()
        if (ids.isEmpty()) return
        val query = DownloadManager.Query().setFilterById(*ids)
        val statusMap = HashMap<Long, Triple<DownloadStatus, Long, Long>>()
        val uriMap = HashMap<Long, String>()

        runCatching {
            dm.query(query)?.use { cursor ->
                val idxId = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val idxStatus = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val idxSoFar = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val idxTotal = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val idxUri = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idxId)
                    val s = when (cursor.getInt(idxStatus)) {
                        DownloadManager.STATUS_PENDING -> DownloadStatus.PENDING
                        DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
                        DownloadManager.STATUS_PAUSED -> DownloadStatus.PAUSED
                        DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.COMPLETED
                        else -> DownloadStatus.FAILED
                    }
                    val soFar = cursor.getLong(idxSoFar).coerceAtLeast(0L)
                    val total = cursor.getLong(idxTotal).coerceAtLeast(0L)
                    statusMap[id] = Triple(s, soFar, total)
                    cursor.getString(idxUri)?.let { uriMap[id] = it }
                }
            }
        }

        val updated = current.map { item ->
            val st = statusMap[item.dmId] ?: return@map item
            item.copy(
                status = st.first,
                bytesDownloaded = st.second,
                totalBytes = if (st.third > 0L) st.third else item.totalBytes,
                localUri = uriMap[item.dmId] ?: item.localUri
            )
        }
        if (updated != current) {
            _items.value = updated
            persist(updated)
        }
    }

    private fun hasActiveDownloads(): Boolean =
        _items.value.any { it.status == DownloadStatus.PENDING || it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PAUSED }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch(Dispatchers.IO) {
            while (isActive && hasActiveDownloads()) {
                refreshFromSystem()
                delay(650)
            }
        }
    }

    private fun loadPersisted(): List<DownloadItem> {
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    DownloadItem(
                        id = o.optString("id"),
                        dmId = o.optLong("dmId", -1L),
                        fileName = o.optString("fileName"),
                        url = o.optString("url"),
                        domain = o.optString("domain"),
                        mimeType = o.optString("mimeType", "application/octet-stream"),
                        status = runCatching { DownloadStatus.valueOf(o.optString("status")) }.getOrDefault(DownloadStatus.COMPLETED),
                        bytesDownloaded = o.optLong("soFar", 0L),
                        totalBytes = o.optLong("total", 0L),
                        localUri = o.optString("localUri", ""),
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
                    .put("dmId", it.dmId)
                    .put("fileName", it.fileName)
                    .put("url", it.url)
                    .put("domain", it.domain)
                    .put("mimeType", it.mimeType)
                    .put("status", it.status.name)
                    .put("soFar", it.bytesDownloaded)
                    .put("total", it.totalBytes)
                    .put("localUri", it.localUri)
                    .put("createdAt", it.createdAt)
            )
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }
}
