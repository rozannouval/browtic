package id.browtic.mobile.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class QuizOptions(val allPages: Boolean = false, val limit: Int? = null) {
    init { require(limit == null || limit > 0) }
}

internal fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

internal fun validatedAnswers(batch: List<JSONObject>, answers: JSONArray): List<JSONObject> {
    val byId = answers.objects().groupBy { it.opt("id") as? Int }
    return batch.mapNotNull { q ->
        val id = q.getInt("id")
        val a = byId[id]?.singleOrNull() ?: return@mapNotNull null
        if (a.has("skip") && a.opt("skip") != false) return@mapNotNull null
        val result = JSONObject().put("id", id)
        if (q.getString("type") == "text") {
            val text = (a.opt("text") as? String)?.trim().orEmpty()
            if (text.isEmpty() || (a.optJSONArray("choices")?.length() ?: 0) > 0) null
            else result.put("text", text)
        } else {
            val picks = a.optJSONArray("choices") ?: return@mapNotNull null
            val count = q.getJSONArray("options").length()
            val multi = q.getString("type") in setOf("multi", "custom_multi")
            val indices = (0 until picks.length()).map { picks.opt(it) as? Int }
            if (indices.isEmpty() || (!multi && indices.size != 1) ||
                indices.distinct().size != indices.size || indices.any { it == null || it !in 1..count }
            ) null else result.put("choices", picks)
        }
    }
}

// Page identity deliberately ignores filled values and URL fragments. SPA pages can reuse URLs and IDs.
internal fun pageKey(qs: List<JSONObject>) = qs.map { q ->
    listOf("id", "question", "type", "options", "media").map { q.optString(it) }
}

internal class QuizReview(val reason: String) : Exception()

internal class QuizRun(
    private val options: QuizOptions,
    private val maxPages: Int,
    private val write: Boolean,
    private val local: Boolean,
    private val dom: suspend (String, JSONObject) -> JSONObject?,
    private val solve: suspend (List<JSONObject>) -> JSONArray,
    private val progress: (String, Int) -> Unit
) {
    private var targeted = 0
    private var verified = 0
    private val notes = mutableListOf<String>()
    private val seen = mutableSetOf<List<List<String>>>()
    private val remaining get() = (options.limit ?: Int.MAX_VALUE) - targeted
    private val action get() = if (write) "terisi" else "saran"
    fun summary() = "$verified/$targeted $action · ${targeted - verified} perlu tinjauan"
    fun report() = notes.joinToString("\n")

    private val skipped = mutableSetOf<Int>()

    private suspend fun request(batch: List<JSONObject>): List<JSONObject> {
        val raw = try {
            solve(batch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: QuizReview) {
            val id = batch.first().getInt("id")
            skipped.add(id)
            notes.add("#$id · ${e.reason}")
            return emptyList()
        } catch (_: Exception) {
            if (batch.size == 1) notes.add("#${batch.first().getInt("id")} · model tidak merespons")
            return emptyList()
        }
        for (answer in raw.objects()) {
            val id = answer.optInt("id")
            if (answer.optBoolean("skip") && batch.any { it.getInt("id") == id }) skipped.add(id)
        }
        return validatedAnswers(batch, raw)
    }

    private suspend fun scan() = dom("scan_questions", JSONObject())
    private fun questions(doc: JSONObject?) = doc?.optJSONArray("qs")?.objects().orEmpty()

    private suspend fun awaitPage(): JSONObject? {
        for (attempt in 0..19) {
            val doc = scan()
            val qs = questions(doc)
            if (doc?.has("blocker") == true || (qs.isNotEmpty() && pageKey(qs) !in seen)) return doc
            delay(150)
        }
        return null
    }

    private fun batches(qs: List<JSONObject>): List<List<JSONObject>> {
        val result = mutableListOf<List<JSONObject>>()
        var pending = mutableListOf<JSONObject>()
        fun flush() {
            if (pending.isNotEmpty()) result.add(pending)
            pending = mutableListOf()
        }
        for (q in qs) {
            val single = local || q.optBoolean("hasMedia") || q.optBoolean("hasCode")
            if (single || pending.size == 5) flush()
            pending.add(q)
            if (single) flush()
        }
        flush()
        return result
    }

    suspend fun execute(): String {
        for (page in 1..maxPages) {
            progress("Memindai halaman $page", page)
            val doc = awaitPage() ?: return "Soal tidak terbaca atau halaman berulang."
            if (doc.has("blocker")) return "Selesaikan langkah manual di situs sebelum melanjutkan."
            val qs = questions(doc)
            val key = pageKey(qs)
            seen.add(key)
            skipped.clear()
            val targets = qs.filterNot { it.optBoolean("answered") }.take(remaining)
            // Reserve before inference. A failed item must never cause N+1 to be touched.
            targeted += targets.size
            val pending = targets.map { it.getInt("id") }.toMutableSet()
            val pageAnswers = mutableListOf<JSONObject>()
            notes.add("Halaman $page · target ${pending.joinToString().ifEmpty { "kosong" }}")
            for (batch in batches(targets)) {
                progress("Halaman $page · $verified $action · soal ${batch.first().getInt("id")}", page)
                if (pageKey(questions(scan())) != key) return "Halaman berubah. Periksa target."
                val answers = request(batch).toMutableList()
                for (q in batch) {
                    if (q.getInt("id") !in skipped && answers.none { it.getInt("id") == q.getInt("id") } && !q.optBoolean("hasMedia")) {
                        answers.addAll(request(listOf(q)))
                    }
                }
                if (answers.isEmpty()) continue
                if (!write) {
                    for (a in answers) {
                        notes.add("#${a.getInt("id")} · ${a.opt("text") ?: a.opt("choices")}")
                        pending.remove(a.getInt("id"))
                        verified++
                    }
                    continue
                }
                if (pageKey(questions(scan())) != key) return "Halaman berubah. Pengisian dihentikan."
                val payload = JSONObject().put("answers", JSONArray(answers))
                val wrote = dom("fill_questions", payload)?.optJSONArray("verified") ?: JSONArray()
                val accepted = (0 until wrote.length()).map { wrote.getInt(it) }
                pageAnswers.addAll(answers.filter { it.getInt("id") in accepted })
            }
            if (pageAnswers.isNotEmpty()) {
                delay(180)
                if (pageKey(questions(scan())) != key) return "Isi halaman berubah sebelum verifikasi."
                val ids = dom("verify_questions", JSONObject().put("answers", JSONArray(pageAnswers)))
                    ?.optJSONArray("verified") ?: JSONArray()
                for (i in 0 until ids.length()) if (pending.remove(ids.getInt(i))) verified++
            }
            if (pending.isNotEmpty()) notes.add("Periksa halaman $page · soal ${pending.joinToString()}")
            if (remaining == 0) return "Batas $targeted soal tercapai."
            if (!options.allPages) return "Hanya halaman ini."
            val latest = scan()
            if (pageKey(questions(latest)) != key) return "Halaman berubah."
            if (latest?.optBoolean("hasNextButton") != true) return "Tidak ada tombol lanjut yang aman."
            if (page == maxPages) return "Batas halaman tercapai."
            if (dom("click_next", JSONObject())?.optBoolean("ok") != true) return "Lanjutkan secara manual."
        }
        return "Batas halaman tercapai."
    }
}
