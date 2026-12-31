package id.browtic.mobile.browser

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebView
import id.browtic.mobile.agent.AgentTaskKind

data class TabAgentBadge(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val kind: AgentTaskKind? = null,
    val shortStatus: String = ""
)

data class BrowserTabUi(
    val id: Int,
    val url: String,
    val title: String,
    val group: String,
    val progress: Int,
    val isLoading: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val favicon: Bitmap?,
    val thumbnail: Bitmap?,
    val agentBadge: TabAgentBadge = TabAgentBadge()
) {
    val isHome: Boolean get() = url.isEmpty()
    val displayHost: String
        get() = if (url.isEmpty()) "Tab baru" else (runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull() ?: url)
}

class BrowserTab(
    val id: Int,
    var url: String = "",
    var title: String = "Tab baru",
    var group: String = "",
    var progress: Int = 100,
    var isLoading: Boolean = false,
    var canGoBack: Boolean = false,
    var canGoForward: Boolean = false,
    var favicon: Bitmap? = null,
    var thumbnail: Bitmap? = null,
    var webView: WebView? = null,
    var alive: Boolean = true,
    var parentTabId: Int? = null,
    var suppressHistory: Boolean = false,
    var agentBadge: TabAgentBadge = TabAgentBadge()
) {
    val isHome: Boolean get() = url.isEmpty()

    internal var loadProblem: id.browtic.mobile.agent.LoadProblem? = null
    internal var navigationEpoch = 0L
    internal var navigationAllowed: ((String) -> Boolean)? = null

    fun toUi(faviconFallback: Bitmap? = null): BrowserTabUi = BrowserTabUi(
        id = id,
        url = url,
        title = title.ifBlank { if (url.isEmpty()) "Tab baru" else url },
        group = group,
        progress = progress,
        isLoading = isLoading,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        favicon = favicon ?: faviconFallback,
        thumbnail = thumbnail,
        agentBadge = agentBadge
    )

    fun captureThumbnail() {
        val v = webView ?: return
        if (!alive || !v.isAttachedToWindow || url.isEmpty() || v.width < 120 || v.height < 120) return
        try {
            val targetW = 320
            val scale = targetW.toFloat() / v.width.toFloat()
            val targetH = (v.height * scale).toInt().coerceIn(200, 480)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            canvas.translate(-v.scrollX.toFloat(), -v.scrollY.toFloat())
            v.draw(canvas)
            thumbnail = bmp
        } catch (_: Throwable) {
            // Protect against rare WebView draw or OOM exceptions on heavy pages
        }
    }

    fun captureVisionSnapshotBase64(): String? {
        val v = webView ?: return null
        if (!alive || !v.isAttachedToWindow || v.width < 100 || v.height < 100) return null
        return try {
            val targetW = 720
            val scale = targetW.toFloat() / v.width.toFloat()
            val targetH = (v.height * scale).toInt().coerceIn(320, 1280)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            canvas.translate(-v.scrollX.toFloat(), -v.scrollY.toFloat())
            v.draw(canvas)
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
            bmp.recycle()
            java.util.Base64.getEncoder().encodeToString(out.toByteArray())
        } catch (_: Throwable) {
            null
        }
    }
}

data class ClosedTabUndo(
    val url: String,
    val title: String,
    val group: String,
    val index: Int
)

typealias FileChooserHandler = (ValueCallback<Array<Uri>>, android.webkit.WebChromeClient.FileChooserParams) -> Boolean
