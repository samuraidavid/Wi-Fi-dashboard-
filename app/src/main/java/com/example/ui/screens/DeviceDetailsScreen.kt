package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.DeviceEntity
import com.example.data.local.DiscoveryEventEntity
import com.example.network.OuiVendorLookup
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.Formatters
import com.example.ui.components.NocCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextSecondary

@Composable
fun DeviceDetailsScreen(
    device: DeviceEntity?,
    events: List<DiscoveryEventEntity>,
    onBack: () -> Unit,
    onToggleTrusted: (Boolean) -> Unit,
    onRename: (String) -> Unit,
    onSaveNotes: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    gatewayIp: String? = null
) {
    BackHandler { onBack() }

    if (device == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Outlined.WarningAmber,
                title = "Device not found",
                subtitle = "This device record may have been removed from the local database.",
                action = { Button(onClick = onBack) { Text("Back") } }
            )
        }
        return
    }

    var notesDraft by remember(device.id) { mutableStateOf(device.notes) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(device.notes) {
        notesDraft = device.notes
    }

    if (showRenameDialog) {
        var nameInput by remember { mutableStateOf(device.displayName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Device") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text("Device name") },
                    modifier = Modifier.testTag("rename_device_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank()) onRename(nameInput)
                        showRenameDialog = false
                    },
                    modifier = Modifier.testTag("rename_confirm_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Remove Device?") },
            text = {
                Text("Remove ${device.displayName} (${device.ipAddress}) and its discovery history from local storage?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onRemove()
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError),
                    modifier = Modifier.testTag("delete_device_confirm_btn")
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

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
                        Text(device.displayName, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                text = if (device.isOnline) "ONLINE" else "OFFLINE",
                                color = if (device.isOnline) EmeraldSignal else TextSecondary,
                                containerColor = if (device.isOnline) EmeraldContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            StatusPill(
                                text = if (device.isTrusted) "TRUSTED" else "UNKNOWN",
                                color = if (device.isTrusted) EmeraldSignal else AmberWarning,
                                containerColor = if (device.isTrusted) EmeraldContainer else AmberContainer,
                                showDot = false
                            )
                            ConfidenceBadge(device.parsedConfidence)
                        }
                    }
                    IconButton(
                        onClick = { showRenameDialog = true },
                        modifier = Modifier.testTag("device_rename_button")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Rename device")
                    }
                }

                Spacer(Modifier.height(14.dp))
                TelemetryRow("IP Address", device.ipAddress)
                TelemetryRow("MAC Address", device.macAddress ?: "Unknown (not available)")
                TelemetryRow("Source", device.parsedSource.label, monospace = false)
                TelemetryRow("Discovery Method", device.parsedMethod.label, monospace = false)
                TelemetryRow("First Discovered", Formatters.formatTimestamp(device.firstDiscoveredAt))
                TelemetryRow(
                    "Last Seen",
                    if (device.lastSeenAt != null) Formatters.formatTimestamp(device.lastSeenAt) else "Never verified live"
                )
                TelemetryRow("Missed Scans", device.missedScanCount.toString())

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onToggleTrusted(!device.isTrusted) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("details_trust_button")
                    ) {
                        Icon(
                            imageVector = if (device.isTrusted) Icons.Outlined.WarningAmber else Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (device.isTrusted) "Mark Unknown" else "Mark Trusted")
                    }
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("details_delete_button")
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Remove device", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        item {
            val vendorInfo = remember(device.macAddress) {
                OuiVendorLookup.lookup(device.macAddress)
            }
            val evidenceHints = remember(device, gatewayIp) {
                OuiVendorLookup.inferEvidenceHints(
                    displayName = device.displayName,
                    ipAddress = device.ipAddress,
                    gatewayIp = gatewayIp,
                    macAddress = device.macAddress,
                    methodLabel = device.parsedMethod.label,
                    notes = device.notes
                )
            }
            NocCard {
                Text("Hardware & Evidence Fingerprint", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                TelemetryRow(
                    "Offline OUI Vendor",
                    when {
                        vendorInfo.isLocallyAdministered -> "Randomized / Private MAC"
                        vendorInfo.vendorName != null -> vendorInfo.vendorName
                        else -> "Unknown"
                    },
                    valueColor = when {
                        vendorInfo.isLocallyAdministered -> AmberWarning
                        vendorInfo.vendorName != null -> NeonCyan
                        else -> TextSecondary
                    },
                    monospace = false
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = vendorInfo.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (evidenceHints.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    evidenceHints.forEach { hint ->
                        Text(
                            text = "• $hint",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeonCyan
                        )
                    }
                }
            }
        }

        item {
            NocCard {
                Text("Owner Notes", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = { notesDraft = it },
                    placeholder = { Text("Add context (e.g., family tablet, smart TV)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_notes_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onSaveNotes(notesDraft) },
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("device_save_notes_button")
                ) {
                    Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Notes")
                }
            }
        }

        item {
            SectionHeader("Discovery History (${events.size})")
        }

        if (events.isEmpty()) {
            item {
                NocCard {
                    Text(
                        "No discovery events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(events, key = { it.id }) { event ->
                NocCard(contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            Formatters.formatTimestamp(event.timestamp),
                            style = MaterialTheme.typography.labelMedium
                        )
                        ConfidenceBadge(event.parsedConfidence)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = event.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
