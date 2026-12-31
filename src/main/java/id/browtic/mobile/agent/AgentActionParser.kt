package id.browtic.mobile.agent

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SpawnTabSpec(val title: String, val url: String, val goal: String = "")

sealed class ParsedAgentAction {
    abstract val thought: String

    data class Navigate(override val thought: String, val url: String) : ParsedAgentAction()
    data class Click(override val thought: String, val id: Int, val label: String = "") : ParsedAgentAction()
    data class TypeText(override val thought: String, val id: Int, val text: String, val submit: Boolean = true) : ParsedAgentAction()
    data class SelectOption(override val thought: String, val id: Int, val value: String) : ParsedAgentAction()
    data class Scroll(override val thought: String, val direction: String = "down") : ParsedAgentAction()
    data class GoBack(override val thought: String) : ParsedAgentAction()
    data class Wait(override val thought: String, val ms: Long = 1500L) : ParsedAgentAction()
    data class SpawnTabs(override val thought: String, val tabs: List<SpawnTabSpec>) : ParsedAgentAction()
    data class Extract(override val thought: String) : ParsedAgentAction()
    data class AskUser(override val thought: String, val reason: String) : ParsedAgentAction()
    data class Done(override val thought: String, val summary: String) : ParsedAgentAction()
}

data class PromptClassification(
    val kind: AgentTaskKind,
    val isClear: Boolean,
    val explanation: String
)

object AgentActionParser {

    fun extractJsonObject(raw: String): JSONObject? {
        val cleaned = raw
            .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*```$"), "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JSONObject(cleaned.substring(start, end + 1)) }.getOrNull()
    }

    fun extractJsonArray(raw: String): JSONArray? {
        val cleaned = raw
            .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*```$"), "")
            .trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        return runCatching { JSONArray(cleaned.substring(start, end + 1)) }.getOrNull()
    }

    fun parseAction(raw: String): ParsedAgentAction? {
        val o = extractJsonObject(raw) ?: return null
        val thought = o.optString("thought", o.optString("reason", "")).trim()
        val action = o.optString("action", "").trim().lowercase(Locale.ROOT)
        return when (action) {
            "navigate", "goto", "open" -> {
                val url = o.optString("url", "").trim()
                if (url.startsWith("https://")) ParsedAgentAction.Navigate(thought, url) else null
            }
            "click", "tap" -> {
                val id = o.optInt("id", -1)
                if (id > 0) ParsedAgentAction.Click(thought, id, o.optString("label", "")) else null
            }
            "type", "input", "fill" -> {
                val id = o.optInt("id", -1)
                val text = o.optString("text", o.optString("value", ""))
                if (id > 0 && text.isNotEmpty()) {
                    ParsedAgentAction.TypeText(thought, id, text, o.optBoolean("submit", true))
                } else null
            }
            "select" -> {
                val id = o.optInt("id", -1)
                val value = o.optString("value", "")
                if (id > 0 && value.isNotEmpty()) ParsedAgentAction.SelectOption(thought, id, value) else null
            }
            "scroll" -> ParsedAgentAction.Scroll(thought, o.optString("direction", "down").lowercase(Locale.ROOT))
            "back" -> ParsedAgentAction.GoBack(thought)
            "wait" -> ParsedAgentAction.Wait(thought, o.optLong("ms", 1500L).coerceIn(300L, 4000L))
            "spawn_tabs", "multitask" -> {
                val arr = o.optJSONArray("tabs") ?: return null
                val specs = buildList {
                    for (i in 0 until arr.length().coerceAtMost(5)) {
                        val t = arr.optJSONObject(i) ?: continue
                        val url = t.optString("url", "").trim()
                        if (url.startsWith("https://")) {
                            add(SpawnTabSpec(t.optString("title", url), url, t.optString("goal", "")))
                        }
                    }
                }
                if (specs.isNotEmpty()) ParsedAgentAction.SpawnTabs(thought, specs) else null
            }
            "extract", "read" -> ParsedAgentAction.Extract(thought)
            "ask_user", "pause" -> ParsedAgentAction.AskUser(thought, o.optString("reason", thought.ifBlank { "Perlu konfirmasi pengguna." }))
            "done", "finish", "complete" -> ParsedAgentAction.Done(thought, o.optString("summary", thought.ifBlank { "Tugas selesai." }))
            else -> null
        }
    }

