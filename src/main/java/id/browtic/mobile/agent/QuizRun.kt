package id.browtic.mobile.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class QuizOptions(
    val allPages: Boolean = false,
    val limit: Int? = null,
    val write: Boolean = true
) {
    init { require(limit == null || limit > 0) }
}

internal fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

/** Single source of truth: delegates validation to Rust `validate_quiz_answers`. */
internal fun validatedAnswers(batch: List<JSONObject>, answers: JSONArray): List<JSONObject> =
    CoreBridge.validateQuizAnswers(batch, answers = answers).valid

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
    private var totalDetected = 0
    private var skippedManual = 0
    private var targeted = 0
    private var verified = 0
    private var failed = 0
    private var needsReview = 0
    private val failureReasons = mutableListOf<String>()
    private val notes = mutableListOf<String>()
    private val seen = mutableSetOf<List<List<String>>>()
    private val skipped = mutableSetOf<Int>()
    private var lastReason: String = ""

    private val effectiveWrite get() = write && options.write
    private val action get() = if (effectiveWrite) "terisi" else "saran"

    val verifiedCount: Int get() = verified
    val targetCount: Int get() = targeted

    fun summary() = "$verified/$targeted $action · ${targeted - verified} perlu tinjauan"
    fun report() = notes.joinToString("\n")

    fun completionReport(): TaskCompletionReport {
        val unanswered = (targeted - verified).coerceAtLeast(0)
        val status = when {
            targeted == 0 && totalDetected == 0 -> TaskStatus.FAILED
            targeted == 0 -> TaskStatus.COMPLETED
            verified >= targeted -> TaskStatus.COMPLETED
            verified > 0 -> TaskStatus.PARTIAL
            else -> TaskStatus.FAILED
        }
        return TaskCompletionReport(
            status = status,
            totalDetected = totalDetected,
            totalTarget = targeted,
            verifiedFilled = verified,
            skippedManual = skippedManual,
            unanswered = unanswered,
            failed = failed,
            needsReview = needsReview.coerceAtLeast(unanswered),
            failureReasons = failureReasons.distinct().take(10),
            note = lastReason
        )
    }

    private suspend fun request(batch: List<JSONObject>): List<JSONObject> {
        val raw = try {
            solve(batch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: QuizReview) {
            val id = batch.first().getInt("id")
            skipped.add(id)
            needsReview++
            failureReasons.add(e.reason)
            notes.add("#$id · ${e.reason}")
            return emptyList()
        } catch (_: Exception) {
            if (batch.size == 1) {
                failed++
                failureReasons.add("model tidak merespons")
                notes.add("#${batch.first().getInt("id")} · model tidak merespons")
            }
            return emptyList()
        }
        val check = CoreBridge.validateQuizAnswers(batch, answers = raw)
        skipped.addAll(check.skippedIds)
        for ((id, reason) in check.rejectedReasons) {
            if (batch.size == 1) {
                notes.add("#$id · ditolak ($reason)")
                failureReasons.add(reason)
            }
        }
        return check.valid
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

    suspend fun execute(): String = QuizPlanner(options.limit, local).use { planner ->
        try {
            val reason = execute(planner)
            lastReason = reason
            reason
        } finally {
            targeted = planner.targeted
            verified = planner.verified
        }
    }

    private suspend fun execute(planner: QuizPlanner): String {
        for (page in 1..maxPages) {
            progress("Memindai halaman $page", page)
            val doc = awaitPage() ?: return "Soal tidak terbaca atau halaman berulang."
            if (doc.has("blocker")) return "Selesaikan langkah manual di situs sebelum melanjutkan."
            val qs = questions(doc)
            totalDetected += qs.size
            skippedManual += qs.count { it.optBoolean("answered") }
            val key = pageKey(qs)
            seen.add(key)
            skipped.clear()
            val batches = planner.plan(page, qs)
            targeted = planner.targeted
            val pending = batches.flatten().map { it.getInt("id") }.toMutableSet()
            val pageAnswers = mutableListOf<JSONObject>()
            notes.add("Halaman $page · target ${pending.joinToString().ifEmpty { "kosong" }}")
            for (batch in batches) {
                progress("Halaman $page · $verified $action · soal ${batch.first().getInt("id")}", page)
                if (pageKey(questions(scan())) != key) return "Halaman berubah. Periksa target."
                val answers = request(batch).toMutableList()
                for (q in batch) {
                    val id = q.getInt("id")
                    if (answers.none { it.getInt("id") == id } && planner.retry(id, id in skipped)) {
                        answers.addAll(request(listOf(q)))
                    }
                }
                if (answers.isEmpty()) continue
                if (!effectiveWrite) {
                    for (a in answers) {
                        notes.add("#${a.getInt("id")} · ${a.opt("text") ?: a.opt("choices")}")
                        val id = a.getInt("id")
                        if (planner.verify(id)) pending.remove(id)
                        verified = planner.verified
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
                val written = pageAnswers.map { it.getInt("id") }.toSet()
                for (i in 0 until ids.length()) {
                    val id = ids.getInt(i)
                    if (id in written && planner.verify(id)) pending.remove(id)
                }
                verified = planner.verified
            }
            if (pending.isNotEmpty()) {
                needsReview += pending.size
                notes.add("Periksa halaman $page · soal ${pending.joinToString()}")
            }
            if (planner.full) return "Batas $targeted soal tercapai."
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
