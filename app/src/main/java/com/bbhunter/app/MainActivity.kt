package com.bbhunter.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Bg = Color(0xFF0B0D17)
val Surf = Color(0xFF141828)
val Neon = Color(0xFF7C5CFF)
val Cyan = Color(0xFF00E5FF)
val TextMain = Color(0xFFE8EAF6)
val TextDim = Color(0xFF9AA2C0)

fun sevColor(s: String): Color = when (s) {
    "Critical" -> Color(0xFFFF3B6B)
    "High" -> Color(0xFFFF7A3B)
    "Medium" -> Color(0xFFFFC53B)
    "Low" -> Color(0xFF3BA9FF)
    else -> Color(0xFF8A93B2)
}

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BBTheme { App(vm) }
        }
    }
}

@Composable
fun BBTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Neon,
            secondary = Cyan,
            background = Bg,
            surface = Surf,
            onBackground = TextMain,
            onSurface = TextMain,
            surfaceVariant = Color(0xFF1B2036),
            onSurfaceVariant = TextDim
        ),
        content = content
    )
}

@Composable
fun App(vm: MainVM) {
    var tab by remember { mutableIntStateOf(0) }
    val items = listOf("Scan" to "🔍", "Scope" to "🎯", "Riwayat" to "📁", "Info" to "ℹ️")
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Surf) {
                items.forEachIndexed { i, item ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(item.second) },
                        label = { Text(item.first) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> ScanScreen(vm)
                1 -> ScopeScreen(vm)
                2 -> HistoryScreen(vm)
                else -> AboutScreen()
            }
        }
    }
}

