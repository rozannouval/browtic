package id.browtic.mobile

import id.browtic.mobile.agent.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NavigationRunTest {
    private val old = "otakudesu.cloud"
    private val new = "otakudesu.host"

    @Test fun userDomainWinsWithOrWithoutProtocol() {
        for (text in listOf("buka $new bukan $old", "ganti dari $old ke $new", "coba https://$new", "$new")) {
            assertEquals(text, "https://$new", Domains.replacement(text, old))
        }
        assertNull(Domains.preferred("jangan buka $old"))
        assertEquals("cari video di $new", Domains.replaceGoal("cari video di $old", new))
        assertEquals(AgentTaskKind.AUTOPILOT, AgentActionParser.routePrompt("buka $new", true, true).kind)
    }

    @Test fun refusesCredentialsInternalTargetsAndUnsafeSchemes() {
        for (text in listOf("https://user@site.org", "javascript:site.org", "http://site.org", "bank.local", "192.168.1.1", "a@site.org")) {
            assertNull(text, Domains.preferred(text))
        }
    }

    @Test fun failedHostDoesNotComeBackThroughSeoOrAnotherPath() {
        NavigationRun().use { run ->
            assertEquals(NavigationRun.ALTERNATE, run.failure(old, LoadProblem.UNREACHABLE))
            val results = listOf("https://www.$old/path", "https://$new.phishing.org", "https://$new/unsafe?secret=1")
            assertEquals("https://$new", run.alternative(old, results))
            assertFalse(run.allows("https://www.$old/other?q=5"))
            assertNull(run.alternative(old, results))
            val revision = run.revision
            run.correct("https://$new", old)
            assertTrue(revision != run.revision)
            assertFalse(run.allows("https://$old/"))
            assertTrue(run.allows("https://$new/a"))
            assertFalse(run.allows("https://otakudesu.net"))
        }
    }

    @Test fun loadClassificationAndBudget() {
        NavigationRun().use { run ->
            assertEquals(LoadProblem.MISSING, LoadProblem.http(404, "/missing"))
            assertEquals(NavigationRun.ROOT, run.failure(old, LoadProblem.MISSING))
            assertEquals(NavigationRun.PAUSE, run.failure(old, LoadProblem.MISSING))
            for (status in listOf(401, 403, 429, 511)) {
                assertEquals(NavigationRun.PAUSE, run.failure(old, LoadProblem.http(status, "/")!!))
            }
            assertNull(LoadProblem.http(200, "/test"))
            assertEquals(LoadProblem.UNREACHABLE, LoadProblem.http(503, "/episode"))
            assertEquals(LoadProblem.UNREACHABLE, LoadProblem.http(410, "/"))
            assertTrue(run.allows("https://$old"))
        }
    }

    @Test fun alternatingLinkAndActionCannotEvadeLimit() {
        val url = "https://example.org/page"
        val obs = JSONObject().put("elements", JSONArray().put(JSONObject().put("id", 4).put("href", url)))
        val click = NavigationSignature.of(ParsedAgentAction.Click("", 4), obs, url)
        val nav = NavigationSignature.of(ParsedAgentAction.Navigate("", "$url#fragment"), obs, url)
        assertEquals(click, nav)
        NavigationRun().use { run ->
            assertTrue(run.checkpoint(click))
            assertTrue(run.checkpoint("back"))
            assertTrue(run.checkpoint(nav))
            assertFalse(run.checkpoint(click))
            run.correct("https://example.net", "example.org")
            assertTrue(run.checkpoint(nav))
            assertFalse(run.allows(url))
        }
    }

    @Test fun quarantineIsIsolatedByTask() {
        NavigationRun().use { first ->
            NavigationRun().use { second ->
                first.failure(old, LoadProblem.UNREACHABLE)
                assertTrue(second.allows("https://$old"))
                assertFalse(first.allows("https://$old"))
            }
        }
    }
}
