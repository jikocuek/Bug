package com.bbhunter.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException

const val UA = "BBHunter/1.0 (authorized-security-testing)"
val SEV_ORDER = listOf("Critical", "High", "Medium", "Low", "Info")

data class Finding(
    val severity: String,
    val title: String,
    val url: String,
    val evidence: String,
    val fix: String
)

data class ScopeConfig(
    val program: String,
    val inScope: List<String>,
    val outScope: List<String>,
    val headers: Map<String, String>,
    val delayMs: Long
)

data class HttpResp(
    val status: Int,
    val headers: Map<String, List<String>>,
    val body: String
) {
    fun h(name: String): String = headers[name.lowercase()]?.joinToString(", ") ?: ""
    fun all(name: String): List<String> = headers[name.lowercase()] ?: emptyList()
}

data class Exposed(val path: String, val sigs: List<String>, val sev: String, val title: String)

val EXPOSED = listOf(
    Exposed("/.git/HEAD", listOf("ref:"), "High", "Repositori .git terekspos"),
    Exposed("/.env", listOf("APP_KEY=", "DB_PASSWORD=", "SECRET", "API_KEY"), "Critical", "File .env terekspos"),
    Exposed("/.DS_Store", listOf("Bud1"), "Low", "File .DS_Store terekspos"),
    Exposed("/server-status", listOf("Apache Server Status"), "Medium", "Apache server-status terbuka"),
    Exposed("/phpinfo.php", listOf("phpinfo()", "PHP Version"), "Medium", "phpinfo() terbuka"),
    Exposed("/actuator/env", listOf("propertySources"), "High", "Spring Boot Actuator /env terbuka"),
    Exposed("/actuator/heapdump", listOf("JAVA PROFILE"), "Critical", "Spring Boot heapdump terbuka"),
    Exposed("/swagger.json", listOf("\"swagger\"", "\"openapi\""), "Info", "Dokumentasi API (swagger) publik"),
    Exposed("/openapi.json", listOf("\"openapi\""), "Info", "Dokumentasi API (openapi) publik"),
    Exposed("/.well-known/security.txt", listOf("Contact:"), "Info", "security.txt tersedia (positif)")
)

fun hostMatch(host: String, patterns: List<String>): Boolean {
    val h = host.lowercase()
    return patterns.any { raw ->
        val p = raw.lowercase().trim()
        if (p.isEmpty()) {
            false
        } else {
            val re = Regex("^" + p.split("*").joinToString(".*") { Regex.escape(it) } + "$")
            re.matches(h) || (p.startsWith("*.") && h == p.substring(2))
        }
    }
}

fun inScope(host: String, cfg: ScopeConfig): Boolean {
    if (hostMatch(host, cfg.outScope)) return false
    return hostMatch(host, cfg.inScope)
}

fun normalizeTarget(t: String): String {
    val s = t.trim()
    return if (s.contains("://")) s else "https://$s"
}

fun httpReq(
    url: String,
    method: String = "GET",
    headers: Map<String, String> = emptyMap(),
    maxBytes: Int = 65536,
    timeoutMs: Int = 10000
): HttpResp? {
    return try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = timeoutMs
        c.readTimeout = timeoutMs
        c.requestMethod = method
        c.setRequestProperty("User-Agent", UA)
        for ((k, v) in headers) c.setRequestProperty(k, v)
        val code = c.responseCode
        val stream = if (code >= 400) c.errorStream else c.inputStream
        val body = stream?.use { s ->
            val buf = ByteArray(maxBytes)
            var n = 0
            while (n < maxBytes) {
                val r = s.read(buf, n, maxBytes - n)
                if (r < 0) break
                n += r
            }
            String(buf, 0, n, Charsets.UTF_8)
        } ?: ""
        val hm = HashMap<String, List<String>>()
        for ((k, v) in c.headerFields) {
            if (k != null) hm[k.lowercase()] = v
        }
        c.disconnect()
        HttpResp(code, hm, body)
    } catch (e: Exception) {
        null
    }
}

