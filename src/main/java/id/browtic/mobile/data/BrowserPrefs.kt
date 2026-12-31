package id.browtic.mobile.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

enum class AutopilotMode(val id: String, val label: String, val subtitle: String) {
    CONFIRM(
        id = "CONFIRM",
        label = "Tanya Dulu",
        subtitle = "Minta persetujuan sebelum agen mulai mengendalikan layar."
    ),
    AUTO(
        id = "AUTO",
        label = "Otomatis",
        subtitle = "Langsung eksekusi jika perintah jelas, minta izin jika masih ragu."
    ),
    TURBO(
        id = "TURBO",
        label = "Turbo",
        subtitle = "Langsung jalankan penuh tanpa dialog persetujuan di awal."
    );

    companion object {
        fun fromId(raw: String?): AutopilotMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class AppThemeMode(val id: String, val label: String) {
    SYSTEM("Sistem", "Sistem"),
    LIGHT("Terang", "Terang"),
    DARK("Gelap", "Gelap");

    companion object {
        fun fromId(raw: String?): AppThemeMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class SearchEngine(val id: String, val label: String, val domainHint: String, val template: String) {
    GOOGLE("Google", "Google", "google.com", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "DuckDuckGo", "duckduckgo.com", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "Bing", "bing.com", "https://www.bing.com/search?q=%s"),
    BRAVE("Brave", "Brave Search", "search.brave.com", "https://search.brave.com/search?q=%s"),
    ECOSIA("Ecosia", "Ecosia", "ecosia.org", "https://www.ecosia.org/search?q=%s"),
    STARTPAGE("Startpage", "Startpage", "startpage.com", "https://www.startpage.com/sp/search?query=%s"),
    CUSTOM("Kustom", "Kustom", "HTTPS %s", "");

    companion object {
        fun fromId(raw: String?): SearchEngine =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GOOGLE
    }
}

enum class AiProviderPreset(
    val id: String,
    val label: String,
    val endpoint: String,
    val modelHint: String
) {
    GEMINI(
        "Gemini",
        "Google Gemini",
        "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        "gemini-2.5-flash"
    ),
    OPENAI(
        "OpenAI",
        "OpenAI",
        "https://api.openai.com/v1/chat/completions",
        "gpt-4o-mini"
    ),
    OPENROUTER(
        "OpenRouter",
        "OpenRouter",
        "https://openrouter.ai/api/v1/chat/completions",
        "google/gemini-2.5-flash"
    ),
    GROQ(
        "Groq",
        "Groq",
        "https://api.groq.com/openai/v1/chat/completions",
        "llama-3.3-70b-versatile"
    ),
    MISTRAL(
        "Mistral",
        "Mistral AI",
        "https://api.mistral.ai/v1/chat/completions",
        "mistral-small-latest"
    ),
    CUSTOM(
        "Kustom",
        "Endpoint Kustom",
        "",
        "model-id"
    );

    companion object {
        fun matchEndpoint(url: String): AiProviderPreset =
            entries.firstOrNull { it != CUSTOM && it.endpoint == url } ?: CUSTOM
    }
}

data class BrowserSettings(
    val theme: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val reduceMotion: Boolean = false,
    val engine: SearchEngine = SearchEngine.GOOGLE,
    val customEngineTemplate: String = "",
    val textZoom: Int = 100,
    val saveHistory: Boolean = true,
    val restoreTabs: Boolean = true,
    val thirdPartyCookies: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val safeBrowsing: Boolean = true,
    val systemAutofill: Boolean = true,
    val notifyOnDone: Boolean = true,
    val confirmBeforeDownload: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val preferredLanguage: String = "",
    // Agentic AI v0.4 settings
    val autopilotMode: AutopilotMode = AutopilotMode.AUTO,
    val watchAgent: Boolean = true,
    val autoFillQuiz: Boolean = true,
    val autoSubmit: Boolean = false,
    val maxQuizPages: Int = 10,
    val maxAgentSteps: Int = 15,
    val maxConcurrentAgents: Int = 3,
    val localLlmUseGpu: Boolean = false,
    // Model assignments (3 roles: 0=Autopilot/Nav, 1=Read/Research, 2=Quiz)
    val role0: String = "",
    val role1: String = "",
    val role2: String = "",
    val backup0: String = "",
    val backup1: String = "",
    val backup2: String = "",
    val backups0: List<String> = emptyList(),
    val backups1: List<String> = emptyList(),
    val backups2: List<String> = emptyList()
) {
    fun primaryModelFor(role: Int): String = when (role) {
        0 -> role0
        1 -> role1
        else -> role2
    }

    fun backupsFor(role: Int): List<String> = when (role) {
        0 -> backups0.ifEmpty { listOfNotNull(backup0.takeIf { it.isNotBlank() }) }
        1 -> backups1.ifEmpty { listOfNotNull(backup1.takeIf { it.isNotBlank() }) }
        else -> backups2.ifEmpty { listOfNotNull(backup2.takeIf { it.isNotBlank() }) }
    }

    fun backupModelFor(role: Int): String = backupsFor(role).firstOrNull().orEmpty()

    fun withRoleModel(role: Int, isBackup: Boolean, modelId: String): BrowserSettings = when {
        !isBackup && role == 0 -> copy(role0 = modelId)
        !isBackup && role == 1 -> copy(role1 = modelId)
        !isBackup -> copy(role2 = modelId)
        else -> withBackupsFor(role, if (modelId.isBlank()) emptyList() else listOf(modelId))
    }

    fun withBackupsFor(role: Int, list: List<String>): BrowserSettings {
        val clean = list.filter { it.isNotBlank() }.distinct()
        return when (role) {
            0 -> copy(backups0 = clean, backup0 = clean.firstOrNull().orEmpty())
            1 -> copy(backups1 = clean, backup1 = clean.firstOrNull().orEmpty())
            else -> copy(backups2 = clean, backup2 = clean.firstOrNull().orEmpty())
        }
    }

    fun removeModelEverywhere(modelId: String): BrowserSettings = copy(
        role0 = if (role0 == modelId) "" else role0,
        role1 = if (role1 == modelId) "" else role1,
        role2 = if (role2 == modelId) "" else role2,
        backups0 = backups0.filterNot { it == modelId },
        backups1 = backups1.filterNot { it == modelId },
        backups2 = backups2.filterNot { it == modelId },
        backup0 = if (backup0 == modelId) backups0.firstOrNull { it != modelId }.orEmpty() else backup0,
        backup1 = if (backup1 == modelId) backups1.firstOrNull { it != modelId }.orEmpty() else backup1,
        backup2 = if (backup2 == modelId) backups2.firstOrNull { it != modelId }.orEmpty() else backup2
    )

    fun buildSearchUrl(query: String): String {
        val encoded = android.net.Uri.encode(query)
        val tpl = if (engine == SearchEngine.CUSTOM && customEngineTemplate.contains("%s")) {
            customEngineTemplate
        } else {
            SearchEngine.GOOGLE.template.takeIf { engine == SearchEngine.CUSTOM } ?: engine.template
        }
        return tpl.replace("%s", encoded)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("theme", theme.id)
        put("dynamicColor", dynamicColor)
        put("reduce", reduceMotion)
        put("engine", engine.id)
        put("template", customEngineTemplate)
        put("zoom", textZoom)
        put("history", saveHistory)
        put("restore", restoreTabs)
        put("cookies", thirdPartyCookies)
        put("js", javaScriptEnabled)
        put("safe", safeBrowsing)
        put("fill", systemAutofill)
        put("notify", notifyOnDone)
        put("confirmDownload", confirmBeforeDownload)
        put("adBlock", adBlockEnabled)
        put("preferredLanguage", preferredLanguage)
        put("autopilotMode", autopilotMode.id)
        put("watch", watchAgent)
        put("write", autoFillQuiz)
        put("autoSubmit", autoSubmit)
        put("limit", maxQuizPages)
        put("maxAgentSteps", maxAgentSteps)
        put("steps", maxConcurrentAgents)
        put("localLlmUseGpu", localLlmUseGpu)
        put("role0", role0); put("role1", role1); put("role2", role2)
        val b0 = backupsFor(0); val b1 = backupsFor(1); val b2 = backupsFor(2)
        put("backup0", b0.firstOrNull().orEmpty())
        put("backup1", b1.firstOrNull().orEmpty())
        put("backup2", b2.firstOrNull().orEmpty())
        put("backups0", JSONArray(b0))
        put("backups1", JSONArray(b1))
        put("backups2", JSONArray(b2))
    }

    companion object {
        private fun readStringList(json: JSONObject, arrayKey: String, legacyKey: String): List<String> {
            val arr = json.optJSONArray(arrayKey)
            if (arr != null) {
                return buildList {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i).trim()
                        if (v.isNotEmpty() && v !in this) add(v)
                    }
                }
            }
            val legacy = json.optString(legacyKey, "").trim()
            return if (legacy.isNotEmpty()) listOf(legacy) else emptyList()
        }

        fun fromJson(json: JSONObject): BrowserSettings {
            val legacyAuto = json.optBoolean("auto", false)
            val autopilotRaw = json.optString("autopilotMode", "")
            val autopilotMode = if (autopilotRaw.isNotEmpty()) {
                AutopilotMode.fromId(autopilotRaw)
            } else if (legacyAuto) {
                AutopilotMode.TURBO
            } else {
                AutopilotMode.AUTO
            }
            val b0 = readStringList(json, "backups0", "backup0")
            val b1 = readStringList(json, "backups1", "backup1")
            val b2 = readStringList(json, "backups2", "backup2")
            return BrowserSettings(
                theme = AppThemeMode.fromId(json.optString("theme", "Sistem")),
                dynamicColor = json.optBoolean("dynamicColor", true),
                reduceMotion = json.optBoolean("reduce", false),
                engine = SearchEngine.fromId(json.optString("engine", "Google")),
                customEngineTemplate = json.optString("template", ""),
                textZoom = json.optInt("zoom", 100).coerceIn(75, 200),
                saveHistory = json.optBoolean("history", true),
                restoreTabs = json.optBoolean("restore", true),
                thirdPartyCookies = json.optBoolean("cookies", true),
                javaScriptEnabled = json.optBoolean("js", true),
                safeBrowsing = json.optBoolean("safe", true),
                systemAutofill = json.optBoolean("fill", true),
                notifyOnDone = json.optBoolean("notify", true),
                confirmBeforeDownload = json.optBoolean("confirmDownload", true),
                adBlockEnabled = json.optBoolean("adBlock", true),
                preferredLanguage = json.optString("preferredLanguage", ""),
                autopilotMode = autopilotMode,
                watchAgent = json.optBoolean("watch", true),
                // In v0.3 autoFillQuiz defaults to true (fill answers visibly), while autoSubmit is strictly false!
                autoFillQuiz = if (json.has("autopilotMode")) json.optBoolean("write", true) else true,
                autoSubmit = json.optBoolean("autoSubmit", false),
                maxQuizPages = json.optInt("limit", 10).coerceIn(1, 25),
                maxAgentSteps = json.optInt("maxAgentSteps", 15).coerceIn(5, 30),
                maxConcurrentAgents = json.optInt("steps", 3).coerceIn(1, 5),
                localLlmUseGpu = json.optBoolean("localLlmUseGpu", false),
                role0 = json.optString("role0", ""),
                role1 = json.optString("role1", ""),
                role2 = json.optString("role2", ""),
                backup0 = b0.firstOrNull().orEmpty(),
                backup1 = b1.firstOrNull().orEmpty(),
                backup2 = b2.firstOrNull().orEmpty(),
                backups0 = b0,
                backups1 = b1,
                backups2 = b2
            )
        }
    }
}

data class HistoryEntry(val title: String, val url: String, val timeMs: Long)
data class BookmarkEntry(val title: String, val url: String)
data class SavedTabSnapshot(val url: String, val title: String, val group: String, val active: Boolean)

class BrowserPrefs(context: Context, private val incognito: Boolean) {
    val store: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun loadProfile(): String = if (incognito) "" else store.getString("profile", "") ?: ""

    fun saveProfile(name: String) {
        if (!incognito) store.edit().putString("profile", name).apply()
    }

    private fun scope(profile: String): String = "local:$profile:"

    fun loadSettings(): BrowserSettings {
        val raw = store.getString("prefs", "{}") ?: "{}"
        return try {
            BrowserSettings.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            BrowserSettings()
        }
    }

    fun saveSettings(settings: BrowserSettings) {
        if (!incognito) {
            store.edit().putString("prefs", settings.toJson().toString()).apply()
        }
    }

    fun loadHistory(profile: String): List<HistoryEntry> {
        if (incognito) return emptyList()
        val arr = parseArray(store.getString(scope(profile) + "history", "[]"))
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.isNotEmpty()) add(HistoryEntry(o.optString("title", url), url, o.optLong("time", 0L)))
            }
        }
    }

    fun saveHistory(profile: String, entries: List<HistoryEntry>) {
        if (incognito) return
        val arr = JSONArray()
        entries.take(400).forEach {
            arr.put(JSONObject().put("title", it.title).put("url", it.url).put("time", it.timeMs))
        }
        store.edit().putString(scope(profile) + "history", arr.toString()).apply()
    }

    fun loadBookmarks(profile: String): List<BookmarkEntry> {
        if (incognito) return emptyList()
        val arr = parseArray(store.getString(scope(profile) + "bookmarks", "[]"))
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.isNotEmpty()) add(BookmarkEntry(o.optString("title", url), url))
            }
        }
    }

    fun saveBookmarks(profile: String, entries: List<BookmarkEntry>) {
        if (incognito) return
        val arr = JSONArray()
        entries.take(300).forEach {
            arr.put(JSONObject().put("title", it.title).put("url", it.url))
        }
        store.edit().putString(scope(profile) + "bookmarks", arr.toString()).apply()
    }

    fun loadTabs(profile: String): List<SavedTabSnapshot> {
        if (incognito) return emptyList()
        val arr = parseArray(store.getString(scope(profile) + "tabs", "[]"))
        return buildList {
            for (i in 0 until arr.length().coerceAtMost(32)) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SavedTabSnapshot(
                        url = o.optString("url", ""),
                        title = o.optString("title", "Tab baru"),
                        group = o.optString("group", ""),
                        active = o.optBoolean("active", false)
                    )
                )
            }
        }
    }

    fun saveTabs(profile: String, snapshots: List<SavedTabSnapshot>) {
        if (incognito) return
        val arr = JSONArray()
        snapshots.take(32).forEach {
            arr.put(
                JSONObject()
                    .put("url", it.url)
                    .put("title", it.title)
                    .put("group", it.group)
                    .put("active", it.active)
            )
        }
        store.edit().putString(scope(profile) + "tabs", arr.toString()).apply()
    }

    fun clearSavedTabs(profile: String) {
        if (!incognito) store.edit().remove(scope(profile) + "tabs").apply()
    }

    fun loadVisitsJson(profile: String): String =
        if (incognito) "[]" else store.getString(scope(profile) + "visits", "[]") ?: "[]"

    fun saveVisitsJson(profile: String, json: String) {
        if (!incognito) store.edit().putString(scope(profile) + "visits", json).apply()
    }

    private fun parseArray(raw: String?): JSONArray =
        try { JSONArray(raw ?: "[]") } catch (_: Exception) { JSONArray() }
}
