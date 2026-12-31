package id.browtic.mobile.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

data class PairingRequest(
    val host: String,
    val port: Int,
    val certPinSha256: String,
    val code: String,
    val model: String
) {
    val chatEndpoint: String get() = "https://$host:$port/browtic/v1/chat/completions"
    val pairEndpoint: String get() = "https://$host:$port/browtic/v1/pair"
}

data class PairedSharedHost(
    val deviceId: String,
    val token: String,
    val model: String,
    val endpoint: String,
    val certPinSha256: String,
    val vision: Boolean,
    val maxContext: Int
)

/**
 * Certificate-pinned client for Browtic Shared AI on a trusted LAN laptop.
 * Validates the leaf X.509 certificate SHA-256 against the user-paired fingerprint;
 * never disables TLS verification unconditionally.
 */
object SharedAiClient {
    private val HEX64 = Regex("^[0-9a-f]{64}$")

    fun parsePairingUri(raw: String): Result<PairingRequest> = runCatching {
        val trimmed = raw.trim()
        val uri = URI(trimmed)
        require(uri.scheme.equals("browtic-pair", ignoreCase = true)) {
            "Gunakan tautan pairing yang diawali browtic-pair://"
        }
        val params = uri.rawQuery.orEmpty().split('&')
            .filter { it.contains('=') }
            .associate {
                val (k, v) = it.split('=', limit = 2)
                java.net.URLDecoder.decode(k, "UTF-8") to java.net.URLDecoder.decode(v, "UTF-8")
            }
        val host = params["host"].orEmpty().trim()
        require(host.isNotEmpty() && !host.contains('/') && !host.contains('@')) { "Host laptop tidak valid." }
        val port = params["port"]?.toIntOrNull() ?: 9443
        require(port in 1..65535) { "Port laptop tidak valid." }
        val fp = params["fp"].orEmpty().trim().lowercase().replace(":", "")
        require(HEX64.matches(fp)) { "Sidik jari sertifikat TLS (SHA-256) tidak valid." }
        val code = params["code"].orEmpty().trim()
        require(code.length >= 6) { "Kode pairing tidak valid atau terlalu pendek." }
        val model = params["model"].orEmpty().trim().ifBlank { "shared-local" }
        PairingRequest(host = host, port = port, certPinSha256 = fp, code = code, model = model)
    }

    fun isPrivateLanHost(host: String): Boolean {
        val lower = host.lowercase()
        if (lower == "localhost" || lower == "127.0.0.1" || lower.endsWith(".local")) return true
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
        return addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
    }

    fun pinnedSocketFactory(pinSha256: String): SSLSocketFactory {
        val expected = pinSha256.trim().lowercase().replace(":", "")
        require(HEX64.matches(expected)) { "Pin sertifikat SHA-256 tidak valid." }
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                if (chain.isEmpty()) throw CertificateException("Sertifikat server kosong.")
                val leafDer = chain[0].encoded
                val actual = MessageDigest.getInstance("SHA-256")
                    .digest(leafDer)
                    .joinToString("") { "%02x".format(it) }
                if (!constantTimeEquals(actual, expected)) {
                    throw CertificateException("Sidik jari sertifikat laptop tidak cocok.")
                }
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf(trustManager), SecureRandom())
        return ctx.socketFactory
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    fun applyPinIfNeeded(conn: HttpsURLConnection, certPinSha256: String) {
        if (certPinSha256.isBlank()) return
        conn.sslSocketFactory = pinnedSocketFactory(certPinSha256)
        // Pin strictly verifies the exact leaf X.509 DER SHA-256 for private LAN IP certificates.
        conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, session ->
            val certs = runCatching { session.peerCertificates }.getOrNull() ?: return@HostnameVerifier false
            val leaf = certs.firstOrNull() as? X509Certificate ?: return@HostnameVerifier false
            val actual = MessageDigest.getInstance("SHA-256")
                .digest(leaf.encoded)
                .joinToString("") { "%02x".format(it) }
            constantTimeEquals(actual, certPinSha256.trim().lowercase().replace(":", ""))
        }
    }

    suspend fun pair(pairingUri: String, deviceName: String = "Browtic Android"): Result<PairedSharedHost> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = parsePairingUri(pairingUri).getOrThrow()
                val conn = (URL(req.pairEndpoint).openConnection() as HttpsURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    instanceFollowRedirects = false
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    applyPinIfNeeded(this, req.certPinSha256)
                }
                try {
                    val body = JSONObject()
                        .put("code", req.code)
                        .put("deviceName", deviceName.take(64))
                        .toString()
                        .toByteArray(StandardCharsets.UTF_8)
                    conn.outputStream.use { it.write(body) }
                    val code = conn.responseCode
                    if (code != 200) {
                        throw IllegalStateException(
                            when (code) {
                                401, 403 -> "Kode pairing salah atau sudah kedaluwarsa."
                                429 -> "Terlalu banyak percobaan pairing. Tunggu sebentar."
                                else -> "Pairing ditolak laptop (HTTP $code)."
                            }
                        )
                    }
                    val text = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
                    val json = JSONObject(text)
                    val caps = json.optJSONObject("capabilities")
                    PairedSharedHost(
                        deviceId = json.getString("deviceId"),
                        token = json.getString("token"),
                        model = json.optString("model", req.model),
                        endpoint = req.chatEndpoint,
                        certPinSha256 = req.certPinSha256,
                        vision = caps?.optBoolean("vision", false) ?: false,
                        maxContext = caps?.optInt("maxContext", 4096) ?: 4096
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }
}