    fun routePrompt(prompt: String, hasOpenPage: Boolean, turbo: Boolean): PromptClassification {
        val result = classifyPrompt(prompt, hasOpenPage)
        return if (turbo && result.kind == AgentTaskKind.CHAT) result.copy(kind = AgentTaskKind.AUTOPILOT)
        else result
    }

    fun directAddress(goal: String): String? {
        val target = goal.trim().replaceFirst(Regex("""(?i)^(?:(?:tolong|please)\s+)?(?:buka|open|kunjungi|go to)\s+"""), "")
        if (!Regex("""(?i)(?:https://)?(?:[a-z0-9-]+\.)+[a-z]{2,63}(?:[/?#][^\s]*)?""").matches(target)) return null
        return if (target.startsWith("https://", true)) target else "https://$target"
    }

    fun classifyPrompt(prompt: String, hasOpenPage: Boolean): PromptClassification {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        val sensitiveAction = Regex("\\b(hapus akun|delete account|transfer|beli sekarang|checkout|bayar|kirim email|post ke|publish)\\b")
            .containsMatchIn(lower)

        val isQuiz = hasOpenPage && Regex("\\b(kerjakan|jawab|isi.*(soal|pertanyaan|kuis|pilihan ganda|essay)|selesaikan soal|solve|jawabin|bantu.*kuis)\\b")
            .containsMatchIn(lower)
        if (isQuiz) {
            return PromptClassification(
                kind = AgentTaskKind.SOLVE_QUIZ,
                isClear = !sensitiveAction,
                explanation = "Memindai semua soal di halaman aktif dan mengisinya otomatis."
            )
        }

        val isResearch = Regex("\\b(referensi|jurnal|paper|artikel ilmiah|riset|bandingkan|beberapa sumber|banyak jurnal|beberapa jurnal|multi.?tab|scholar|arxiv|pubmed|carikan.*banyak)\\b")
            .containsMatchIn(lower)
        if (isResearch) {
            return PromptClassification(
                kind = AgentTaskKind.MULTI_RESEARCH,
                isClear = !sensitiveAction && trimmed.length >= 12,
                explanation = "Membuka beberapa tab riset secara paralel untuk mengumpulkan referensi dan merangkumnya."
            )
        }

        val isSummarize = hasOpenPage && Regex("\\b(ringkas|rangkum|simpulkan|summarize|tl;?dr|inti halaman|baca halaman|jelaskan artikel|jelaskan halaman)\\b")
            .containsMatchIn(lower)
        if (isSummarize) {
            return PromptClassification(
                kind = AgentTaskKind.SUMMARIZE,
                isClear = true,
                explanation = "Membaca isi utama halaman ini dan membuat ringkasan terstruktur."
            )
        }

        val hasDomainOrUrl = Domains.preferred(trimmed) != null || Regex("(https?://\\S+|\\b[a-z0-9-]+\\.(com|id|org|net|io|tv|cloud|me|gg|ac\\.id|co\\.id)\\b|\\b(otakudesu|youtube|tiktok|tokopedia|shopee|github|wikipedia|lms|classroom|gdrive|scholar|arxiv)\\b)")
            .containsMatchIn(lower)
        val hasBrowserVerb = Regex("\\b(buka|download|unduh|nonton|tonton|putar|klik|tap|login|masuk ke|kunjungi|di web|di situs|open|navigate|go to|click|visit)\\b")
            .containsMatchIn(lower)
        val hasSearchWithWebTarget = Regex("\\b(cari|carikan|search|find)\\b").containsMatchIn(lower) &&
            Regex("\\b(anime|film|movie|video|lagu|mp3|mp4|apk|file|situs|web|link|episode|harga|produk|jadwal|tiket|berita|lirik)\\b")
                .containsMatchIn(lower)

        val hasWebAction = hasDomainOrUrl || hasBrowserVerb || hasSearchWithWebTarget
        if (!hasWebAction && !sensitiveAction) {
            return PromptClassification(
                kind = AgentTaskKind.CHAT,
                isClear = true,
                explanation = "Menjawab langsung melalui Chat AI tanpa membuka tab penelusuran."
            )
        }

        val isClearAutopilot = !sensitiveAction && hasWebAction && trimmed.split(Regex("\\s+")).size >= 3

        return PromptClassification(
            kind = AgentTaskKind.AUTOPILOT,
            isClear = isClearAutopilot,
            explanation = if (isClearAutopilot) {
                "Mengendalikan browser secara langsung untuk menjalankan perintah Anda."
            } else {
                "Perintah terlihat singkat atau berisiko. Konfirmasi sebelum agen mulai mengendalikan layar."
            }
        )
    }

