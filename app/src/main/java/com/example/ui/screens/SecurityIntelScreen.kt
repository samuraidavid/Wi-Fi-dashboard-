package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.network.AdvancedNetworkTelemetry
import com.example.ui.components.Formatters
import com.example.ui.components.NocCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.PostureGauge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryRow
import com.example.ui.components.TelemetryWaveform
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ShieldRadarUiState
import kotlinx.coroutines.delay

@Composable
fun SecurityIntelScreen(
    uiState: ShieldRadarUiState,
    telemetry: AdvancedNetworkTelemetry?,
    onSampleTelemetry: () -> Unit,
    onLockBaseline: () -> Unit,
    onClearBaseline: () -> Unit,
    onBuildJsonExport: () -> String,
    onBuildCsvExport: () -> String,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    // Lightweight foreground-only live telemetry sampler (pauses automatically when screen leaves composition)
    LaunchedEffect(uiState.network.isWifiConnected) {
        if (uiState.network.isWifiConnected) {
            while (true) {
                onSampleTelemetry()
                delay(4000L)
            }
        } else {
            onSampleTelemetry()
        }
    }

    var pendingExportFormat by remember { mutableStateOf("JSON") }
    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val payload = if (pendingExportFormat == "JSON") onBuildJsonExport() else onBuildCsvExport()
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(payload)
                }
            }.onSuccess {
                onShowMessage("Exported local $pendingExportFormat security report.")
            }.onFailure { err ->
                onShowMessage("Export failed: ${err.message ?: "I/O error"}")
            }
        }
    }

    val posture = uiState.postureReport
    val drift = uiState.baselineDrift

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Posture Score Hero
        item {
            NocCard(borderColor = NeonCyan.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    PostureGauge(score = posture.score, ratingLabel = posture.ratingLabel)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Network Posture Score", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Deterministic local score calculated strictly from live device, alert, baseline, and permission states — no black-box AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (posture.deductions.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    posture.deductions.forEach { d ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "• ${d.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberWarning,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${d.points} pts",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = AmberWarning
                            )
                        }
                        Text(
                            "  ${d.reason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
                if (posture.positiveChecks.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    posture.positiveChecks.take(4).forEach { ok ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = EmeraldSignal, modifier = Modifier.size(14.dp))
                            Text(ok, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // Cryptographic SHA-256 Trusted Baseline & Drift Detection
        item {
            SectionHeader("Cryptographic Trusted Baseline")
        }
        item {
            NocCard(
                borderColor = when {
                    !drift.hasBaseline -> MaterialTheme.colorScheme.outline
                    drift.macChangeAlerts.isNotEmpty() -> CoralError.copy(alpha = 0.55f)
                    drift.matchesBaseline -> EmeraldSignal.copy(alpha = 0.45f)
                    else -> AmberWarning.copy(alpha = 0.45f)
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Fingerprint, null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Text("SHA-256 Baseline Integrity", style = MaterialTheme.typography.titleMedium)
                    }
                    val (label, fg, bg) = when {
                        !drift.hasBaseline -> Triple("UNLOCKED", TextSecondary, MaterialTheme.colorScheme.surfaceContainerHigh)
                        drift.macChangeAlerts.isNotEmpty() -> Triple("MAC DRIFT", CoralError, CoralContainer)
                        drift.matchesBaseline -> Triple("VERIFIED", EmeraldSignal, EmeraldContainer)
                        else -> Triple("DRIFT", AmberWarning, AmberContainer)
                    }
                    StatusPill(label, fg, bg, showDot = false)
                }
                Spacer(Modifier.height(8.dp))
                TelemetryRow(
                    "Current Hash",
                    drift.currentHash.take(16) + "…",
                    valueColor = NeonCyan
                )
                TelemetryRow(
                    "Locked Hash",
                    drift.baselineHash?.let { it.take(16) + "…" } ?: "Not locked"
                )
                TelemetryRow(
                    "Locked At",
                    Formatters.formatTimestamp(uiState.preferences.baselineLockedAtEpochMs)
                )
                if (drift.hasBaseline) {
                    TelemetryRow("Added Trusted", drift.addedTrustedIps.size.toString())
                    TelemetryRow("Removed Trusted", drift.removedTrustedIps.size.toString())
                    TelemetryRow("Modified Entries", drift.modifiedTrustedIps.size.toString())
                }
                if (drift.macChangeAlerts.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    drift.macChangeAlerts.forEach { alert ->
                        NoticeBanner(
                            title = "MAC Address Anomaly Indicator",
                            text = alert,
                            icon = Icons.Outlined.WarningAmber,
                            toneColor = CoralError,
                            containerColor = CoralContainer
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onLockBaseline,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("intel_lock_baseline_btn")
                    ) {
                        Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (drift.hasBaseline) "Re-Lock Baseline" else "Lock Baseline")
                    }
                    if (drift.hasBaseline) {
                        OutlinedButton(
                            onClick = onClearBaseline,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("intel_clear_baseline_btn")
                        ) {
                            Icon(Icons.Outlined.LockOpen, contentDescription = "Clear baseline", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Real-Time Radio & Gateway Link Diagnostics
        item {
            SectionHeader("Live Link & Signal Telemetry")
        }
        item {
            NocCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.SignalCellularAlt, null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Text("Wi-Fi Radio Quality (RSSI)", style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(
                        onClick = onSampleTelemetry,
                        modifier = Modifier.testTag("intel_sample_telemetry_btn")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Sample telemetry now", tint = NeonCyan)
                    }
                }

                val rssiValues = telemetry?.samples?.mapNotNull { it.rssiDbm?.toFloat() } ?: emptyList()
                val latencyValues = telemetry?.samples?.mapNotNull { it.gatewayLatencyMs?.toFloat() } ?: emptyList()

                TelemetryWaveform(
                    values = rssiValues,
                    accentColor = NeonCyan,
                    minRange = -95f,
                    maxRange = -25f,
                    unitLabel = "RSSI dBm"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "RSSI: ${telemetry?.rssiDbm?.let { "$it dBm" } ?: "—"} (signal quality only, not distance)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${rssiValues.size} pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text("Gateway Reachability RTT (ms)", style = MaterialTheme.typography.titleSmall)
                TelemetryWaveform(
                    values = latencyValues,
                    accentColor = EmeraldSignal,
                    minRange = 0f,
                    maxRange = (latencyValues.maxOrNull()?.coerceAtLeast(40f) ?: 60f) * 1.15f,
                    unitLabel = "Gateway RTT ms"
                )
                TelemetryRow(
                    "Latest Gateway RTT",
                    telemetry?.lastGatewayLatencyMs?.let { "$it ms" } ?: "Unavailable",
                    valueColor = EmeraldSignal
                )
                TelemetryRow("Wi-Fi Standard", telemetry?.wifiStandardLabel ?: "Sampling…", monospace = false)
                TelemetryRow("Band / Frequency", telemetry?.let { "${it.bandLabel}${it.frequencyMhz?.let { f -> " ($f MHz)" } ?: ""}" } ?: "—")
                TelemetryRow("Link Speed (Tx / Rx)", "${telemetry?.txLinkSpeedMbps ?: telemetry?.linkSpeedMbps ?: "—"} / ${telemetry?.rxLinkSpeedMbps ?: "—"} Mbps")
                TelemetryRow("Interface / MTU", "${telemetry?.interfaceName ?: "—"} · ${telemetry?.mtu?.toString() ?: "—"}")
                TelemetryRow(
                    "DNS Servers",
                    telemetry?.dnsServers?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Unavailable"
                )
                TelemetryRow(
                    "IPv6 Address",
                    if (telemetry?.hasIpv6Address == true) (telemetry.ipv6Preview ?: "Present") else "None detected"
                )
            }
        }

        // Zero-permission SAF Security Report Export
        item {
            SectionHeader("Local Audit Report Export")
        }
        item {
            NocCard {
                Text("Export Signed Inventory Snapshot", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Includes device inventory, offline OUI vendor checks, SHA-256 baseline hash, and posture breakdown. Saved strictly via Android's zero-permission document picker.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            pendingExportFormat = "JSON"
                            createDocLauncher.launch("shield-radar-audit.json")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("intel_export_json_btn")
                    ) {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = {
                            pendingExportFormat = "CSV"
                            createDocLauncher.launch("shield-radar-devices.csv")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("intel_export_csv_btn")
                    ) {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                }
            }
        }

        item {
            NoticeBanner(
                text = "All telemetry waveforms pause automatically when you leave this screen to minimize battery usage. Zero data leaves your device.",
                toneColor = NeonCyan,
                containerColor = NeonCyanContainer
            )
        }
    }
}
