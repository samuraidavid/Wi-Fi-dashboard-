package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.network.OuiVendorLookup
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.NetworkTopologyCanvas
import com.example.ui.components.NocCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ShieldRadarUiState

@Composable
fun RadarTopologyScreen(
    uiState: ShieldRadarUiState,
    onDeviceTap: (Long) -> Unit,
    onRefreshRtt: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showOffline by remember { mutableStateOf(true) }
    var selectedDeviceId by remember { mutableStateOf<Long?>(null) }
    val selectedDevice = remember(uiState.devices, selectedDeviceId) {
        uiState.devices.firstOrNull { it.id == selectedDeviceId }
    }
    val rtt = uiState.wifiRttStatus

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NocCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.radar_topology_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonCyan
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Tap any node to inspect its HUD preview or open full details. Placement reflects logical trust state only — never physical direction, distance, or room.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = if (uiState.scanProgress.isRunning) "LIVE SWEEP" else "STATIC",
                        color = if (uiState.scanProgress.isRunning) NeonCyan else TextSecondary,
                        containerColor = if (uiState.scanProgress.isRunning) NeonCyanContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                }

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .testTag("radar_topology_canvas")
                ) {
                    NetworkTopologyCanvas(
                        devices = uiState.devices,
                        gatewayIp = uiState.network.gatewayIp,
                        isScanning = uiState.scanProgress.isRunning,
                        showOffline = showOffline,
                        selectedDeviceId = selectedDeviceId,
                        onDeviceTap = { id -> selectedDeviceId = id }
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendDot("Trusted", EmeraldSignal)
                        LegendDot("Unknown", AmberWarning)
                        LegendDot("Offline", TextSecondary)
                    }
                    FilterChip(
                        selected = showOffline,
                        onClick = { showOffline = !showOffline },
                        label = { Text("Offline") },
                        modifier = Modifier.testTag("radar_toggle_offline_chip")
                    )
                }
            }
        }

        // Selected Node HUD Preview Card
        if (selectedDevice != null) {
            item {
                val vendor = remember(selectedDevice.macAddress) {
                    OuiVendorLookup.lookup(selectedDevice.macAddress)
                }
                NocCard(borderColor = NeonCyan.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(selectedDevice.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${selectedDevice.ipAddress} · MAC: ${selectedDevice.macAddress ?: "Unknown"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ConfidenceBadge(selectedDevice.parsedConfidence)
                    }
                    Spacer(Modifier.height(6.dp))
                    TelemetryRow(
                        "Vendor / MAC Type",
                        when {
                            vendor.isLocallyAdministered -> "Randomized (Private)"
                            vendor.vendorName != null -> vendor.vendorName
                            else -> "Unknown"
                        },
                        monospace = false
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { selectedDeviceId = null }) {
                            Text("Clear")
                        }
                        Button(
                            onClick = { onDeviceTap(selectedDevice.id) },
                            modifier = Modifier.testTag("radar_open_selected_details_btn")
                        ) {
                            Text("Open Details")
                        }
                    }
                }
            }
        }

        // Honest Runtime Wi-Fi RTT Hardware Capability Check
        item {
            NocCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOff,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            "Wi-Fi RTT Positioning Check",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    IconButton(
                        onClick = onRefreshRtt,
                        modifier = Modifier.testTag("rtt_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Re-check Wi-Fi RTT availability",
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                NoticeBanner(
                    text = rtt.summaryMessage,
                    toneColor = AmberWarning,
                    containerColor = AmberContainer
                )
                Spacer(Modifier.height(8.dp))
                TelemetryRow(
                    "FEATURE_WIFI_RTT",
                    if (rtt.featureDeclared) "Declared" else "Unsupported",
                    valueColor = if (rtt.featureDeclared) EmeraldSignal else TextSecondary
                )
                TelemetryRow(
                    "WifiRttManager Available",
                    if (rtt.isManagerAvailable) "Yes" else "No",
                    valueColor = if (rtt.isManagerAvailable) EmeraldSignal else TextSecondary
                )
                TelemetryRow(
                    "RTT Permissions",
                    if (rtt.hasRequiredPermissions) "Granted" else "Not Granted",
                    valueColor = if (rtt.hasRequiredPermissions) EmeraldSignal else AmberWarning
                )
                TelemetryRow(
                    "802.11mc AP Verified",
                    if (rtt.compatibleApDetected) "Yes" else "No",
                    valueColor = if (rtt.compatibleApDetected) EmeraldSignal else TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = rtt.detailNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
