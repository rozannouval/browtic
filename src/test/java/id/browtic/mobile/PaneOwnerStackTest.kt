package id.browtic.mobile

import id.browtic.mobile.ui.flutter.PaneOwnerStack
import id.browtic.mobile.ui.flutter.initFlutterAndFindBundle
import org.junit.Assert.*
import org.junit.Test

class PaneOwnerStackTest {
    @Test fun flutterLoaderInitializesBeforeFindingBundlePath() {
        val calls = mutableListOf<String>()
        val bundle = initFlutterAndFindBundle(
            isInitialized = { false },
            startInit = { calls.add("start") },
            finishInit = { calls.add("finish") },
            ensureGroup = { calls.add("group") },
            findBundle = { calls.add("bundle"); "flutter_assets" }
        )
        assertEquals("flutter_assets", bundle)
        assertEquals(listOf("start", "finish", "group", "bundle"), calls)

        val warmCalls = mutableListOf<String>()
        initFlutterAndFindBundle(
            isInitialized = { true },
            startInit = { warmCalls.add("start") },
            finishInit = { warmCalls.add("finish") },
            ensureGroup = { warmCalls.add("group") },
            findBundle = { warmCalls.add("bundle"); "flutter_assets" }
        )
        assertEquals(listOf("group", "bundle"), warmCalls)
    }

    @Test fun overlayHandoffRestoresHomeWithoutBlankScreen() {
        val stack = PaneOwnerStack<String>()
        val (prev1, top1) = stack.push("home")
        assertNull(prev1)
        assertEquals("home", top1)
        assertEquals("home", stack.top)

        val (prev2, top2) = stack.push("overlay")
        assertEquals("home", prev2)
        assertEquals("overlay", top2)
        assertEquals("overlay", stack.top)

        // Background Home update checks owners.top === home -> false, cannot steal surface.
        assertNotEquals("home", stack.top)

        val (wasTop, nextTop) = stack.remove("overlay")
        assertTrue(wasTop)
        assertEquals("home", nextTop)
        assertEquals("home", stack.top)
    }

    @Test fun nestedOverlaysUnwindInOrderAndClearDrainsAll() {
        val stack = PaneOwnerStack<String>()
        stack.push("home")
        stack.push("history")
        stack.push("clear")
        assertEquals("clear", stack.top)

        assertEquals(Pair(true, "history"), stack.remove("clear"))
        assertEquals(Pair(true, "home"), stack.remove("history"))
        assertEquals(Pair(true, null), stack.remove("home"))

        stack.push("home")
        stack.push("settings")
        // Removing non-top owner reports wasTop=false and keeps foreground top unchanged.
        assertEquals(Pair(false, "settings"), stack.remove("home"))
        assertEquals(listOf("settings"), stack.clear())
        assertNull(stack.top)
    }
}