class ScanEngine(
    private val cfg: ScopeConfig,
    private val log: (String) -> Unit,
    private val onFinding: (Finding) -> Unit
) {
    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private suspend fun pause() {
        if (cfg.delayMs > 0) delay(cfg.delayMs)
    }

    private fun add(sev: String, title: String, url: String, evidence: String, fix: String) {
        onFinding(Finding(sev, title, url, evidence, fix))
    }

    suspend fun run(target: String, subdomains: Boolean) {
        val host = URL(target).host
        var hosts = listOf(host)
        if (subdomains) {
            log("[*] Recon pasif subdomain (crt.sh) untuk $host")
            val subs = recon(host)
            log("    ${subs.size} subdomain in-scope ditemukan")
            hosts = (hosts + subs).distinct()
        }
        for (h in hosts) {
            currentCoroutineContext().ensureActive()
            val base = if (h == host) target else "https://$h"
            log("[*] Memindai $base")
            if (base.startsWith("https://")) checkTls(h)
            val r = io { httpReq(base, headers = cfg.headers) }
            if (r == null) {
                log("    tidak dapat dijangkau")
                continue
            }
            checkHeaders(base, r)
            checkCookies(base, r)
            checkCors(base)
            checkMethods(base)
            checkExposed(base)
        }
        log("[+] Selesai.")
    }

    private fun checkHeaders(url: String, r: HttpResp) {
        val csp = r.h("content-security-policy")
        if (url.startsWith("https://") && r.h("strict-transport-security").isEmpty()) {
            add("Low", "HSTS tidak ada", url, "Header Strict-Transport-Security hilang",
                "Tambahkan Strict-Transport-Security: max-age=31536000; includeSubDomains")
        }
        if (csp.isEmpty()) {
            add("Low", "Content-Security-Policy tidak ada", url, "Header CSP hilang",
                "Terapkan CSP ketat untuk mengurangi dampak XSS")
        } else if (csp.contains("unsafe-inline") || csp.contains("unsafe-eval")) {
            add("Low", "CSP longgar (unsafe-inline/eval)", url, csp.take(200),
                "Hindari unsafe-inline/unsafe-eval; pakai nonce atau hash")
        }
        if (r.h("x-content-type-options").isEmpty()) {
            add("Low", "X-Content-Type-Options tidak ada", url, "Header hilang",
                "Tambahkan X-Content-Type-Options: nosniff")
        }
        if (r.h("x-frame-options").isEmpty() && !csp.contains("frame-ancestors")) {
            add("Low", "Proteksi clickjacking tidak ada", url,
                "Tidak ada X-Frame-Options / frame-ancestors",
                "Tambahkan X-Frame-Options: DENY atau CSP frame-ancestors")
        }
        if (r.h("referrer-policy").isEmpty()) {
            add("Info", "Referrer-Policy tidak ada", url, "Header hilang",
                "Tambahkan Referrer-Policy: strict-origin-when-cross-origin")
        }
        for (n in listOf("Server", "X-Powered-By", "X-AspNet-Version")) {
            val v = r.h(n)
            if (v.any { it.isDigit() }) {
                add("Info", "Banner versi terbuka ($n)", url, "$n: $v",
                    "Sembunyikan versi komponen di respons")
            }
        }
    }

    private fun checkCookies(url: String, r: HttpResp) {
        for (c in r.all("set-cookie")) {
            val name = c.substringBefore("=").trim()
            val low = c.lowercase()
            val miss = mutableListOf<String>()
            if (url.startsWith("https://") && !low.contains("secure")) miss.add("Secure")
            if (!low.contains("httponly")) miss.add("HttpOnly")
            if (!low.contains("samesite")) miss.add("SameSite")
            if (miss.isNotEmpty()) {
                add("Low", "Cookie '$name' tanpa flag ${miss.joinToString(", ")}", url,
                    "Nilai cookie disamarkan", "Set flag Secure; HttpOnly; SameSite=Lax/Strict")
            }
        }
    }

    private suspend fun checkCors(url: String) {
        pause()
        val probe = "https://bbhunter-probe.invalid"
        val r = io { httpReq(url, headers = cfg.headers + ("Origin" to probe)) } ?: return
        val acao = r.h("access-control-allow-origin")
        val acac = r.h("access-control-allow-credentials").lowercase() == "true"
        if (acao == probe && acac) {
            add("High", "CORS memantulkan Origin sembarang + credentials", url,
                "ACAO=$acao; ACAC=true",
                "Gunakan allowlist origin; jangan refleksikan Origin untuk request ber-credentials")
        } else if (acao == probe) {
            add("Medium", "CORS memantulkan Origin sembarang", url, "ACAO=$acao",
                "Gunakan allowlist origin yang eksplisit")
        } else if (acao == "*" && acac) {
            add("Medium", "CORS wildcard dengan credentials (konfigurasi tidak valid)", url,
                "ACAO=*; ACAC=true", "Hapus wildcard bila memakai credentials")
        }
    }

    private suspend fun checkMethods(url: String) {
        pause()
        val r = io { httpReq(url, method = "OPTIONS", headers = cfg.headers) } ?: return
        val allow = r.h("allow").uppercase()
        val risky = listOf("TRACE", "PUT", "DELETE", "CONNECT").filter { allow.contains(it) }
        if (risky.isNotEmpty()) {
            add("Low", "Metode HTTP berisiko diiklankan: ${risky.joinToString(", ")}", url,
                "Allow: $allow", "Nonaktifkan metode yang tidak dipakai")
        }
    }

    private suspend fun checkExposed(base: String) {
        for (e in EXPOSED) {
            pause()
            val url = base.trimEnd('/') + e.path
            val r = io { httpReq(url, headers = cfg.headers, maxBytes = 4096) }
            if (r != null && r.status == 200 && e.sigs.any { r.body.contains(it) }) {
                add(e.sev, e.title, url, "HTTP 200 dan ciri file cocok (isi tidak disimpan)",
                    "Blokir akses publik ke path ini dan rotasi kredensial bila sempat terekspos")
            }
        }
    }

    private suspend fun checkTls(host: String) {
        io {
            try {
                val c = URL("https://$host").openConnection() as HttpsURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 10000
                c.connect()
                val cert = c.serverCertificates.firstOrNull() as? X509Certificate
                c.disconnect()
                if (cert != null) {
                    val days = (cert.notAfter.time - System.currentTimeMillis()) / 86_400_000L
                    if (days < 14) {
                        add("Low", "Sertifikat TLS segera kedaluwarsa", "https://$host",
                            "Sisa $days hari", "Aktifkan perpanjangan otomatis")
                    }
                }
            } catch (e: SSLException) {
                add("Medium", "Sertifikat TLS tidak valid / handshake gagal", "https://$host",
                    (e.message ?: "SSL error").take(160),
                    "Pasang sertifikat valid yang cocok dengan hostname")
            } catch (e: Exception) {
                // abaikan: host tanpa HTTPS atau tidak terjangkau
            }
        }
    }

    private suspend fun recon(domain: String): List<String> {
        val q = URLEncoder.encode(domain, "UTF-8")
        val r = io { httpReq("https://crt.sh/?q=%25.$q&output=json", maxBytes = 5_000_000, timeoutMs = 30000) }
        if (r == null || r.status != 200) {
            log("    crt.sh tidak dapat dijangkau.")
            return emptyList()
        }
        val out = sortedSetOf<String>()
        try {
            val arr = JSONArray(r.body)
            for (i in 0 until arr.length()) {
                val nv = arr.getJSONObject(i).optString("name_value")
                for (n in nv.split("\n")) {
                    val x = n.trim().lowercase().removePrefix("*.")
                    if (x.isNotEmpty() && inScope(x, cfg)) out.add(x)
                }
            }
        } catch (e: Exception) {
            // abaikan JSON rusak
        }
        return out.toList().take(25)
    }
}
