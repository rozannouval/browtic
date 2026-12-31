package id.browtic.mobile

import id.browtic.mobile.agent.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class QuizRunTest {
    private fun question(id: Int, answered: Boolean = false) = JSONObject()
        .put("id", id).put("answered", answered).put("type", "radio")
        .put("question", "Soal $id").put("options", JSONArray(listOf("A", "B")))

    private fun answer(id: Int) = JSONObject().put("id", id).put("choices", JSONArray().put(2))

    @Test fun rejectsBadLimits() {
        for (n in listOf(0, -1)) assertThrows(IllegalArgumentException::class.java) { QuizOptions(limit = n) }
    }

    @Test fun rejectsDuplicatesUnknownIdsAndInvalidChoices() {
        val qs = (1..5).map { question(it) }
        val raw = JSONArray().put(answer(1)).put(answer(1)).put(answer(2).put("choices", JSONArray().put(3)))
            .put(answer(3).put("choices", JSONArray(listOf(2, 1)))).put(answer(4).put("skip", true))
            .put(answer(5)).put(answer(6))
        assertEquals(listOf(5), validatedAnswers(qs, raw).map { it.getInt("id") })
    }

    @Test fun pageKeyIgnoresManualValuesButDetectsChoiceChanges() {
        val q = question(1)
        val original = pageKey(listOf(q))
        assertEquals(original, pageKey(listOf(q.put("answered", true))))
        assertNotEquals(original, pageKey(listOf(q.put("options", JSONArray(listOf("B", "A"))))))
    }

    private class Fixture {
        var page = 0
        val writes = mutableListOf<Int>()
        val asked = mutableListOf<Int>()
        val pages = listOf((1..5).toList(), (6..9).toList())
    }

    private fun exercise(options: QuizOptions, manual: Set<Int> = setOf(1, 3), local: Boolean = false): Pair<Fixture, QuizRun> {
        val fixture = Fixture()
        val run = QuizRun(options, 5, true, local, { action, payload ->
            val ids = payload.optJSONArray("answers")?.objects()?.map { it.getInt("id") }.orEmpty()
            with(fixture) {
                when (action) {
                    "scan_questions" -> JSONObject().put("qs", JSONArray(pages[page].map { question(it, it in manual || it in writes) }))
                        .put("hasNextButton", page == 0)
                    "click_next" -> { page++; JSONObject().put("ok", true) }
                    "fill_questions" -> { writes.addAll(ids); JSONObject().put("verified", JSONArray(ids)) }
                    "verify_questions" -> JSONObject().put("verified", JSONArray(ids - 4))
                    else -> error(action)
                }
            }
        }, { batch ->
            if (local) assertEquals(1, batch.size)
            val ids = batch.map { it.getInt("id") }
            fixture.asked.addAll(ids)
            JSONArray(ids.filter { it != 5 || batch.size == 1 }.map { answer(it) })
        }, { _, _ -> })
        runBlocking { run.execute() }
        return fixture to run
    }

    @Test fun missingItemRetriedAloneAndRejectedWriteDoesNotExtendLimit() {
        val (fixture, run) = exercise(QuizOptions(true, 5))
        assertEquals(listOf(2, 4, 5, 5, 6, 7), fixture.asked)
        assertEquals(listOf(2, 4, 5, 6, 7), fixture.writes)
        assertTrue(run.summary().startsWith("4/5"))
        assertTrue(run.report().contains("Periksa halaman 1 · soal 4"))
    }

    @Test fun currentPageDoesNotAdvanceAndLocalRunsOneAtATime() {
        val (fixture, _) = exercise(QuizOptions(), local = true)
        assertEquals(listOf(2, 4, 5), fixture.writes)
        assertEquals(0, fixture.page)
    }

    @Test fun limitStopsBeforeNextPage() {
        val (fixture, _) = exercise(QuizOptions(true, 2))
        assertEquals(listOf(2, 4), fixture.writes)
        assertEquals(0, fixture.page)
    }

    @Test fun allAlreadyAnsweredDoesNoWork() {
        val (fixture, _) = exercise(QuizOptions(), (1..5).toSet())
        assertTrue(fixture.asked.isEmpty() && fixture.writes.isEmpty())
    }

    @Test fun unlimitedVisitsBothPages() {
        val (fixture, _) = exercise(QuizOptions(true))
        assertEquals(listOf(2, 4, 5, 6, 7, 8, 9), fixture.writes)
    }

    @Test fun turboKeepsAmbiguousRequestsInNavigation() {
        val text = "halo"
        assertEquals(AgentTaskKind.CHAT, AgentActionParser.routePrompt(text, false, false).kind)
        assertEquals(AgentTaskKind.AUTOPILOT, AgentActionParser.routePrompt(text, false, true).kind)
        assertEquals("https://example.org/a", AgentActionParser.directAddress("buka example.org/a"))
        assertNull(AgentActionParser.directAddress("cari dokumen di example.org"))
        assertNull(AgentActionParser.directAddress("javascript:alert(1)"))
    }
}
