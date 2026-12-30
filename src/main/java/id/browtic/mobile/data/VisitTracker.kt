package id.browtic.mobile.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import kotlin.math.exp

data class VisitRecord(
    val host: String,
    val url: String,
    val title: String,
    val visitCount: Int,
    val lastVisitedMs: Long,
    val pinned: Boolean = false,
    val dismissed: Boolean = false
)

data class HomeShortcut(
    val host: String,
    val url: String,
    val title: String,
    val visitCount: Int,
    val pinned: Boolean = false,
    val isStarter: Boolean = false
)

class VisitTracker(initialJson: String = "[]") {
    private val records = LinkedHashMap<String, VisitRecord>()

    init {
        loadFromJson(initialJson)
    }

    fun loadFromJson(raw: String) {
        records.clear()
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val host = normalizeHost(o.optString("host"))
            if (host.isEmpty()) continue
            records[host] = VisitRecord(
                host = host,
                url = o.optString("url", "https://$host"),
                title = o.optString("title", shortLabel(host)),
                visitCount = o.optInt("count", 1).coerceAtLeast(1),
                lastVisitedMs = o.optLong("last", 0L),
                pinned = o.optBoolean("pinned", false),
                dismissed = o.optBoolean("dismissed", false)
            )
        }
    }

    fun toJson(): String {
        val arr = JSONArray()
        records.values.forEach {
            arr.put(
                JSONObject()
                    .put("host", it.host)
                    .put("url", it.url)
                    .put("title", it.title)
                    .put("count", it.visitCount)
                    .put("last", it.lastVisitedMs)
                    .put("pinned", it.pinned)
                    .put("dismissed", it.dismissed)
            )
        }
        return arr.toString()
    }

    fun recordVisit(url: String, pageTitle: String, nowMs: Long = System.currentTimeMillis()) {
        val host = extractHost(url) ?: return
        if (host.endsWith(".invalid") || host == "localhost") return
        val existing = records[host]
        val displayTitle = cleanTitle(pageTitle, host)
        val canonicalUrl = if (existing?.pinned == true) existing.url else "https://$host"
        records[host] = if (existing == null) {
            VisitRecord(
                host = host,
                url = canonicalUrl,
                title = displayTitle,
                visitCount = 1,
                lastVisitedMs = nowMs
            )
        } else {
            existing.copy(
                title = if (displayTitle.length >= 2) displayTitle else existing.title,
                url = canonicalUrl,
                visitCount = existing.visitCount + 1,
                lastVisitedMs = nowMs,
                dismissed = false
            )
        }
        // Cap stored domains cleanly
        if (records.size > 150) {
            val evict = records.values
                .filter { !it.pinned }
                .minByOrNull { score(it, nowMs) }
            if (evict != null) records.remove(evict.host)
        }
    }

    fun togglePin(host: String) {
        val norm = normalizeHost(host)
        val existing = records[norm] ?: return
        records[norm] = existing.copy(pinned = !existing.pinned, dismissed = false)
    }

    fun dismiss(host: String) {
        val norm = normalizeHost(host)
        val existing = records[norm]
        if (existing != null) {
            records[norm] = existing.copy(dismissed = true, pinned = false)
        } else {
            records[norm] = VisitRecord(norm, "https://$norm", shortLabel(norm), 0, 0L, dismissed = true)
        }
    }

    fun clearAll() {
        records.clear()
    }

    fun topShortcuts(limit: Int = 8, nowMs: Long = System.currentTimeMillis()): List<HomeShortcut> {
        val active = records.values
            .filter { !it.dismissed && it.visitCount > 0 }
            .sortedWith(
                compareByDescending<VisitRecord> { it.pinned }
                    .thenByDescending { score(it, nowMs) }
            )
            .take(limit)
            .map {
                HomeShortcut(
                    host = it.host,
                    url = it.url,
                    title = it.title,
                    visitCount = it.visitCount,
                    pinned = it.pinned,
                    isStarter = false
                )
            }
            .toMutableList()

        // Fill remaining slots with tasteful starter shortcuts on fresh installs (< 4 visited sites)
        if (active.size < limit) {
            val usedHosts = active.map { it.host }.toSet()
            val dismissedHosts = records.values.filter { it.dismissed }.map { it.host }.toSet()
            for (starter in STARTER_SHORTCUTS) {
                if (active.size >= limit) break
                if (starter.host !in usedHosts && starter.host !in dismissedHosts) {
                    active.add(starter)
                }
            }
        }
        return active
    }

    private fun score(r: VisitRecord, nowMs: Long): Double {
        val ageDays = ((nowMs - r.lastVisitedMs).coerceAtLeast(0L)).toDouble() / 86_400_000.0
        val recency = exp(-ageDays / 21.0)
        return r.visitCount * (0.45 + 0.55 * recency)
    }

    companion object {
        val STARTER_SHORTCUTS = listOf(
            HomeShortcut("gemini.google.com", "https://gemini.google.com", "Gemini", 0, isStarter = true),
            HomeShortcut("youtube.com", "https://www.youtube.com", "YouTube", 0, isStarter = true),
            HomeShortcut("github.com", "https://github.com", "GitHub", 0, isStarter = true),
            HomeShortcut("scholar.google.com", "https://scholar.google.com", "Scholar", 0, isStarter = true),
            HomeShortcut("id.wikipedia.org", "https://id.wikipedia.org", "Wikipedia", 0, isStarter = true),
            HomeShortcut("demo.invalid", "https://demo.invalid/?page=1", "Demo Soal", 0, isStarter = true)
        )

        fun extractHost(url: String): String? = try {
            val h = URI(url).host ?: return null
            normalizeHost(h)
        } catch (_: Exception) {
            null
        }

        fun normalizeHost(raw: String): String =
            raw.trim().lowercase().removePrefix("www.")

        fun shortLabel(host: String): String {
            val clean = normalizeHost(host)
            val part = clean.substringBefore('.')
            return part.replaceFirstChar { it.uppercaseChar() }.ifBlank { clean }
        }

        private fun cleanTitle(pageTitle: String, host: String): String {
            val t = pageTitle.trim()
            if (t.isEmpty() || t.startsWith("http", ignoreCase = true) || t.equals(host, ignoreCase = true)) {
                return shortLabel(host)
            }
            // Prefer concise site name instead of ultra-long article headline
            val parts = t.split(" - ", " | ", " — ", " · ").map { it.trim() }.filter { it.isNotEmpty() }
            val candidate = if (parts.size >= 2 && parts.last().length in 2..18) parts.last() else parts.first()
            return candidate.take(16)
        }
    }
}