    /** Pure-Kotlin parser for DuckDuckGo HTML search results (zero WebView / zero history!). */
    fun extractDuckDuckGoTargets(html: String): List<Pair<String, String>> {
        val anchorRegex = Regex("""<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val out = mutableListOf<Pair<String, String>>()
        val seen = mutableSetOf<String>()
        for (m in anchorRegex.findAll(html)) {
            val rawHref = decodeHtmlEntities(m.groupValues[1].trim())
            val title = decodeHtmlEntities(m.groupValues[2].replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim())
            val resolved = unwrapDuckDuckGoUrl(rawHref)
            if (resolved.startsWith("https://") &&
                !resolved.contains("duckduckgo.com", ignoreCase = true) &&
                !resolved.contains("ad_domain=", ignoreCase = true) &&
                seen.add(resolved)
            ) {
                out.add(title to resolved)
                if (out.size >= 6) break
            }
        }
        return out
    }

    fun pickBestSilentTarget(goal: String, candidates: List<Pair<String, String>>): String? {
        if (candidates.isEmpty()) return null
        val stopWords = setOf("download", "unduh", "anime", "di", "web", "situs", "buka", "cari", "carikan", "ke", "yang", "dan", "the", "open", "find", "episode", "eps")
        val tokens = goal.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in stopWords }
        if (tokens.isEmpty()) return candidates.first().second

        return candidates.maxByOrNull { (title, url) ->
            val lowerUrl = url.lowercase(Locale.ROOT)
            val lowerTitle = title.lowercase(Locale.ROOT)
            val host = lowerUrl.removePrefix("https://").substringBefore('/').removePrefix("www.")
            var score = 0
            for (tok in tokens) {
                if (host.contains(tok)) score += 6
                if (lowerUrl.contains(tok)) score += 2
                if (lowerTitle.contains(tok)) score += 3
            }
            score
        }?.second
    }

    private fun unwrapDuckDuckGoUrl(rawHref: String): String {
        val normalized = when {
            rawHref.startsWith("//") -> "https:$rawHref"
            rawHref.startsWith("http://") -> "https://" + rawHref.removePrefix("http://")
            else -> rawHref
        }
        val uddg = Regex("[?&]uddg=([^&]+)").find(normalized)?.groupValues?.getOrNull(1)
        return if (uddg != null) {
            runCatching { java.net.URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(normalized)
                .let { if (it.startsWith("http://")) "https://" + it.removePrefix("http://") else it }
        } else {
            normalized
        }
    }

    private fun decodeHtmlEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")

    private val ACTION_STOPWORDS = setOf(
        "download", "unduh", "anime", "film", "video", "di", "web", "situs", "buka", "cari",
        "carikan", "ke", "tolong", "saya", "aku", "yang", "dan", "untuk", "dengan", "pada",
        "the", "open", "find", "search", "go", "to", "from", "please", "in", "on", "of", "for"
    )

    private val CLEAN_DOWNLOAD_HOST_OR_EXT = Regex(
        """\.(mp4|mkv|avi|webm|zip|rar|7z|pdf|apk|mp3|flac)(\?|$|#)|pixeldrain|gofile|mediafire|acefile|desudrive|krakenfiles|mega\.nz|drive\.google""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Ultra-compact relevance-ranked DOM serializer so EVERY local model (0.6B–4B) stays well
     * inside prefill_1024 / maxNumTokens=2048 with ZERO "Input token ids are too long" errors.
     */
    fun buildCompactDomContext(goal: String, obs: JSONObject, isOffline: Boolean): String {
        val tokens = goal.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in ACTION_STOPWORDS }
            .toSet()

        fun scoreText(text: String, href: String, tag: String, type: String, inView: Boolean): Int {
            val lTxt = text.lowercase(Locale.ROOT)
            val lHref = href.lowercase(Locale.ROOT)
            var s = if (inView) 4 else 0
            if (tag == "input" || tag == "textarea" || type == "search") s += 3
            if (tag == "button") s += 2
            if (CLEAN_DOWNLOAD_HOST_OR_EXT.containsMatchIn(lHref)) s += 5
            for (t in tokens) {
                if (lTxt.contains(t)) s += 8
                else if (lHref.contains(t)) s += 5
            }
            return s
        }

        val dlArr = obs.optJSONArray("downloadLinks") ?: JSONArray()
        val maxDls = if (isOffline) 6 else 10
        val dlLines = (0 until dlArr.length())
            .mapNotNull { dlArr.optJSONObject(it) }
            .sortedByDescending {
                scoreText(it.optString("text"), it.optString("href"), "a", "", true)
            }
            .take(maxDls)
            .map { d ->
                val shortHref = d.optString("href").removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('?').take(48)
                val lbl = d.optString("text").replace(Regex("\\s+"), " ").trim().take(36)
                "${d.optInt("id")}:dl \"$lbl\" ($shortHref)"
            }

        val elArr = obs.optJSONArray("elements") ?: JSONArray()
        val maxEls = if (isOffline) 16 else 36
        val elLines = (0 until elArr.length())
            .mapNotNull { elArr.optJSONObject(it) }
            .sortedByDescending {
                scoreText(
                    it.optString("text") + " " + it.optString("placeholder") + " " + it.optString("aria"),
                    it.optString("href"),
                    it.optString("tag"),
                    it.optString("type"),
                    it.optBoolean("inView", false)
                )
            }
            .take(maxEls)
            .map { e ->
                val id = e.optInt("id")
                val rawTag = e.optString("tag")
                val tag = when (rawTag) {
                    "button" -> "btn"
                    "input" -> if (e.optString("type").isNotBlank()) "in(${e.optString("type")})" else "in"
                    "textarea" -> "ta"
                    "select" -> "sel"
                    else -> rawTag.take(6)
                }
                val lbl = (e.optString("text").ifBlank { e.optString("placeholder") }.ifBlank { e.optString("aria") })
                    .replace(Regex("\\s+"), " ").trim().take(if (isOffline) 38 else 64)
                val href = e.optString("href")
                val hrefHint = if (href.isNotBlank() && !isOffline) {
                    " (${href.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('?').take(40)})"
                } else if (href.isNotBlank() && CLEAN_DOWNLOAD_HOST_OR_EXT.containsMatchIn(href)) {
                    " (${href.removePrefix("https://").substringBefore('/').removePrefix("www.").take(24)})"
                } else ""
                "$id:$tag \"$lbl\"$hrefHint"
            }

        val textCap = if (isOffline) 200 else 500
        val totalCap = if (isOffline) 1450 else 3400
        val sb = StringBuilder()
        sb.append("URL: ").append(obs.optString("url").take(if (isOffline) 90 else 160)).append('\n')
        sb.append("Title: ").append(obs.optString("title").take(60)).append('\n')
        if (dlLines.isNotEmpty()) {
            sb.append("DL:\n").append(dlLines.joinToString("\n")).append('\n')
        }
        if (elLines.isNotEmpty()) {
            sb.append("EL:\n").append(elLines.joinToString("\n")).append('\n')
        }
        val bodySnippet = obs.optString("text").replace(Regex("\\s+"), " ").trim().take(textCap)
        if (bodySnippet.isNotEmpty()) {
            sb.append("TXT: ").append(bodySnippet)
        }
        return sb.toString().take(totalCap)
    }

    /**
     * Deterministic 0ms fast-path action selector run BEFORE calling any LLM.
     * Eliminates slow wait times for unambiguous downloads, exact link matches, and site search inputs.
     */
    fun tryFastPathAutopilotAction(
        goal: String,
        obs: JSONObject,
        clickedIds: Set<Int>,
        typedSearch: Boolean
    ): ParsedAgentAction? {
        if (obs.optJSONObject("blocker") != null) return null
        val lowerGoal = goal.lowercase(Locale.ROOT)
        val wantsDownload = Regex("\\b(download|unduh)\\b").containsMatchIn(lowerGoal)
        val contentTokens = lowerGoal
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in ACTION_STOPWORDS && it != "episode" && it != "eps" }
        val episodeNums = Regex("(?:episode|eps|ep)\\s*(\\d+)", RegexOption.IGNORE_CASE)
            .findAll(goal).map { it.groupValues[1] }.toList()

        // 1. Clean download link fast-path
        if (wantsDownload) {
            val dlArr = obs.optJSONArray("downloadLinks") ?: JSONArray()
            for (i in 0 until dlArr.length()) {
                val d = dlArr.optJSONObject(i) ?: continue
                val id = d.optInt("id", -1)
                if (id <= 0 || id in clickedIds) continue
                val text = d.optString("text")
                val href = d.optString("href")
                if (!CLEAN_DOWNLOAD_HOST_OR_EXT.containsMatchIn(href)) continue
                val combined = "$text $href".lowercase(Locale.ROOT)
                val episodeOk = episodeNums.isEmpty() || episodeNums.any { ep ->
                    Regex("(^|[^0-9])$ep([^0-9]|$)").containsMatchIn(combined)
                }
                if (episodeOk) {
                    return ParsedAgentAction.Click("Aksi cepat unduhan", id, text.take(40))
                }
            }
        }

        val elArr = obs.optJSONArray("elements") ?: JSONArray()
        var bestLinkScore = 0.0
        var bestLinkId = -1
        var bestLinkLabel = ""
        val navDenyRe = Regex("\\b(home|beranda|login|masuk|daftar|register|privacy|privasi|terms|syarat|contact|kontak|dmca|iklan|ads)\\b", RegexOption.IGNORE_CASE)

        if (contentTokens.size >= 2) {
            for (i in 0 until elArr.length()) {
                val e = elArr.optJSONObject(i) ?: continue
                if (e.optString("tag") != "a") continue
                val id = e.optInt("id", -1)
                if (id <= 0 || id in clickedIds) continue
                val text = e.optString("text").trim()
                val href = e.optString("href")
                if (text.isEmpty() || navDenyRe.containsMatchIn(text)) continue
                val combined = "$text $href".lowercase(Locale.ROOT)
                val hits = contentTokens.count { combined.contains(it) }
                val ratio = hits.toDouble() / contentTokens.size.toDouble()
                if (ratio > bestLinkScore) {
                    bestLinkScore = ratio
                    bestLinkId = id
                    bestLinkLabel = text.take(40)
                }
            }
            if (bestLinkId > 0 && bestLinkScore >= 0.75) {
                return ParsedAgentAction.Click("Aksi cepat tautan cocok", bestLinkId, bestLinkLabel)
            }
        }

        // 3. Search box fast-path (only when no strong link matched yet and haven't typed a search)
        if (!typedSearch && bestLinkScore < 0.5 && contentTokens.isNotEmpty()) {
            for (i in 0 until elArr.length()) {
                val e = elArr.optJSONObject(i) ?: continue
                if (e.optString("tag") != "input") continue
                val id = e.optInt("id", -1)
                if (id <= 0 || id in clickedIds) continue
                val type = e.optString("type").lowercase(Locale.ROOT)
                val hint = (e.optString("placeholder") + " " + e.optString("aria")).lowercase(Locale.ROOT)
                if (type == "search" || Regex("\\b(cari|search|telusuri)\\b").containsMatchIn(hint)) {
                    val query = contentTokens.joinToString(" ")
                    if (query.isNotBlank()) {
                        return ParsedAgentAction.TypeText("Aksi cepat pencarian", id, query, submit = true)
                    }
                }
            }
        }

        return null
    }

    fun shouldExecuteImmediately(modeName: String, isClear: Boolean): Boolean = when (modeName.uppercase(Locale.ROOT)) {
        "TURBO" -> true
        "CONFIRM" -> false
        else -> isClear // AUTO
    }

    /** Strips #fragment and trailing slash and sorts query parameters so duplicate quiz URLs are caught. */
    fun normalizeQuizUrl(rawUrl: String): String {
        val noFrag = rawUrl.substringBefore('#').trim()
        val base = noFrag.substringBefore('?').trimEnd('/')
        val query = noFrag.substringAfter('?', "")
        if (query.isEmpty()) return base
        val sorted = query.split('&').filter { it.isNotBlank() }.sorted().joinToString("&")
        return "$base?$sorted"
    }

    /** Deterministic fingerprint of a page's question prompts so a quiz NEVER loops back to Question 1. */
    fun computePageFingerprint(prompts: List<String>): String {
        if (prompts.isEmpty()) return ""
        val joined = prompts.joinToString("|") { p ->
            p.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim().take(120)
        }
        val bytes = java.security.MessageDigest.getInstance("SHA-256").digest(joined.toByteArray(Charsets.UTF_8))
        return bytes.take(10).joinToString("") { "%02x".format(it) }
    }

    /**
     * Parses quiz answers JSON robustly — supports fenced JSON, Trace-Before-Answer objects,
     * and salvages individual answer objects if a long response gets truncated near the end.
     */
    fun parseQuizAnswers(raw: String): JSONArray {
        extractJsonObject(raw)?.optJSONArray("answers")?.let { return it }
        val start = raw.indexOf("\"answers\"")
        if (start >= 0) {
            val arrStart = raw.indexOf('[', start)
            if (arrStart >= 0) {
                val salvaged = JSONArray()
                var depth = 0
                var objStart = -1
                var inStr = false
                var esc = false
                for (i in arrStart until raw.length) {
                    val ch = raw[i]
                    if (esc) { esc = false; continue }
                    if (ch == '\\' && inStr) { esc = true; continue }
                    if (ch == '"') { inStr = !inStr; continue }
                    if (inStr) continue
                    if (ch == '{') {
                        if (depth == 0) objStart = i
                        depth++
                    } else if (ch == '}' && depth > 0) {
                        depth--
                        if (depth == 0 && objStart >= 0) {
                            runCatching { salvaged.put(JSONObject(raw.substring(objStart, i + 1))) }
                            objStart = -1
                        }
                    }
                }
                if (salvaged.length() > 0) return salvaged
            }
        }
        return JSONArray()
    }
}
