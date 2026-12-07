package dev.pcgame

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    DashboardScreen(
                        NativeBridge.buildInfo(),
                        NativeBridge.hostAbi(),
                        NativeBridge.hasVulkanLoader()
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardScreen(nativeStatus: String, hostAbi: String, vulkanLoader: Boolean) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("PC Game", style = MaterialTheme.typography.headlineLarge)
        Text("MediaTek / ARM64 compatibility platform")
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Native core", style = MaterialTheme.typography.titleMedium)
                Text(nativeStatus)
                Text("Host ABI: " + hostAbi)
                Text("Vulkan loader: " + if (vulkanLoader) "terdeteksi" else "tidak terdeteksi")
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Runtime", style = MaterialTheme.typography.titleMedium)
                Text("Wine/Proton belum dipasang; runtime dikelola sebagai payload terpisah.")
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("CPU translation", style = MaterialTheme.typography.titleMedium)
                Text("Box64 ARM64 adalah jalur utama; launcher belum terintegrasi.")
            }
        }
    }
}
