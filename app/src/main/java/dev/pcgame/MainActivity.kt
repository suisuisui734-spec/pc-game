package dev.pcgame

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.pcgame.runtime.RuntimeBootstrap
import kotlinx.coroutines.launch

private val PcBackground = Color(0xFF080E1A)
private val PcSurface = Color(0xFF111C2D)
private val PcSurfaceVariant = Color(0xFF192840)
private val PcCyan = Color(0xFF39D8F2)
private val PcLime = Color(0xFFB5F34A)
private val PcMuted = Color(0xFF9BAAC0)

private enum class PcTab(val label: String, val glyph: String) {
    Library("Library", "▦"),
    Containers("Containers", "▣"),
    Settings("Settings", "⚙")
}

class MainActivity : ComponentActivity() {
    private var runtimeStatus by mutableStateOf("Memeriksa runtime internal…")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val nativeInfo = runCatching { NativeBridge.buildInfo() }.getOrDefault("Native core status unavailable")
        val hostAbi = runCatching { NativeBridge.hostAbi() }.getOrDefault("unknown")
        val vulkanAvailable = runCatching { NativeBridge.hasVulkanLoader() }.getOrDefault(false)
        lifecycleScope.launch {
            runtimeStatus = when (val result = RuntimeBootstrap(this@MainActivity).ensureInstalled()) {
                is RuntimeBootstrap.Result.Ready -> "Runtime siap: ${result.version}"
                RuntimeBootstrap.Result.PayloadMissing -> "Payload Proton belum tersedia"
                is RuntimeBootstrap.Result.Failed -> "Runtime gagal disiapkan: ${result.reason}"
            }
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = PcCyan,
                secondary = PcLime,
                background = PcBackground,
                surface = PcSurface,
                surfaceVariant = PcSurfaceVariant,
                onBackground = Color(0xFFF2F6FC),
                onSurface = Color(0xFFF2F6FC),
                onSurfaceVariant = PcMuted
            )) {
                PcGameApp(nativeInfo, hostAbi, vulkanAvailable, runtimeStatus)
            }
        }
    }
}

@Composable
private fun PcGameApp(nativeInfo: String, hostAbi: String, vulkanAvailable: Boolean, runtimeStatus: String) {
    var selectedTab by remember { mutableStateOf(PcTab.Library) }
    Scaffold(
        containerColor = PcBackground,
        bottomBar = {
            NavigationBar(containerColor = PcSurface) {
                PcTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Text(tab.glyph, fontSize = 19.sp) },
                        label = { Text(tab.label, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            AppHeader()
            when (selectedTab) {
                PcTab.Library -> LibraryScreen(hostAbi, vulkanAvailable, runtimeStatus)
                PcTab.Containers -> ContainersScreen()
                PcTab.Settings -> SettingsScreen(nativeInfo)
            }
        }
    }
}

@Composable
private fun AppHeader() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = RoundedCornerShape(13.dp),
            color = PcSurfaceVariant
        ) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("PC", color = PcCyan, fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text("PC GAME", fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, fontSize = 18.sp)
            Text("MEDIAtek • ARM64", color = PcMuted, fontSize = 10.sp, letterSpacing = 1.2.sp)
        }
        Surface(shape = CircleShape, color = Color(0xFF20351F)) {
            Text("CORE", color = PcLime, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = PcMuted)
    }
}

@Composable
private fun LibraryScreen(hostAbi: String, vulkanAvailable: Boolean, runtimeStatus: String) {
    var search by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PageTitle("Game Library", "Kelola game Windows dalam satu tempat.")
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Cari game") },
                placeholder = { Text("Nama game…") }
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = PcSurface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("DEVICE STATUS", color = PcCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        Spacer(Modifier.weight(1f))
                        Text("DETECTED", color = PcLime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(hostAbi, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Android host architecture", color = PcMuted, fontSize = 12.sp)
                    Divider(color = PcSurfaceVariant)
                    StatusLine("Vulkan loader", if (vulkanAvailable) "Terdeteksi" else "Belum terverifikasi", vulkanAvailable)
                    StatusLine("Box64 + Proton", "Belum terintegrasi", false)
                    StatusLine("Proton runtime", runtimeStatus, runtimeStatus.startsWith("Runtime siap:"))
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("YOUR GAMES", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                AssistChip(onClick = { }, label = { Text("Import segera") }, enabled = false)
            }
        }
        item {
            EmptyState(
                symbol = "▧",
                title = if (search.isBlank()) "Library masih kosong" else "Tidak ada hasil",
                body = if (search.isBlank()) "Impor game Windows akan tersedia setelah file access dan launcher selesai diintegrasikan." else "Game dengan nama tersebut belum ada di library."
            )
        }
    }
}

@Composable
private fun ContainersScreen() {
    Column(Modifier.fillMaxSize()) {
        PageTitle("Containers", "Setiap game akan memiliki prefix Proton terpisah.")
        EmptyState(
            symbol = "▣",
            title = "Belum ada container",
            body = "Container manager belum diimplementasikan. Prefix Proton akan dibuat setelah payload runtime terverifikasi tersedia."
        )
    }
}

@Composable
private fun SettingsScreen(nativeInfo: String) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { PageTitle("Settings", "Informasi aplikasi dan status fondasi.") }
        item {
            InfoCard("Application", "PC Game • Android ARM64 • MediaTek/Mali target")
        }
        item {
            InfoCard("CPU translation", "Box64 menjadi jalur utama. ARM64EC, FEX, dan Box86 tidak termasuk profil awal.")
        }
        item {
            InfoCard("Graphics", "Menggunakan Android System Vulkan dan driver vendor perangkat. Turnip tidak disertakan untuk Mali.")
        }
        item {
            InfoCard("Native core", nativeInfo)
        }
        item {
            InfoCard("Runtime architecture", "Target: Box64 ARM64 + Proton x86-64 + glibc rootfs dibundel internal APK. Payload Proton dan bootstrap belum tersedia pada build ini.")
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String, available: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = PcMuted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = if (available) PcLime else PcMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EmptyState(symbol: String, title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = PcSurface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Surface(shape = CircleShape, color = PcSurfaceVariant, modifier = Modifier.size(54.dp)) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(symbol, color = PcCyan, fontSize = 25.sp)
                }
            }
            Text(title, fontWeight = FontWeight.Bold)
            Text(body, color = PcMuted, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = PcSurface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = PcCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(body, color = Color(0xFFD7E0ED), fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}
