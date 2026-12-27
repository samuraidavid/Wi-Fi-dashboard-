package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertSensitivityMode
import com.example.data.preferences.AppPreferences
import com.example.ui.components.NocCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.NeonCyan

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    onAlertModeChanged: (AlertSensitivityMode) -> Unit,
    onMonitoringIntervalChanged: (Int) -> Unit,
    onToggleUnknownNotif: (Boolean) -> Unit,
    onToggleStoppedNotif: (Boolean) -> Unit,
    onToggleDisconnectNotif: (Boolean) -> Unit,
    onTogglePermissionNotif: (Boolean) -> Unit,
    onToggleFailureNotif: (Boolean) -> Unit,
    onOpenPermissionsGuide: () -> Unit,
    onOpenAbout: () -> Unit,
    onClearLocalData: (reseedHistorical: Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    var showClearDialog by remember { mutableStateOf(false) }
    var reseedOnClear by remember { mutableStateOf(true) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Local Data?") },
            text = {
                Column {
                    Text("This permanently deletes all scan history, alerts, discovery events, and device records from this device.")
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = reseedOnClear,
                            onCheckedChange = { reseedOnClear = it }
                        )
                        Text(
                            "Keep initial historical records (OPPO-A6s-Pro & Arfan)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearLocalData(reseedOnClear)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError),
                    modifier = Modifier.testTag("settings_confirm_clear_btn")
                ) { Text("Clear Data") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Alert Sensitivity Mode (All 3 user-confirmed options)
        item {
            SectionHeader("Unknown Device Alert Sensitivity")
        }
        item {
            NocCard {
                AlertSensitivityMode.entries.forEachIndexed { idx, mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAlertModeChanged(mode) }
                            .padding(vertical = 6.dp)
                            .testTag("alert_mode_${mode.name.lowercase()}"),
                        verticalAlignment = Alignment.Top
                    ) {
                        RadioButton(
                            selected = preferences.alertSensitivityMode == mode,
                            onClick = { onAlertModeChanged(mode) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (idx < AlertSensitivityMode.entries.lastIndex) {
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }

        // Notification Channels / Toggles
        item {
            SectionHeader("Notification Preferences")
        }
        item {
            NocCard {
                SwitchRow("Unknown device detected", preferences.notifyUnknownDevice, onToggleUnknownNotif, "toggle_notif_unknown")
                SwitchRow("Monitoring stopped unexpectedly", preferences.notifyMonitoringStopped, onToggleStoppedNotif, "toggle_notif_stopped")
                SwitchRow("Wi-Fi network disconnected", preferences.notifyNetworkDisconnected, onToggleDisconnectNotif, "toggle_notif_disconnected")
                SwitchRow("Permission required", preferences.notifyPermissionRequired, onTogglePermissionNotif, "toggle_notif_permission")
                SwitchRow("Scan failure", preferences.notifyScanFailure, onToggleFailureNotif, "toggle_notif_failure")
            }
        }

        // Automatic Monitoring Cadence
        item {
            SectionHeader("Automatic Monitoring Interval")
        }
        item {
            NocCard {
                Text("Target scan interval (foreground service)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60 to "1 min", 300 to "5 min", 900 to "15 min").forEach { (sec, label) ->
                        FilterChip(
                            selected = preferences.monitoringIntervalSeconds == sec,
                            onClick = { onMonitoringIntervalChanged(sec) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("interval_chip_$sec")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                NoticeBanner(
                    text = "Battery & Android 16+ notice: Continuous 1-minute scanning drains extra battery and may be throttled by Doze or OPPO ColorOS battery optimization when the screen is off.",
                    icon = Icons.Outlined.WarningAmber,
                    toneColor = AmberWarning,
                    containerColor = AmberContainer
                )
            }
        }

        // Navigation Links
        item {
            SectionHeader("System & Privacy")
        }
        item {
            NocCard(contentPadding = 4.dp) {
                SettingsNavRow("Permissions Guide", "Review runtime permissions & explanations", Icons.Outlined.Security, onOpenPermissionsGuide, "settings_permissions_link")
                SettingsNavRow("About & Privacy", "Local-only pledge, hardware limits, version", Icons.Outlined.Info, onOpenAbout, "settings_about_link")
            }
        }

        item {
            OutlinedButton(
                onClick = { showClearDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_clear_data_btn")
            ) {
                Icon(Icons.Outlined.DeleteForever, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Clear Local Data")
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = NeonCyan, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