@Composable
fun Banner(title: String, sub: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Neon, Color(0xFF00B8D4))))
            .padding(20.dp)
    ) {
        Column {
            Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(sub, fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
fun SevBadge(sev: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(sevColor(sev).copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(sev, color = sevColor(sev), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun FindingCard(f: Finding) {
    var open by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = Surf),
        modifier = Modifier.fillMaxWidth().clickable { open = !open }
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SevBadge(f.severity)
                Spacer(Modifier.width(10.dp))
                Text(f.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            if (open) {
                Spacer(Modifier.height(8.dp))
                Text("URL: ${f.url}", fontSize = 12.sp, color = Cyan)
                Spacer(Modifier.height(4.dp))
                Text("Bukti: ${f.evidence}", fontSize = 12.sp, color = TextDim)
                Spacer(Modifier.height(4.dp))
                Text("Perbaikan: ${f.fix}", fontSize = 12.sp, color = TextMain)
            }
        }
    }
}

@Composable
fun CheckRow(checked: Boolean, enabled: Boolean, text: String, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = CheckboxDefaults.colors(checkedColor = Neon)
        )
        Text(text, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
fun ScanScreen(vm: MainVM) {
    val ctx = LocalContext.current
    val sorted = vm.findings.sortedBy { SEV_ORDER.indexOf(it.severity) }
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Banner("BBHunter", "Asisten bug bounty non-intrusif • hanya target in-scope") }
        item {
            OutlinedTextField(
                value = vm.target,
                onValueChange = { vm.target = it },
                label = { Text("Target (domain atau URL)") },
                singleLine = true,
                enabled = !vm.running,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Column {
                CheckRow(vm.subdomains, !vm.running, "Recon subdomain pasif (crt.sh)") { vm.subdomains = it }
                CheckRow(vm.authorized, !vm.running, "Saya punya izin tertulis untuk menguji target ini") { vm.authorized = it }
            }
        }
        item {
            if (vm.running) {
                Button(
                    onClick = { vm.stop() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B6B)),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text("⏹  Hentikan", fontWeight = FontWeight.Bold) }
            } else {
                Button(
                    onClick = { vm.start() },
                    colors = ButtonDefaults.buttonColors(containerColor = Neon),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text("▶  Mulai Pemindaian", fontWeight = FontWeight.Bold) }
            }
        }
        if (vm.running) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Cyan) }
        }
        if (vm.findings.isNotEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in SEV_ORDER) {
                        val n = vm.findings.count { it.severity == s }
                        if (n > 0) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(sevColor(s).copy(alpha = 0.18f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("$s $n", color = sevColor(s), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
            items(sorted) { f -> FindingCard(f) }
            if (!vm.running) {
                item {
                    val last = vm.history.firstOrNull()
                    if (last != null) {
                        OutlinedButton(
                            onClick = { shareReport(ctx, last) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("📤 Bagikan laporan (Markdown)") }
                    }
                }
            }
        }
        if (vm.logs.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Surf), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Log", fontWeight = FontWeight.Bold, color = Cyan, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            vm.logs.takeLast(30).joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = TextDim
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ScopeScreen(vm: MainVM) {
    var saved by remember { mutableStateOf(false) }
    val delayLabel = String.format(Locale.US, "%.1f", vm.delaySec)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Banner("Scope Program", "Salin dari halaman program bug bounty. Di luar scope = ditolak.")
        OutlinedTextField(
            value = vm.program, onValueChange = { vm.program = it; saved = false },
            label = { Text("Nama program") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = vm.inScopeText, onValueChange = { vm.inScopeText = it; saved = false },
            label = { Text("In-scope (satu per baris, boleh *.contoh.com)") },
            minLines = 3, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = vm.outScopeText, onValueChange = { vm.outScopeText = it; saved = false },
            label = { Text("Out-of-scope (satu per baris)") },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = vm.headerText, onValueChange = { vm.headerText = it; saved = false },
            label = { Text("Header wajib program (Nama: nilai, satu per baris)") },
            minLines = 2, modifier = Modifier.fillMaxWidth()
        )
        Text("Jeda antar request: $delayLabel detik", fontSize = 13.sp)
        Slider(
            value = vm.delaySec,
            onValueChange = { vm.delaySec = it; saved = false },
            valueRange = 0.2f..5f
        )
        Button(
            onClick = { vm.saveScope(); saved = true },
            colors = ButtonDefaults.buttonColors(containerColor = Neon),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text(if (saved) "Tersimpan ✓" else "Simpan Scope", fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun ReportCard(vm: MainVM, r: Report) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val df = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
    Card(colors = CardDefaults.cardColors(containerColor = Surf), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Column(Modifier.clickable { open = !open }) {
                Text(r.program, fontWeight = FontWeight.Bold)
                Text(r.target, fontSize = 12.sp, color = Cyan)
                Text("${df.format(Date(r.time))} • ${r.findings.size} temuan", fontSize = 12.sp, color = TextDim)
            }
            if (open) {
                Spacer(Modifier.height(10.dp))
                for (f in r.findings.sortedBy { SEV_ORDER.indexOf(it.severity) }) {
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        SevBadge(f.severity)
                        Spacer(Modifier.width(8.dp))
                        Text(f.title, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { shareReport(ctx, r) }) { Text("📤 Bagikan") }
                    OutlinedButton(onClick = { vm.deleteReport(r) }) { Text("🗑 Hapus") }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(vm: MainVM) {
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Banner("Riwayat", "Laporan pemindaian tersimpan di perangkat") }
        if (vm.history.isEmpty()) {
            item { Text("Belum ada laporan. Jalankan pemindaian dari tab Scan.", color = TextDim) }
        } else {
            items(vm.history) { r -> ReportCard(vm, r) }
            item {
                OutlinedButton(onClick = { vm.clearHistory() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Hapus semua riwayat")
                }
            }
        }
    }
}

@Composable
fun AboutScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Banner("Tentang BBHunter", "v1.0 • pemindai pasif untuk bug bounty")
        InfoCard(
            "Yang dicek",
            "• Header keamanan (HSTS, CSP, clickjacking, dll)\n" +
                "• Flag cookie (Secure, HttpOnly, SameSite)\n" +
                "• CORS yang memantulkan origin\n" +
                "• Sertifikat TLS bermasalah / hampir kedaluwarsa\n" +
                "• File terekspos (.git, .env, actuator, phpinfo, dll)\n" +
                "• Metode HTTP berisiko\n" +
                "• Subdomain pasif via Certificate Transparency"
        )
        InfoCard(
            "Aturan main",
            "• Hanya uji aset yang kamu punya izin tertulis.\n" +
                "• Target di luar scope otomatis ditolak.\n" +
                "• Tidak ada payload eksploit atau brute force.\n" +
                "• Baca aturan program: sebagian melarang scanner otomatis.\n" +
                "• Verifikasi manual setiap temuan sebelum melapor."
        )
        InfoCard(
            "Tips melapor",
            "Tulis langkah reproduksi, dampak, bukti, dan saran perbaikan. Laporan Markdown bisa dibagikan dari tab Riwayat."
        )
    }
}

@Composable
fun InfoCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Surf), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = Cyan)
            Spacer(Modifier.height(6.dp))
            Text(body, fontSize = 13.sp, color = TextMain, lineHeight = 20.sp)
        }
    }
}

fun shareReport(ctx: Context, r: Report) {
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Laporan BBHunter - ${r.program}")
        putExtra(Intent.EXTRA_TEXT, reportToMarkdown(r))
    }
    ctx.startActivity(Intent.createChooser(i, "Bagikan laporan"))
}
