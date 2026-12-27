package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.components.NocCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonCyan

@Composable
fun AboutPrivacyScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NocCard {
                Text("SHIELD RADAR", style = MaterialTheme.typography.headlineSmall, color = NeonCyan)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Personal Home-Network Security & Device Monitoring",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                TelemetryRow("Package ID", BuildConfig.APPLICATION_ID)
                TelemetryRow("Version", "${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
                TelemetryRow("Cloud Uploads", "None (100% Local)", valueColor = EmeraldSignal, monospace = false)
                TelemetryRow("Ads / Purchases", "None", valueColor = EmeraldSignal, monospace = false)
                TelemetryRow("Primary Target", "OPPO A6s Pro · Android 16+", monospace = false)
                TelemetryRow("Primary Router", "TP-Link TL-WR840N V5 (2.4 GHz)", monospace = false)
            }
        }

        item {
            SectionHeader("Privacy Pledge")
        }
        item {
            NocCard {
                BulletText("All discovered devices, scan logs, notes, and alerts are stored strictly on-device in a local Room SQLite database and DataStore preferences.")
                BulletText("No network data, SSID names, IP addresses, or device inventories are uploaded to any external server or analytics provider.")
                BulletText("Router administrator credentials are never requested, scraped, or stored.")
                BulletText("Automatic backup is disabled so sensitive home-network details stay on your device.")
            }
        }

        item {
            SectionHeader("Honesty & Technical Limitations")
        }
        item {
            NocCard {
                BulletText("A device connected to Wi-Fi is not necessarily a person. Shield Radar never claims to detect human beings.")
                BulletText("An unknown device is simply unapproved in your inventory — never assumed malicious automatically.")
                BulletText("Modern Android versions restrict direct ARP table reading and MAC visibility; Shield Radar never invents MAC addresses, hostnames, or device identities.")
                BulletText("Some phones, IoT devices, or routers with AP isolation block ICMP/TCP probes. A failed probe does not prove a device is absent.")
                BulletText("The topology radar is a logical graph — NOT a physical map. Wi-Fi RTT (802.11mc) positioning is unavailable without verified phone and router FTM hardware support.")
                BulletText("Monitor only Wi-Fi networks you own or have explicit authorization to inspect.")
            }
        }
    }
}

@Composable
private fun BulletText(text: String) {
    Text(
        text = "• $text",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(6.dp))
}
