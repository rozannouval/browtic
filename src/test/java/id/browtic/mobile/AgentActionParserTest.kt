package id.browtic.mobile

import id.browtic.mobile.agent.AgentActionParser
import id.browtic.mobile.agent.AgentTaskKind
import id.browtic.mobile.agent.ParsedAgentAction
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
    }

    @Test
    fun honorsAutopilotModeRules() {
        assertTrue(AgentActionParser.shouldExecuteImmediately("TURBO", isClear = false))
        assertFalse(AgentActionParser.shouldExecuteImmediately("CONFIRM", isClear = true))
        assertTrue(AgentActionParser.shouldExecuteImmediately("AUTO", isClear = true))
        assertFalse(AgentActionParser.shouldExecuteImmediately("AUTO", isClear = false))
        assertNotNull(AgentActionParser.parseAction("""{"action":"done","summary":"Selesai"}"""))
    }
}
