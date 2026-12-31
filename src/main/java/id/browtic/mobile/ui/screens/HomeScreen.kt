package id.browtic.mobile.ui.screens

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import id.browtic.mobile.data.AutopilotMode
import id.browtic.mobile.data.HomeShortcut
import id.browtic.mobile.data.SearchEngine
import id.browtic.mobile.ui.flutter.BrowserPane

@Composable
fun HomeScreen(
    tabId: Int = -1,
    profile: String = "",
    engine: SearchEngine,
    autopilotMode: AutopilotMode,
    isIncognito: Boolean,
    shortcuts: List<HomeShortcut>,
    favicons: Map<String, Bitmap>,
    chatCount: Int,
    voiceText: String?,
    onConsumeVoiceText: () -> Unit,
    onNavigate: (String) -> Unit,
    onPromptAi: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onOpenIncognito: () -> Unit,
    onOpenNormal: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenTasks: () -> Unit,
    onTogglePinShortcut: (String) -> Unit,
    onDismissShortcut: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sites = if (isIncognito) emptyList() else shortcuts
    val data = remember(tabId, profile, engine, autopilotMode, isIncognito, sites, chatCount, voiceText) {
        mapOf(
            "page" to "home",
            "tabId" to tabId,
            "profile" to profile,
            "engine" to if (engine == SearchEngine.CUSTOM) "Browtic" else engine.label,
            "private" to isIncognito,
            "mode" to autopilotMode.label,
            "chat" to (!isIncognito && chatCount > 0),
            "voice" to voiceText,
            "items" to sites.map { mapOf("title" to it.title, "host" to it.host, "pinned" to it.pinned) }
        )
    }
    BrowserPane(data, if (isIncognito) emptyMap() else favicons, modifier) { action, value ->
        val site = sites.find { it.host == value }
        when (action) {
            "search" -> if (value.isNotBlank()) onNavigate(value)
            "voice" -> onVoiceClick()
            "consumed" -> if (value == voiceText) onConsumeVoiceText()
            "downloads" -> onOpenDownloads()
            "switch" -> if (isIncognito) onOpenNormal() else onOpenIncognito()
            "submit" -> if (!isIncognito && value.isNotBlank()) onPromptAi(value)
            "tasks" -> if (!isIncognito) onOpenTasks()
            "chat" -> if (!isIncognito) onOpenChat()
            "open" -> site?.let { onNavigate(it.url) }
            "pin" -> site?.let { onTogglePinShortcut(it.host) }
            "remove" -> site?.let { onDismissShortcut(it.host) }
        }
    }
}
