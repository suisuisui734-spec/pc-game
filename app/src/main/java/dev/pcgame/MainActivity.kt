package dev.pcgame

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.pcgame.library.GameLibraryRepository
import dev.pcgame.library.PcGame
import dev.pcgame.runtime.RuntimeBootstrap
import dev.pcgame.runtime.ProtonGameLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val PcBackground = Color(0xFF080E1A)
private val PcSurface = Color(0xFF111C2D)
private val PcSurfaceVariant = Color(0xFF192840)
private val PcCyan = Color(0xFF39D8F2)
private val PcLime = Color(0xFFB5F34A)
private val PcMuted = Color(0xFF9BAAC0)

private enum class PcTab(val label: String, val glyph: String) {
    Library("Library", "▦"), Containers("Containers", "▣"), Settings("Settings", "⚙")
}

class MainActivity : ComponentActivity() {
    private var runtimeStatus by mutableStateOf("Memeriksa runtime internal…")
    private var games by mutableStateOf<List<PcGame>>(emptyList())
    private var containerIds by mutableStateOf<Set<String>>(emptySet())
    private var libraryMessage by mutableStateOf("Pilih folder instalasi game untuk mengimpor semua file.")
    private lateinit var library: GameLibraryRepository
    private lateinit var gameLauncher: ProtonGameLauncher
    private lateinit var gameFolderPicker: androidx.activity.result.ActivityResultLauncher<Uri?>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = GameLibraryRepository(this)
        gameLauncher = ProtonGameLauncher(this)
        gameFolderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
            if (uri != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                importGameFolder(uri)
            }
        }
        val nativeInfo = runCatching { NativeBridge.buildInfo() }.getOrDefault("Native core status unavailable")
        val hostAbi = runCatching { NativeBridge.hostAbi() }.getOrDefault("unknown")
        val vulkanSummary = runCatching { NativeBridge.vulkanDeviceSummary() }.getOrDefault("Probe Vulkan tidak tersedia")

        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { library.list() } }
            loaded.onSuccess { loadedGames ->
                games = loadedGames
                containerIds = loadedGames.filter { File(it.prefixPath).isDirectory }.map { it.id }.toSet()
            }.onFailure { libraryMessage = "Library gagal dibaca: ${it.message}" }
            runtimeStatus = when (val result = RuntimeBootstrap(this@MainActivity).ensureInstalled()) {
                is RuntimeBootstrap.Result.Ready -> "Runtime siap: ${result.version}"
                RuntimeBootstrap.Result.PayloadMissing -> "Payload Proton belum tersedia"
                is RuntimeBootstrap.Result.Failed -> "Runtime gagal disiapkan: ${result.reason}"
            }
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = PcCyan, secondary = PcLime, background = PcBackground,
                surface = PcSurface, surfaceVariant = PcSurfaceVariant,
                onBackground = Color(0xFFF2F6FC), onSurface = Color(0xFFF2F6FC),
                onSurfaceVariant = PcMuted
            )) {
                PcGameApp(
                    nativeInfo, hostAbi, vulkanSummary, runtimeStatus, games,
                    containerIds, libraryMessage,
                    onImport = { gameFolderPicker.launch(null) },
                    onCreateContainer = ::createContainer,
                    onLaunch = ::launchGame
                )
            }
        }
    }

    private fun importGameFolder(uri: Uri) {
        libraryMessage = "Mengimpor seluruh folder game…"
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { library.importGameFolder(uri) } }
            result.onSuccess { game ->
                games = withContext(Dispatchers.IO) { library.list() }
                libraryMessage = "Folder game berhasil diimpor: ${game.title}"
            }.onFailure { libraryMessage = "Import gagal: ${it.message ?: "kesalahan tidak diketahui"}" }
        }
    }

    private fun createContainer(game: PcGame) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { library.ensureContainer(game) } }
            result.onSuccess {
                containerIds = containerIds + game.id
                Toast.makeText(this@MainActivity, "Ruang container dibuat", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this@MainActivity, "Gagal: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun launchGame(game: PcGame) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { gameLauncher.start(game) }
            }
            result.onSuccess { session ->
                libraryMessage = "Proses dimulai untuk ${game.title}; log: ${session.logFile.name}"
                Toast.makeText(
                    this@MainActivity,
                    "Proses Proton dimulai. Belum berarti game berhasil tampil.",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { error ->
                libraryMessage = "Peluncuran gagal: ${error.message}"
                Toast.makeText(
                    this@MainActivity,
                    "Tidak dapat menjalankan game: ${error.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

@Composable
private fun PcGameApp(
    nativeInfo: String, hostAbi: String, vulkanSummary: String, runtimeStatus: String,
    games: List<PcGame>, containerIds: Set<String>, libraryMessage: String,
    onImport: () -> Unit, onCreateContainer: (PcGame) -> Unit, onLaunch: (PcGame) -> Unit
) {
    var selectedTab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(PcTab.Library) }
    Scaffold(
        containerColor = PcBackground,
        bottomBar = {
            NavigationBar(containerColor = PcSurface) {
                PcTab.entries.forEach { tab ->
                    NavigationBarItem(selected = selectedTab == tab, onClick = { selectedTab = tab },
                        icon = { Text(tab.glyph, fontSize = 19.sp) }, label = { Text(tab.label, maxLines = 1) })
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            AppHeader()
            when (selectedTab) {
                PcTab.Library -> LibraryScreen(hostAbi, vulkanSummary, runtimeStatus, games, libraryMessage, onImport, onLaunch)
                PcTab.Containers -> ContainersScreen(games, containerIds, onCreateContainer)
                PcTab.Settings -> SettingsScreen(nativeInfo)
            }
        }
    }
}

@Composable
private fun AppHeader() {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(Modifier.size(42.dp), shape = RoundedCornerShape(13.dp), color = PcSurfaceVariant) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("PC", color = PcCyan, fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text("PC GAME", fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, fontSize = 18.sp)
            Text("MEDIATEK • ARM64", color = PcMuted, fontSize = 10.sp, letterSpacing = 1.2.sp)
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
private fun LibraryScreen(
    hostAbi: String, vulkanSummary: String, runtimeStatus: String,
    games: List<PcGame>, libraryMessage: String, onImport: () -> Unit, onLaunch: (PcGame) -> Unit
) {
    var search by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            PageTitle("Game Library", "Impor folder instalasi lengkap dan kelola game.")
            OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("Cari game") }, placeholder = { Text("Nama game…") })
            Spacer(Modifier.height(8.dp))
            Button(onClick = onImport, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = PcCyan, contentColor = PcBackground)) {
                Text("+  IMPORT FOLDER GAME", fontWeight = FontWeight.Bold)
            }
            Text(libraryMessage, color = PcMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = PcSurface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("DEVICE STATUS", color = PcCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Text(hostAbi, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Android host architecture", color = PcMuted, fontSize = 12.sp)
                    Divider(color = PcSurfaceVariant)
                    Text("ANDROID HOST VULKAN", color = PcCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)\n                    Text(vulkanSummary, color = PcMuted, fontSize = 11.sp, lineHeight = 16.sp)\n                    Text("Probe ini hanya menguji Vulkan Android. Belum membuktikan bridge Vulkan x86-64 untuk Proton.", color = PcMuted, fontSize = 10.sp, lineHeight = 14.sp)
                    StatusLine("Box64 + Proton", "Launcher eksperimental", false)
                    StatusLine("Proton runtime", runtimeStatus, runtimeStatus.startsWith("Runtime siap:"))
                }
            }
        }
        item { Text("YOUR GAMES", fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
        val filtered = games.filter { it.title.contains(search, ignoreCase = true) }
        if (filtered.isEmpty()) item {
            EmptyState("▧", if (search.isBlank()) "Library masih kosong" else "Tidak ada hasil",
                if (search.isBlank()) "Pilih folder instalasi game. Semua file dan subfolder akan disalin ke penyimpanan internal aplikasi."
                else "Game dengan nama tersebut belum ada di library.")
        } else items(filtered, key = { it.id }) { game -> GameCard(game, onLaunch) }
    }
}

@Composable
private fun GameCard(game: PcGame, onLaunch: (PcGame) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = PcSurface), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(game.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(File(game.executablePath).name, color = PcMuted, fontSize = 11.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Folder game lengkap", color = PcMuted, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { onLaunch(game) }) { Text("Jalankan") }
            }
        }
    }
}

@Composable
private fun ContainersScreen(games: List<PcGame>, containerIds: Set<String>, onCreate: (PcGame) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageTitle("Containers", "Ruang penyimpanan terpisah untuk setiap game.") }
        if (games.isEmpty()) item { EmptyState("▣", "Belum ada game", "Impor folder instalasi game dari Library terlebih dahulu.") }
        else items(games, key = { it.id }) { game ->
            Card(colors = CardDefaults.cardColors(containerColor = PcSurface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(game.title, fontWeight = FontWeight.Bold)
                    Text(if (game.id in containerIds) "Direktori container sudah dibuat" else "Direktori container belum dibuat", color = PcMuted, fontSize = 12.sp)
                    Button(onClick = { onCreate(game) }, enabled = game.id !in containerIds) {
                        Text(if (game.id in containerIds) "Container disiapkan" else "Buat ruang container")
                    }
                }
            }
        }
        item { Text("Direktori data dipisahkan per game. Proton akan membuat pfx saat peluncuran pertama jika runtime lengkap dan kompatibel.", color = PcMuted, fontSize = 11.sp) }
    }
}

@Composable
private fun SettingsScreen(nativeInfo: String) {
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageTitle("Settings", "Informasi aplikasi dan runtime.") }
        item { InfoCard("Application", "PC Game • Android ARM64 • MediaTek/Mali target") }
        item { InfoCard("CPU translation", "Box64 menjadi jalur utama. ARM64EC, FEX, dan Box86 tidak termasuk profil awal.") }
        item { InfoCard("Graphics", "Target memakai Android System Vulkan dan driver vendor Mali.") }
        item { InfoCard("Native core", nativeInfo) }
        item { InfoCard("Runtime", "Box64 sudah menjadi bagian fondasi APK. Proton x86-64 dan glibc rootfs belum dibundel, sehingga game belum bisa dijalankan.") }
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
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = PcSurface)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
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
