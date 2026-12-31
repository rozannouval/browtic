package id.browtic.mobile.ui.screens

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import id.browtic.mobile.browser.BrowserTabUi
import id.browtic.mobile.ui.flutter.BrowserPane

@Composable
fun TabSwitcherScreen(
    tabs: List<BrowserTabUi>,
    activeTabId: Int,
    isIncognito: Boolean,
    reduceMotion: Boolean,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    onSwitchNormal: () -> Unit,
    onSwitchPrivate: () -> Unit,
    onDismiss: () -> Unit
) {
    val icons = remember(tabs) {
        buildMap<String, Bitmap> {
            tabs.forEach { t ->
                val bmp = t.favicon
                if (bmp != null && t.displayHost.isNotBlank()) put(t.displayHost, bmp)
            }
        }
    }
    val thumbs = remember(tabs) {
        buildMap<String, Bitmap> {
            tabs.forEach { t ->
                val bmp = t.thumbnail
                if (bmp != null) put(t.id.toString(), bmp)
            }
        }
    }
    val data = remember(tabs, activeTabId, isIncognito, reduceMotion) {
        mapOf(
            "page" to "tabs",
            "activeId" to activeTabId.toString(),
            "private" to isIncognito,
            "items" to tabs.map { t ->
                mapOf(
                    "id" to t.id.toString(),
                    "title" to t.title,
                    "host" to t.displayHost,
                    "group" to t.group,
                    "home" to t.isHome,
                    "agentActive" to t.agentBadge.isActive,
                    "agentStatus" to t.agentBadge.shortStatus
                )
            }
        )
    }
    BrowserPane(state = data, icons = icons, thumbnails = thumbs) { action, value ->
        when (action) {
            "back" -> onDismiss()
            "newTab" -> onNewTab()
            "switchNormal" -> onSwitchNormal()
            "switchPrivate" -> onSwitchPrivate()
            "selectTab" -> value.toIntOrNull()?.let { id ->
                if (tabs.any { it.id == id }) onSelectTab(id)
            }
            "closeTab" -> value.toIntOrNull()?.let { id ->
                if (tabs.any { it.id == id }) onCloseTab(id)
            }
        }
    }
}
