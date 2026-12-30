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

        val hasActionVerb = Regex("\\b(buka|cari|carikan|download|unduh|nonton|putar|klik|pilih|masuk|ambil|kunjungi|cek|lihat|tampilkan|temukan|open|search|find|go to|navigate)\\b")
            .containsMatchIn(lower)
        val isClearAutopilot = !sensitiveAction && hasActionVerb && trimmed.split(Regex("\\s+")).size >= 3

        return PromptClassification(
            kind = AgentTaskKind.AUTOPILOT,
            isClear = isClearAutopilot,
            explanation = if (isClearAutopilot) {
                "Mengendalikan browser secara langsung langkah demi langkah untuk menjalankan perintah Anda."
            } else {
                "Perintah terlihat singkat atau berisiko. Konfirmasi sebelum agen mulai mengendalikan layar."
            }
        )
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
