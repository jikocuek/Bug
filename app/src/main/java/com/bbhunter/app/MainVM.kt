package com.bbhunter.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Report(
    val program: String,
    val target: String,
    val time: Long,
    val findings: List<Finding>
)

private fun Finding.toJson(): JSONObject = JSONObject()
    .put("s", severity).put("t", title).put("u", url).put("e", evidence).put("f", fix)

private fun JSONObject.toFinding(): Finding =
    Finding(getString("s"), getString("t"), getString("u"), getString("e"), getString("f"))

private fun Report.toJson(): JSONObject {
    val arr = JSONArray()
    for (f in findings) arr.put(f.toJson())
    return JSONObject().put("p", program).put("g", target).put("time", time).put("f", arr)
}

private fun JSONObject.toReport(): Report {
    val a = getJSONArray("f")
    val list = (0 until a.length()).map { a.getJSONObject(it).toFinding() }
    return Report(getString("p"), getString("g"), getLong("time"), list)
}

fun reportToMarkdown(r: Report): String {
    val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    val sb = StringBuilder()
    sb.append("# Laporan BBHunter - ${r.program}\n\n")
    sb.append("- Target: `${r.target}`\n")
    sb.append("- Waktu: ${df.format(Date(r.time))}\n")
    sb.append("- Total temuan: ${r.findings.size}\n\n")
    for (sev in SEV_ORDER) {
        val g = r.findings.filter { it.severity == sev }
        if (g.isEmpty()) continue
        sb.append("## $sev (${g.size})\n")
        for (f in g) {
            sb.append("### ${f.title}\n- URL: ${f.url}\n- Bukti: ${f.evidence}\n- Perbaikan: ${f.fix}\n\n")
        }
    }
    sb.append("---\nTemuan otomatis wajib diverifikasi manual sebelum dilaporkan.\n")
    return sb.toString()
}

private fun lines(s: String): List<String> =
    s.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

private fun parseHeaders(s: String): Map<String, String> {
    val m = LinkedHashMap<String, String>()
    for (l in lines(s)) {
        val i = l.indexOf(':')
        if (i > 0) m[l.substring(0, i).trim()] = l.substring(i + 1).trim()
    }
    return m
}

class MainVM(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("bbhunter", Context.MODE_PRIVATE)

    var program by mutableStateOf(prefs.getString("program", "") ?: "")
    var inScopeText by mutableStateOf(prefs.getString("in", "") ?: "")
    var outScopeText by mutableStateOf(prefs.getString("out", "") ?: "")
    var headerText by mutableStateOf(prefs.getString("hdr", "") ?: "")
    var delaySec by mutableStateOf(prefs.getFloat("delay", 1.0f))

    var target by mutableStateOf("")
    var subdomains by mutableStateOf(false)
    var authorized by mutableStateOf(false)
    var running by mutableStateOf(false)

    val logs = mutableStateListOf<String>()
    val findings = mutableStateListOf<Finding>()
    val history = mutableStateListOf<Report>()

    private var job: Job? = null

    init {
        try {
            val arr = JSONArray(prefs.getString("hist", "[]") ?: "[]")
            for (i in 0 until arr.length()) history.add(arr.getJSONObject(i).toReport())
        } catch (e: Exception) {
            // riwayat rusak: abaikan
        }
    }

    fun saveScope() {
        prefs.edit()
            .putString("program", program)
            .putString("in", inScopeText)
            .putString("out", outScopeText)
            .putString("hdr", headerText)
            .putFloat("delay", delaySec)
            .apply()
    }

    private fun log(s: String) {
        logs.add(s)
        if (logs.size > 200) logs.removeAt(0)
    }

    private fun persistHistory() {
        val arr = JSONArray()
        for (r in history) arr.put(r.toJson())
        prefs.edit().putString("hist", arr.toString()).apply()
    }

    fun deleteReport(r: Report) {
        history.remove(r)
        persistHistory()
    }

    fun clearHistory() {
        history.clear()
        persistHistory()
    }

    fun start() {
        if (running) return
        saveScope()
        logs.clear()
        findings.clear()
        val cfg = ScopeConfig(
            program.ifBlank { "Tanpa nama" },
            lines(inScopeText),
            lines(outScopeText),
            parseHeaders(headerText),
            (delaySec * 1000).toLong()
        )
        val t = normalizeTarget(target)
        val host = try { URL(t).host ?: "" } catch (e: Exception) { "" }
        if (host.isEmpty()) {
            log("DITOLAK: target tidak valid.")
            return
        }
        if (!authorized) {
            log("DITOLAK: centang konfirmasi izin tertulis terlebih dahulu.")
            return
        }
        if (!inScope(host, cfg)) {
            log("DITOLAK: '$host' tidak ada di in-scope atau masuk out-of-scope. Atur di tab Scope.")
            return
        }
        running = true
        job = viewModelScope.launch {
            var done = false
            try {
                ScanEngine(cfg, { log(it) }, { findings.add(it) }).run(t, subdomains)
                done = true
            } finally {
                running = false
                if (done || findings.isNotEmpty()) {
                    history.add(0, Report(cfg.program, t, System.currentTimeMillis(), findings.toList()))
                    while (history.size > 50) history.removeAt(history.size - 1)
                    persistHistory()
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        log("Dihentikan oleh pengguna.")
    }
}
