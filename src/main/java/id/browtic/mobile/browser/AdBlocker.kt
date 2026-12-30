package id.browtic.mobile.browser

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Lightweight, zero-dependency Brave-style network & popunder ad blocker.
 * Explicitly whitelists Google Forms / Google core hosts so Google services never break.
 */
object AdBlocker {

    private val SAFE_FIRST_PARTY_SUFFIXES = listOf(
        "google.com", "docs.google.com", "accounts.google.com", "forms.gle",
        "gstatic.com", "googleusercontent.com", "googleapis.com",
        "github.com", "githubusercontent.com", "wikipedia.org",
        "scholar.google.com", "arxiv.org", "semanticscholar.org"
    )

    private val AD_HOST_SUFFIXES = listOf(
        // Major ad networks & popunders
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "pagead2.googlesyndication.com", "tpc.googlesyndication.com",
        "popads.net", "popcash.net", "propellerads.com", "propellerclick.com", "propu.sh",
        "exoclick.com", "exosrv.com", "syndication.exoclick.com", "realsrv.com",
        "adsterra.com", "highcpmgate.com", "highperformanceformat.com", "profitablegatecpm.com",
        "effectivegatecpm.com", "profitabledisplaynetwork.com", "topcreativeformat.com",
        "monetag.com", "onclickalgo.com", "onclickmax.com", "onclickperformance.com",
        "clickadu.com", "hilltopads.net", "juicyads.com", "trafficjunky.net", "trafficfactory.biz",
        "mgid.com", "taboola.com", "outbrain.com", "revcontent.com", "zergnet.com",
        "criteo.com", "criteo.net", "adnxs.com", "pubmatic.com", "rubiconproject.com",
        "openx.net", "casalemedia.com", "advertising.com", "adtech.de", "adtechus.com",
        "amazon-adsystem.com", "ads.yahoo.com", "adcolony.com", "unityads.unity3d.com",
        "applovin.com", "vungle.com", "inmobi.com", "mopub.com", "chartboost.com",
        "histats.com", "scorecardresearch.com", "quantserve.com", "hotjar.com",
        "alwingulla.com", "doodstream.com", "shrtfly.com", "linkvertise.com",
        "admaven.com", "ad-maven.com", "popmyads.com", "yllix.com", "adskeeper.co.uk",
        "bidvertiser.com", "chitika.net", "infolinks.com", "kadam.net", "galaksion.com",
        "a-ads.com", "coinzilla.com", "bitmedia.io", "adnium.com", "richads.com",
        "pushground.com", "evadav.com", "pushub.net", "bemobtracks.com", "voluumtrk.com",
        "adsrvr.org", "moatads.com", "media.net", "smartadserver.com", "yieldmo.com",
        "teads.tv", "33across.com", "spotxchange.com", "sharethrough.com", "triplelift.com",
        "lijit.com", "sovrn.com", "indexww.com", "contextweb.com", "gumgum.com",
        "adsafeprotected.com", "serving-sys.com", "flashtalking.com", "2mdn.net",
        "bet365.com", "1xbet.com", "slotgacor", "judionline"
    )

    private val AD_PATH_PATTERNS = listOf(
        "/pagead/", "/popunder", "/pop_under", "/adserver/", "/adservice/",
        "/interstitial", "/banner_ad", "/ads/banner", "/clicktrack", "/adtrack",
        "popunder.js", "popads.js", "adblock-detect", "adsense.js"
    )

    private val POPUP_SUSPICIOUS_PATTERNS = listOf(
        "pop", "redirect", "aff", "tracker", "click?", "go.php", "out.php", "ad?",
        "bet", "casino", "slot", "promo", "bonus", "short", "safelink", "judi"
    )

    private fun extractHost(rawUrl: String): String? {
        val afterScheme = rawUrl.substringAfter("://", "")
        if (afterScheme.isEmpty()) return null
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPart = authority.substringAfterLast('@').substringBefore(':')
        return hostPart.lowercase(Locale.ROOT).removePrefix("www.").takeIf { it.isNotBlank() }
    }

    fun isAdOrTrackerUrl(rawUrl: String, pageUrl: String = ""): Boolean {
        val lower = rawUrl.lowercase(Locale.ROOT)
        if (lower.startsWith("about:") || lower.startsWith("data:") || lower.startsWith("blob:")) return false
        val host = extractHost(rawUrl) ?: return false
        if (host.endsWith(".invalid")) return false

        // Never block ad-like paths on Google Forms / Docs / core Google assets
        if (host == "docs.google.com" || host == "forms.gle" || host == "accounts.google.com" ||
            host == "fonts.googleapis.com" || host == "fonts.gstatic.com" ||
            host == "ssl.gstatic.com" || host == "www.gstatic.com" ||
            host == "lh3.googleusercontent.com" || host == "lh4.googleusercontent.com" ||
            host == "lh5.googleusercontent.com" || host == "lh6.googleusercontent.com"
        ) {
            return false
        }

        // Direct match against known ad / tracker / popunder domains
        if (AD_HOST_SUFFIXES.any { suffix -> host == suffix || host.endsWith(".$suffix") || host.contains(suffix) && !suffix.contains('.') }) {
            return true
        }

        // Specific Google ad endpoints even though they end in google.com
        if (host == "adservice.google.com" || host == "pagead2.googlesyndication.com") return true

        val pageHost = extractHost(pageUrl).orEmpty()
        if (pageHost.isNotEmpty() && (host == pageHost || host.endsWith(".$pageHost"))) {
            // Same-site: only block unmistakable ad script paths
            return AD_PATH_PATTERNS.any { lower.contains(it) }
        }

        return AD_PATH_PATTERNS.any { lower.contains(it) }
    }

    fun isSuspiciousPopupUrl(rawUrl: String, sourceUrl: String): Boolean {
        if (rawUrl.isBlank() || rawUrl.startsWith("about:")) return true
        val host = extractHost(rawUrl) ?: return true

        // Allow Google Sign-In / Google Forms popups always
        if (SAFE_FIRST_PARTY_SUFFIXES.any { host == it || host.endsWith(".$it") }) return false

        if (isAdOrTrackerUrl(rawUrl, sourceUrl)) return true

        val srcHost = extractHost(sourceUrl).orEmpty()
        if (srcHost.isNotEmpty() && host != srcHost && !host.endsWith(".$srcHost")) {
            val lower = rawUrl.lowercase(Locale.ROOT)
            if (POPUP_SUSPICIOUS_PATTERNS.any { lower.contains(it) }) return true
        }
        return false
    }

    fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "UTF-8", 200, "OK", emptyMap(), ByteArrayInputStream(ByteArray(0)))
}
