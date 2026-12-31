package id.browtic.mobile.agent

import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

/** Owns a Rust reservation ledger for exactly one QuizRun. All payloads stay on the JVM. */
internal class QuizPlanner(limit: Int?, local: Boolean) : AutoCloseable {
    private companion object {
        val sequence = AtomicLong()
        const val OPEN = 0
        const val BEGIN = 1
        const val RESERVE = 2
        const val RETRY = 3
        const val VERIFY = 4
        const val TARGETS = 5
        const val VERIFIED = 6
        const val FULL = 7
        const val CLOSE = 9
    }

    private val handle = sequence.incrementAndGet()

    private fun call(operation: Int, id: Int = 0, flags: Int = 0) =
        NativePolicy.quiz(handle, operation, id, flags).also {
            check(it >= 0) { "Perencanaan soal ditolak untuk operasi $operation" }
        }

    init { call(OPEN, limit ?: Int.MAX_VALUE, if (local) 1 else 0) }

    val targeted get() = call(TARGETS)
    val verified get() = call(VERIFIED)
    val full get() = call(FULL) == 1

    fun plan(page: Int, items: List<JSONObject>): List<List<JSONObject>> {
        call(BEGIN, page)
        val groups = mutableListOf<MutableList<JSONObject>>()
        for (item in items) {
            val flags = (if (item.optBoolean("answered")) 1 else 0) or
                (if (item.optBoolean("hasMedia")) 2 else 0) or
                (if (item.optBoolean("hasCode")) 4 else 0)
            val batch = call(RESERVE, item.getInt("id"), flags)
            if (batch == 0) continue
            if (batch > groups.size) groups.add(mutableListOf())
            groups[batch - 1].add(item)
        }
        return groups
    }

    fun retry(id: Int, skipped: Boolean) = call(RETRY, id, if (skipped) 1 else 0) == 1
    fun verify(id: Int) = call(VERIFY, id) == 1
    override fun close() { call(CLOSE) }
}
