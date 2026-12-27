package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.NocCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.viewmodel.ShieldRadarUiState

@Composable
fun ScannerScreen(
    uiState: ShieldRadarUiState,
    onAuthorizeChanged: (Boolean) -> Unit,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = uiState.scanProgress
    val net = uiState.network
    val fraction = if (progress.totalHosts > 0) {
        (progress.scannedHosts.toFloat() / progress.totalHosts.toFloat()).coerceIn(0f, 1f)
    } else 0f

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NocCard {
                Text("Local Subnet Scanner", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Bounded ICMP reachability, gentle TCP connect checks (5 standard local ports), and brief mDNS/DNS-SD discovery. No aggressive port scanning or brute force.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                TelemetryRow("Target Subnet", net.subnetCidr ?: "No active Wi-Fi")
                TelemetryRow("Local IPv4", net.localIpv4 ?: "Unavailable")
                TelemetryRow("Gateway", net.gatewayIp ?: "Unavailable")
                TelemetryRow("Max Concurrency", "16 bounded probes")
                TelemetryRow("Timeouts", "280ms ICMP · 180ms TCP")
            }
        }

        if (!net.isWifiConnected) {
            item {
                NoticeBanner(
                    title = "No Wi-Fi Connection",
                    text = "Connect to your authorized Wi-Fi network before launching a local discovery scan.",
                    icon = Icons.Outlined.WifiOff,
                    toneColor = CoralError,
                    containerColor = CoralContainer
                )
            }
        }

        item {
            NocCard(
                containerColor = if (uiState.preferences.scanAuthorized) {
                    MaterialTheme.colorScheme.surface
                } else {
                    NeonCyanContainer
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = uiState.preferences.scanAuthorized,
                        onCheckedChange = onAuthorizeChanged,
                        modifier = Modifier.testTag("scanner_auth_checkbox")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Explicit Network Authorization",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "I confirm this Wi-Fi network belongs to me or I have permission to scan it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartScan,
                        enabled = !progress.isRunning && net.isWifiConnected && uiState.preferences.scanAuthorized,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scanner_start_button")
                    ) {
                        Icon(Icons.Outlined.Radar, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (progress.isRunning) "Scanning..." else "Start Scan")
                    }
                    if (progress.isRunning) {
                        OutlinedButton(
                            onClick = onCancelScan,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("scanner_cancel_button")
                        ) {
                            Icon(Icons.Outlined.Cancel, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        // Progress readout
        item {
            NocCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = progress.statusMessage,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (progress.isRunning) NeonCyan else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { if (progress.totalHosts > 0) fraction else if (progress.isRunning) 0.1f else 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = NeonCyan,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("CHECKED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${progress.scannedHosts}/${progress.totalHosts}", style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("CONFIRMED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${progress.confirmedFound}", style = MaterialTheme.typography.labelMedium, color = EmeraldSignal)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("UNCERTAIN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${progress.uncertainFound}", style = MaterialTheme.typography.labelMedium, color = AmberWarning)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("mDNS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${progress.mdnsFound}", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                    }
                }
            }
        }

        item {
            NoticeBanner(
                title = "Discovery Limitations",
                text = "Android blocks direct ARP table access, devices may ignore ping/TCP probes, and AP isolation can hide neighbors. A missed response never proves a device is absent. MAC addresses are never fabricated.",
                icon = Icons.Outlined.Info,
                toneColor = AmberWarning,
                containerColor = AmberContainer
            )
        }

        item {
            SectionHeader("Live Scan Log")
        }

        if (progress.liveLog.isEmpty()) {
            item {
                NocCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text(
                            text = "No scan output yet. Authorize your network and tap Start Scan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(progress.liveLog) { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = when {
                        line.startsWith("FOUND") -> EmeraldSignal
                        line.startsWith("Scan complete") -> NeonCyan
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}
