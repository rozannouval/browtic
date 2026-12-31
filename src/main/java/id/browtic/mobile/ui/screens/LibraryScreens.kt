package id.browtic.mobile.ui.screens

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import id.browtic.mobile.data.BookmarkEntry
import id.browtic.mobile.data.HistoryEntry
import id.browtic.mobile.data.VisitTracker
import id.browtic.mobile.ui.flutter.BrowserPane

@Composable
fun HistoryScreen(
    items: List<HistoryEntry>,
    favicons: Map<String, Bitmap>,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRemove: (String) -> Unit,
    onOpenClearData: () -> Unit
) = SavedPages("history", remember(items) { items.map { it.title to it.url } },
    favicons, onBack, onOpenUrl, onRemove, onOpenClearData)

@Composable
fun BookmarksScreen(
    items: List<BookmarkEntry>,
    favicons: Map<String, Bitmap>,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRemove: (String) -> Unit
) = SavedPages("bookmarks", remember(items) { items.map { it.title to it.url } },
    favicons, onBack, onOpenUrl, onRemove, null)

@Composable
private fun SavedPages(
    page: String,
    entries: List<Pair<String, String>>,
    favicons: Map<String, Bitmap>,
    back: () -> Unit,
    open: (String) -> Unit,
    remove: (String) -> Unit,
    clear: (() -> Unit)?
) {
    val data = remember(page, entries) {
        mapOf("page" to page, "items" to entries.map { (title, url) ->
            mapOf("title" to title, "url" to url, "host" to VisitTracker.extractHost(url).orEmpty())
        })
    }
    BrowserPane(data, favicons) { action, value ->
        when (action) {
            "back" -> back()
            "clear" -> clear?.invoke()
            "open" -> if (entries.any { it.second == value }) open(value)
            "remove" -> if (entries.any { it.second == value }) remove(value)
        }
    }
}

@Composable
fun ClearDataScreen(
    onBack: () -> Unit,
    onConfirmClear: (history: Boolean, cookies: Boolean, cache: Boolean, reports: Boolean) -> Unit
) {
    BrowserPane(mapOf("page" to "clear"), emptyMap()) { action, value ->
        if (action == "back") onBack()
        if (action == "confirmClear") {
            val selected = value.split(',').toSet()
            if (selected.isNotEmpty() && setOf("history", "cookies", "cache", "reports").containsAll(selected)) {
                onConfirmClear("history" in selected, "cookies" in selected, "cache" in selected, "reports" in selected)
            }
        }
    }
}
