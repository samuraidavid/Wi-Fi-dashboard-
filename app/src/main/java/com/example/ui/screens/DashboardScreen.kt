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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DashboardStatus
import com.example.ui.components.Formatters
import com.example.ui.components.KpiTile
import com.example.ui.components.NocCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.ShieldRadarUiState

@Composable
fun DashboardScreen(
    uiState: ShieldRadarUiState,
    onAuthorizeChanged: (Boolean) -> Unit,
    onScanClick: () -> Unit,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToDevices: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToRouter: () -> Unit,
    onNavigateToPermissions: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToIntel: () -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val net = uiState.network
    val statusBadge = when (uiState.dashboardStatus) {
        is DashboardStatus.Connected -> Triple("CONNECTED", EmeraldSignal, EmeraldContainer)
        is DashboardStatus.Scanning -> Triple("SCANNING", NeonCyan, NeonCyanContainer)
        is DashboardStatus.ScanFailed -> Triple("SCAN FAILED", CoralError, CoralContainer)
        is DashboardStatus.PermissionRequired -> Triple("PERMISSION REQUIRED", AmberWarning, AmberContainer)
        is DashboardStatus.NoWifiConnection -> Triple("NO WI-FI CONNECTION", CoralError, CoralContainer)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary Network Status Hero Card
        item {
            NocCard(borderColor = statusBadge.second.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (net.isWifiConnected) Icons.Outlined.Wifi else Icons.Outlined.WifiOff,
                            contentDescription = "Wi-Fi status",
                            tint = statusBadge.second,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = net.ssid ?: when {
                                !net.isWifiConnected -> "Not connected to Wi-Fi"
                                net.isSsidPermissionRestricted -> "SSID hidden (permission)"
                                else -> "Connected Wi-Fi"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    StatusPill(
                        text = statusBadge.first,
                        color = statusBadge.second,
                        containerColor = statusBadge.third
                    )
                }

                Spacer(Modifier.height(12.dp))
                TelemetryRow("Local IPv4", net.localIpv4 ?: "Unavailable")
                TelemetryRow("Gateway IP", net.gatewayIp ?: "Unavailable")
                TelemetryRow("Subnet (CIDR)", net.subnetCidr ?: "Unavailable")
                TelemetryRow("Band / Frequency", Formatters.formatFrequency(net.frequencyMhz))
                TelemetryRow(
                    "Last Successful Scan",
                    Formatters.formatTimestamp(uiState.lastSuccessfulScan?.completedAt)
                )
                if (uiState.dashboardStatus is DashboardStatus.Scanning) {
                    TelemetryRow(
                        "Progress",
                        "${uiState.dashboardStatus.scanned} / ${uiState.dashboardStatus.total} hosts",
                        valueColor = NeonCyan
                    )
                }
                if (uiState.dashboardStatus is DashboardStatus.ScanFailed) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = uiState.dashboardStatus.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralError
                    )
                }
            }
        }

        // Inline Authorization Banner (non-blocking first-launch prompt)
        if (!uiState.preferences.scanAuthorized) {
            item {
                NoticeBanner(
                    title = "Authorization Required Before Scanning",
                    text = "Shield Radar monitors only Wi-Fi networks you own or are explicitly authorized to inspect. No data leaves your device.",
                    icon = Icons.Outlined.Security,
                    toneColor = NeonCyan,
                    containerColor = NeonCyanContainer,
                    action = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = uiState.preferences.scanAuthorized,
                                onCheckedChange = onAuthorizeChanged,
                                modifier = Modifier.testTag("dashboard_auth_checkbox")
                            )
                            Text(
                                text = "I own or am authorized to monitor this Wi-Fi network.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
            }
        }

        // Inline Permission Prompt Banner
        if (uiState.dashboardStatus is DashboardStatus.PermissionRequired) {
            item {
                NoticeBanner(
                    title = "Permissions Needed for Full Visibility",
                    text = "Missing: ${uiState.dashboardStatus.missingPermissions.joinToString(", ")}. SSID reading, Wi-Fi RTT checks, and alert notifications need explicit consent.",
                    icon = Icons.Outlined.WarningAmber,
                    toneColor = AmberWarning,
                    containerColor = AmberContainer,
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRequestPermissions,
                                modifier = Modifier.testTag("dashboard_grant_permissions_btn")
                            ) {
                                Text("Grant Permissions")
                            }
                            TextButton(onClick = onNavigateToPermissions) {
                                Text("Why?")
                            }
                        }
                    }
                )
            }
        }

        // Unexpected monitoring stop warning
        if (uiState.monitoring.stoppedUnexpectedly && !uiState.monitoring.isActive) {
            item {
                NoticeBanner(
                    title = "Monitoring Stopped Unexpectedly",
                    text = "Android OS stopped the background monitoring service. Tap Start Monitoring to resume or check battery optimization settings.",
                    icon = Icons.Outlined.WarningAmber,
                    toneColor = CoralError,
                    containerColor = CoralContainer
                )
            }
        }

        // Primary Actions: Scan + Monitoring
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (uiState.scanProgress.isRunning) {
                            onNavigateToScanner()
                        } else {
                            onScanClick()
                        }
                    },
                    enabled = net.isWifiConnected && uiState.preferences.scanAuthorized,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dashboard_scan_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Radar,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (uiState.scanProgress.isRunning) "View Scan" else "Scan Now")
                }

                OutlinedButton(
                    onClick = {
                        if (uiState.monitoring.isActive) onStopMonitoring() else onStartMonitoring()
                    },
                    enabled = uiState.monitoring.isActive || (net.isWifiConnected && uiState.preferences.scanAuthorized),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (uiState.monitoring.isActive) CoralError else EmeraldSignal
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dashboard_monitoring_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (uiState.monitoring.isActive) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.monitoring.isActive) "Stop Monitor" else "Monitor")
                }
            }
        }

        // Live KPI Grid (strictly from real Room DB records — never fabricated)
        item {
            SectionHeader("Inventory Snapshot")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiTile(
                        label = "Total Records",
                        value = uiState.totalDeviceCount.toString(),
                        accent = NeonCyan,
                        icon = Icons.Outlined.DevicesOther,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToDevices
                    )
                    KpiTile(
                        label = "Known (Trusted)",
                        value = uiState.knownCount.toString(),
                        accent = EmeraldSignal,
                        icon = Icons.Outlined.VerifiedUser,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToDevices
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiTile(
                        label = "Unknown",
                        value = uiState.unknownCount.toString(),
                        accent = AmberWarning,
                        icon = Icons.Outlined.WarningAmber,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToDevices
                    )
                    KpiTile(
                        label = "Offline / Unverified",
                        value = uiState.offlineCount.toString(),
                        accent = TextSecondary,
                        icon = Icons.Outlined.WifiOff,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToDevices
                    )
                }
                KpiTile(
                    label = "New Device Alerts (Open)",
                    value = uiState.openAlertCount.toString(),
                    accent = if (uiState.openAlertCount > 0) CoralError else EmeraldSignal,
                    icon = Icons.Outlined.NotificationsActive,
                    onClick = onNavigateToAlerts
                )
            }
        }

        // Security Intel & Posture Shortcut Card
        item {
            val posture = uiState.postureReport
            val drift = uiState.baselineDrift
            val postureAccent = when {
                posture.score >= 90 -> EmeraldSignal
                posture.score >= 70 -> NeonCyan
                posture.score >= 45 -> AmberWarning
                else -> CoralError
            }
            NocCard(
                modifier = Modifier.testTag("dashboard_intel_card"),
                borderColor = postureAccent.copy(alpha = 0.4f),
                onClick = onNavigateToIntel
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Shield, null, tint = postureAccent, modifier = Modifier.size(24.dp))
                        Column {
                            Text("Security Intel & Telemetry", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = buildString {
                                    append("Posture ${posture.score}/100")
                                    append(" · ")
                                    append(
                                        when {
                                            !drift.hasBaseline -> "Baseline unlocked"
                                            drift.macChangeAlerts.isNotEmpty() -> "MAC drift alert"
                                            drift.matchesBaseline -> "SHA-256 verified"
                                            else -> "Baseline drift"
                                        }
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        text = posture.ratingLabel,
                        color = postureAccent,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        showDot = false
                    )
                }
            }
        }

        // Monitoring Status Card
        item {
            NocCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Automatic Monitoring", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        text = if (uiState.monitoring.isActive) "ACTIVE" else "STOPPED",
                        color = if (uiState.monitoring.isActive) EmeraldSignal else TextSecondary,
                        containerColor = if (uiState.monitoring.isActive) EmeraldContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                }
                Spacer(Modifier.height(6.dp))
                TelemetryRow("Status", uiState.monitoring.statusText, monospace = false)
                TelemetryRow("Last Monitor Scan", Formatters.formatTimestamp(uiState.monitoring.lastScanEpochMs))
                TelemetryRow("Next Est. Scan", Formatters.formatTimestamp(uiState.monitoring.nextScanEpochMs))
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Battery notice: Continuous 1-minute foreground scanning uses extra battery and may be delayed by Android 16+ Doze or OEM optimization.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Quick Tools Navigation (secondary screens)
        item {
            SectionHeader("Tools & System")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickLinkCard(
                    title = "Router Integration (TP-Link TL-WR840N V5)",
                    subtitle = "Manual DHCP client import (JSON / CSV / Entry)",
                    icon = Icons.Outlined.Router,
                    testTag = "dashboard_router_link",
                    onClick = onNavigateToRouter
                )
                QuickLinkCard(
                    title = "Scan History & Import Logs",
                    subtitle = "${uiState.scanSessions.size} recorded session(s)",
                    icon = Icons.Outlined.History,
                    testTag = "dashboard_history_link",
                    onClick = onNavigateToHistory
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NocCard(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_settings_link"),
                        onClick = onNavigateToSettings,
                        contentPadding = 12.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Settings, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                            Text("Settings", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    NocCard(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_about_link"),
                        onClick = onNavigateToAbout,
                        contentPadding = 12.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Info, null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                            Text("About & Privacy", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }

        // Honest disclaimer footer
        item {
            Text(
                text = "A connected Wi-Fi device is not necessarily a person. Historical records (OPPO-A6s-Pro, Arfan) remain marked Offline until confirmed by a live scan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun QuickLinkCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    NocCard(
        modifier = Modifier.testTag(testTag),
        contentPadding = 14.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NeonCyan,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
