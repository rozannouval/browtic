package id.browtic.mobile

import id.browtic.mobile.agent.AgentActionParser
import id.browtic.mobile.agent.AgentTaskKind
import id.browtic.mobile.agent.ParsedAgentAction
import id.browtic.mobile.data.LocalLlmEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentActionParserTest {

    @Test
    fun parsesMarkdownFencedClickAction() {
        val raw = """
            ```json
            {"thought":"Klik episode 12","action":"click","id":14,"label":"Episode 12"}
            ```
        """.trimIndent()
        val act = AgentActionParser.parseAction(raw)
        assertTrue(act is ParsedAgentAction.Click)
        act as ParsedAgentAction.Click
        assertEquals(14, act.id)
        assertEquals("Episode 12", act.label)
    }

    @Test
    fun parsesTypeAndSubmitAction() {
        val act = AgentActionParser.parseAction("""{"thought":"Cari anime","action":"type","id":3,"text":"kimetsu no yaiba","submit":true}""")
        assertTrue(act is ParsedAgentAction.TypeText)
        act as ParsedAgentAction.TypeText
        assertEquals(3, act.id)
        assertEquals("kimetsu no yaiba", act.text)
        assertTrue(act.submit)
    }

    @Test
    fun parsesSpawnTabsMultitaskingAction() {
        val raw = """{"thought":"Riset paralel","action":"spawn_tabs","tabs":[{"title":"Scholar","url":"https://scholar.google.com/scholar?q=ai"},{"title":"arXiv","url":"https://arxiv.org/search/?query=ai"}]}"""
        val act = AgentActionParser.parseAction(raw)
        assertTrue(act is ParsedAgentAction.SpawnTabs)
        assertEquals(2, (act as ParsedAgentAction.SpawnTabs).tabs.size)
    }

    @Test
    fun classifiesUserPromptsAccurately() {
        val anime = AgentActionParser.classifyPrompt("download anime kimetsu no yaiba di web otakudesu episode 12", hasOpenPage = false)
        assertEquals(AgentTaskKind.AUTOPILOT, anime.kind)
        assertTrue(anime.isClear)

        val quiz = AgentActionParser.classifyPrompt("kerjakan semua soal di halaman ini", hasOpenPage = true)
        assertEquals(AgentTaskKind.SOLVE_QUIZ, quiz.kind)
        assertTrue(quiz.isClear)

        val sum = AgentActionParser.classifyPrompt("ringkas halaman ini", hasOpenPage = true)
        assertEquals(AgentTaskKind.SUMMARIZE, sum.kind)
        assertTrue(sum.isClear)

        val research = AgentActionParser.classifyPrompt("carikan saya referensi banyak jurnal tentang deep learning", hasOpenPage = false)
        assertEquals(AgentTaskKind.MULTI_RESEARCH, research.kind)
        assertTrue(research.isClear)

        val ambiguous = AgentActionParser.classifyPrompt("buka", hasOpenPage = false)
        assertEquals(AgentTaskKind.AUTOPILOT, ambiguous.kind)
        assertFalse(ambiguous.isClear)

        val chat = AgentActionParser.classifyPrompt("jelaskan perbedaan stack dan queue", hasOpenPage = false)
        assertEquals(AgentTaskKind.CHAT, chat.kind)
        assertTrue(chat.isClear)

        val silentUrl = AgentActionParser.classifyPrompt("buka youtube.com", hasOpenPage = false)
        assertEquals(AgentTaskKind.AUTOPILOT, silentUrl.kind)
    }

    @Test
    fun parsesDuckDuckGoTargetsAndPicksBestMatch() {
        val sampleHtml = """
            <div>
              <a class="result__a" href="https://duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fother">Random Guide</a>
              <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fotakudesu.cloud%2Fanime%2Fkimetsu-no-yaiba-episode-12%2F&amp;rut=abc">Kimetsu no Yaiba Episode 12 - Otakudesu</a>
              <a class="result__a" href="https://duckduckgo.com/y.js?ad_domain=spam.test">Sponsored Ad</a>
            </div>
        """.trimIndent()
        val parsed = AgentActionParser.extractDuckDuckGoTargets(sampleHtml)
        assertEquals(2, parsed.size)
        val best = AgentActionParser.pickBestSilentTarget("download anime kimetsu no yaiba di otakudesu episode 12", parsed)
        assertEquals("https://otakudesu.cloud/anime/kimetsu-no-yaiba-episode-12/", best)
    }

    @Test
    fun stripsThinkingTagsCleanly() {
        assertEquals("Jawaban akhir.", LocalLlmEngine.stripThinkingTags("<think>panjang sekali</think>\nJawaban akhir."))
        assertEquals("Mulai jawab", LocalLlmEngine.stripThinkingTags("Mulai jawab<think>belum selesai"))
    }

    @Test
    fun compactDomContextRespectsOfflineTokenBudget() {
        val els = org.json.JSONArray()
        for (i in 1..65) {
            els.put(
                org.json.JSONObject()
                    .put("id", i)
                    .put("tag", "a")
                    .put("text", "Menu navigasi sangat panjang ke-$i untuk menguji pemangkasan konteks DOM")
                    .put("href", "https://example.com/very/long/path/item/$i?ref=tracking&utm_source=abc")
                    .put("inView", i <= 20)
            )
        }
        els.put(
            org.json.JSONObject()
                .put("id", 66)
                .put("tag", "a")
                .put("text", "Kimetsu no Yaiba Episode 12 Subtitle Indonesia")
                .put("href", "https://otakudesu.cloud/episode/kny-ep-12/")
                .put("inView", false)
        )
        val obs = org.json.JSONObject()
            .put("url", "https://otakudesu.cloud/")
            .put("title", "Otakudesu Anime")
            .put("text", "A".repeat(2000))
            .put("elements", els)
            .put("downloadLinks", org.json.JSONArray())

        val offline = AgentActionParser.buildCompactDomContext("download anime kimetsu no yaiba episode 12", obs, isOffline = true)
        assertTrue("Offline compact DOM must stay <= 1450 chars, got ${offline.length}", offline.length <= 1450)
        assertTrue("Must rank matching element #66 to top even when out of viewport!", offline.contains("66:a"))
    }

    @Test
    fun fastPathSelectsDownloadLinkMatchingLinkAndSearchBox() {
        val dlObs = org.json.JSONObject()
            .put("downloadLinks", org.json.JSONArray().put(
                org.json.JSONObject().put("id", 7).put("text", "Download 720p Episode 12").put("href", "https://pixeldrain.com/u/abc123")
            ))
            .put("elements", org.json.JSONArray())
        val dlAct = AgentActionParser.tryFastPathAutopilotAction("download kimetsu episode 12", dlObs, emptySet(), false)
        assertTrue(dlAct is ParsedAgentAction.Click && dlAct.id == 7)

        // Never repeat already clicked ID!
        assertEquals(null, AgentActionParser.tryFastPathAutopilotAction("download kimetsu episode 12", dlObs, setOf(7), false))

        val linkObs = org.json.JSONObject()
            .put("downloadLinks", org.json.JSONArray())
            .put("elements", org.json.JSONArray().put(
                org.json.JSONObject().put("id", 11).put("tag", "a").put("text", "Kimetsu no Yaiba Episode 12").put("href", "https://otakudesu.cloud/kny-12")
            ))
        val linkAct = AgentActionParser.tryFastPathAutopilotAction("download anime kimetsu no yaiba episode 12", linkObs, emptySet(), false)
        assertTrue(linkAct is ParsedAgentAction.Click && linkAct.id == 11)

        val searchObs = org.json.JSONObject()
            .put("downloadLinks", org.json.JSONArray())
            .put("elements", org.json.JSONArray().put(
                org.json.JSONObject().put("id", 3).put("tag", "input").put("type", "search").put("placeholder", "Cari anime…")
            ))
        val searchAct = AgentActionParser.tryFastPathAutopilotAction("download anime naruto shippuden", searchObs, emptySet(), false)
        assertTrue(searchAct is ParsedAgentAction.TypeText && searchAct.id == 3 && searchAct.submit)
    }

    @Test
    fun honorsAutopilotModeRules() {
        assertTrue(AgentActionParser.shouldExecuteImmediately("TURBO", isClear = false))
        assertFalse(AgentActionParser.shouldExecuteImmediately("CONFIRM", isClear = true))
        assertTrue(AgentActionParser.shouldExecuteImmediately("AUTO", isClear = true))
        assertFalse(AgentActionParser.shouldExecuteImmediately("AUTO", isClear = false))
        assertNotNull(AgentActionParser.parseAction("""{"action":"done","summary":"Selesai"}"""))
    }

    @Test
    fun normalizesUrlsAndComputesStableFingerprints() {
        assertEquals(
            AgentActionParser.normalizeQuizUrl("https://quiz.example.com/start/?b=2&a=1#top"),
            AgentActionParser.normalizeQuizUrl("https://quiz.example.com/start?a=1&b=2#bottom")
        )
        val fp1 = AgentActionParser.computePageFingerprint(listOf("1. What is  2+2?", "2. Print('hi')"))
        val fp2 = AgentActionParser.computePageFingerprint(listOf("1. what is 2+2?", "2. print('hi')"))
        assertEquals(fp1, fp2)
        assertTrue(fp1.isNotEmpty())
    }

    @Test
    fun parsesTraceBeforeAnswerAndSalvagesTruncatedQuizJson() {
        val fenced = """
            ```json
            {"answers":[{"id":1,"trace":"f(4)=4*3*2*1=24 -> opsi 2","choices":[2],"text":"","skip":false}]}
            ```
        """.trimIndent()
        val parsed = AgentActionParser.parseQuizAnswers(fenced)
        assertEquals(1, parsed.length())
        assertEquals(2, parsed.getJSONObject(0).getJSONArray("choices").getInt(0))

        val truncated = """{"answers":[{"id":1,"trace":"x=\"ok\"","choices":[3],"text":""},{"id":2,"trace":"cut off mid"""
        val salvaged = AgentActionParser.parseQuizAnswers(truncated)
        assertEquals(1, salvaged.length())
        assertEquals(3, salvaged.getJSONObject(0).getJSONArray("choices").getInt(0))
    }
}
