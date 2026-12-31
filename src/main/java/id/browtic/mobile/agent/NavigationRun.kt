package id.browtic.mobile.agent

import java.net.URI
import java.util.concurrent.atomic.AtomicLong

internal object NativePolicy {
    init { System.loadLibrary("browtic_core") }
    external fun quiz(handle: Long, op: Int, id: Int, flags: Int): Int
    external fun event(run: Long, op: Int, id: Int, value: Int): Int
    external fun dispatch(cmd: ByteArray, payload: ByteArray): ByteArray
}

internal enum class LoadProblem(val code: Int, val label: String) {
    UNREACHABLE(1, "Situs tidak merespons"),
    MISSING(2, "Halaman tidak ditemukan"),
    MANUAL(3, "Akses perlu diperiksa"),
    OFFLINE(4, "Periksa koneksi internet"),
    TLS(5, "Masalah sertifikat keamanan (TLS)"),
    EMPTY(6, "Halaman kosong");

    companion object {
        fun http(status: Int, path: String) = when {
            status == 404 || status == 410 -> if (path.isBlank() || path == "/") UNREACHABLE else MISSING
            status in 500..599 && status != 511 -> UNREACHABLE
            status >= 400 -> MANUAL
            else -> null
        }
    }
}

internal object Domains {
    private val address = Regex("""(?i)(?<![\w@./:-])(?:https://)?(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}(?![\w@:-])(?:/[^\s]*)?""")
    private val negation = Regex("""(?i)\b(bukan|jangan|hindari|selain|not|avoid|dari|gagal di)(?:\s+(?:pakai|ke|domain|situs|buka|yang))*\s*$""")
    private val deniedSuffix = setOf("local", "localhost", "internal", "lan", "onion", "home", "invalid")
    fun host(url: String): String? = runCatching {
        val uri = URI(url)
        if (uri.userInfo != null || !(uri.scheme.equals("https", true) || uri.scheme.equals("http", true))) null
        else uri.host?.lowercase()?.trimEnd('.')?.removePrefix("www.")
    }.getOrNull()

    fun publicRoot(host: String): Boolean = host.contains('.') && host.substringAfterLast('.') !in deniedSuffix &&
        host.substringAfterLast('.').all { it.isLetter() } && !host.contains("xn--")

    fun candidates(text: String): List<String> = address.findAll(text).mapNotNull { m ->
        val prefix = text.substring(0, m.range.first).trimEnd(' ', ',', ':')
        if (negation.containsMatchIn(prefix)) return@mapNotNull null
        val raw = m.value.trimEnd('.', ',', ';', ')', '!', '?')
        val url = if (raw.startsWith("https://", true)) raw else "https://$raw"
        url.takeIf { host(it)?.let(::publicRoot) == true }
    }.distinct().toList()

    fun changeRequested(text: String) = Regex("""(?i)\b(ganti|ubah|pindah|pakai|gunakan|coba|instead|switch|bukan)\b""").containsMatchIn(text)
    fun preferred(text: String): String? {
        val urls = candidates(text)
        return if (changeRequested(text)) urls.lastOrNull() else urls.firstOrNull()
    }
    fun replacement(text: String, current: String?): String? {
        val url = preferred(text) ?: return null
        return url.takeIf { host(it) != current || changeRequested(text) || AgentActionParser.directAddress(text) != null }
    }
    fun brand(host: String): String? {
        val parts = host.split('.')
        if (parts.size != 2 || parts.first().length < 4 || !publicRoot(host)) return null
        return parts.first()
    }

    fun compatible(origin: String, other: String) = origin != other && brand(origin)?.let { it == brand(other) } == true
    fun replaceGoal(goal: String, host: String) = address.replace(goal) { match ->
        val old = Domains.host(if (match.value.contains("://")) match.value else "https://${match.value}")
        if (old != null && compatible(old, host)) host else match.value
    }
}

internal class NavigationRun : AutoCloseable {
    private val handle = next.incrementAndGet()
    private val ids = mutableMapOf<String, Int>()
    private fun id(s: String) = ids.getOrPut(s) { ids.size + 1 }
    private fun event(op: Int, key: String = "", value: Int = 0) = NativePolicy.event(handle, op, id(key), value)
    init { check(event(0) == 1) }

    var preferredHost: String? = null
        private set
    var revision = 0
        private set
    private val blocked = linkedSetOf<String>()
    fun hint() = buildString {
        preferredHost?.let { append("Gunakan $it. ") }
        if (blocked.isNotEmpty()) append("Jangan buka lagi ${blocked.joinToString()}.")
    }
    fun revise() { revision++; resume() }
    fun correct(url: String, previous: String?) {
        val host = Domains.host(url) ?: return
        if (previous != null && previous != host) blocked.add(previous)
        blocked.remove(host)
        preferredHost = host
        revision++
        event(4, host, previous?.let(::id) ?: 0)
    }
    fun allows(url: String): Boolean {
        val host = Domains.host(url) ?: return false
        if (preferredHost?.let { Domains.compatible(it, host) } == true) return false
        return event(3, host) == 1
    }
    fun failure(host: String, problem: LoadProblem): Int {
        if (problem == LoadProblem.UNREACHABLE) blocked.add(host)
        return event(2, host, problem.code)
    }
    fun alternative(from: String, links: List<String>): String? {
        for (url in links) {
            val host = Domains.host(url) ?: continue
            if (!url.startsWith("https://") || !Domains.compatible(from, host)) continue
            if (event(5, host) == 1) return "https://$host"
        }
        return null
    }
    fun checkpoint(signature: String) = event(1, "action:$signature") == 1
    fun rejectAgain() = event(6) == PAUSE
    fun accepted() { event(7) }
    fun resume() { event(8) }
    override fun close() { event(9) }
    companion object {
        private val next = AtomicLong()
        const val PAUSE = 2
        const val ALTERNATE = 3
        const val ROOT = 4
    }
}

internal object NavigationSignature {
    fun of(action: ParsedAgentAction, obs: org.json.JSONObject, url: String): String {
        fun key(value: String) = value.substringBefore('#').trimEnd('/')
        val route = key(url)
        return when (action) {
            is ParsedAgentAction.Navigate -> "nav:${key(action.url)}"
            is ParsedAgentAction.Click -> {
                val element = obs.optJSONArray("elements")?.objects()?.find { it.optInt("id") == action.id }
                val href = element?.optString("href").orEmpty()
                if (href.isNotEmpty()) "nav:${key(href)}"
                else "$route:click:${element?.optString("text")?.ifBlank { null } ?: action.id}"
            }
            is ParsedAgentAction.TypeText -> "$route:type:${action.id}:${action.text}"
            is ParsedAgentAction.Scroll -> "$route:scroll:${action.direction}:${obs.optInt("scrollY")}"
            is ParsedAgentAction.SelectOption -> "$route:select:${action.id}:${action.value}"
            else -> "$route:${action.javaClass.simpleName}"
        }
    }
}
