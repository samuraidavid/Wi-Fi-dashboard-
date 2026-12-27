package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DhcpImportResult
import com.example.network.RouterIntegrationCapability
import com.example.network.SubnetCalculator
import com.example.ui.components.NocCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonCyan

@Composable
fun RouterIntegrationScreen(
    capability: RouterIntegrationCapability,
    importPreview: DhcpImportResult?,
    onPreviewJson: (String) -> Unit,
    onPreviewCsv: (String) -> Unit,
    onConfirmImport: () -> Unit,
    onClearPreview: () -> Unit,
    onManualAdd: (name: String, ip: String, mac: String?, lease: String?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    var manualName by remember { mutableStateOf("") }
    var manualIp by remember { mutableStateOf("") }
    var manualMac by remember { mutableStateOf("") }
    var manualLease by remember { mutableStateOf("") }
    var manualError by remember { mutableStateOf<String?>(null) }

    var pendingFileMode by remember { mutableStateOf("JSON") }
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull().orEmpty()
            if (pendingFileMode == "JSON") {
                onPreviewJson(text)
            } else {
                onPreviewCsv(text)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NocCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Router, null, tint = NeonCyan, modifier = Modifier.size(24.dp))
                    Column {
                        Text(capability.routerModel, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Modular RouterIntegration Interface",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                NoticeBanner(
                    title = "Automatic API Not Available",
                    text = capability.userNotice,
                    icon = Icons.Outlined.WarningAmber,
                    toneColor = AmberWarning,
                    containerColor = AmberContainer
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = capability.supportedProtocolsSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Manual imports are always labeled as Manual DHCP Import and never reported as live router scans. Shield Radar never scrapes router login pages or stores admin passwords.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Import JSON / CSV via zero-permission Android SAF OpenDocument
        item {
            NocCard {
                Text("Import DHCP Client File", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Select a local .json or .csv file using Android's zero-permission file picker.",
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
                            pendingFileMode = "JSON"
                            docPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("router_import_json_btn")
                    ) {
                        Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                    OutlinedButton(
                        onClick = {
                            pendingFileMode = "CSV"
                            docPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("router_import_csv_btn")
                    ) {
                        Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import CSV")
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Expected JSON keys: name/hostname, ip/ipAddress, mac/macAddress (optional), lease (optional).\n" +
                        "Expected CSV columns: name,ip,mac,lease",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Validation preview card
        if (importPreview != null) {
            item {
                NocCard(borderColor = NeonCyan.copy(alpha = 0.5f)) {
                    Text(
                        "Import Preview (${importPreview.sourceLabel})",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                    Spacer(Modifier.height(6.dp))
                    TelemetryRow(
                        "Valid Entries",
                        importPreview.validEntries.size.toString(),
                        valueColor = EmeraldSignal
                    )
                    TelemetryRow(
                        "Warnings / Skipped",
                        importPreview.warnings.size.toString(),
                        valueColor = if (importPreview.warnings.isNotEmpty()) AmberWarning else EmeraldSignal
                    )
                    importPreview.warnings.take(4).forEach { warn ->
                        Text(
                            text = "• $warn",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onConfirmImport,
                            enabled = importPreview.validEntries.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("router_confirm_import_btn")
                        ) {
                            Text("Save ${importPreview.validEntries.size} Entry(s)")
                        }
                        TextButton(onClick = onClearPreview) {
                            Text("Discard")
                        }
                    }
                }
            }
        }

        // Manual Entry Form
        item {
            NocCard {
                Text("Manual DHCP Client Entry", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualName,
                    onValueChange = { manualName = it },
                    label = { Text("Client Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_entry_name")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = {
                        manualIp = it
                        manualError = null
                    },
                    label = { Text("IPv4 Address (required)") },
                    placeholder = { Text("192.168.0.105") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_entry_ip")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualMac,
                    onValueChange = { manualMac = it },
                    label = { Text("MAC Address (optional)") },
                    placeholder = { Text("Leave blank if unknown") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_entry_mac")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualLease,
                    onValueChange = { manualLease = it },
                    label = { Text("Lease Time (optional)") },
                    placeholder = { Text("e.g., 01:45:00") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_entry_lease")
                )
                if (manualError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(manualError!!, style = MaterialTheme.typography.bodySmall, color = CoralError)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (!SubnetCalculator.isValidIpv4(manualIp)) {
                            manualError = "Please enter a valid IPv4 address (e.g., 192.168.0.105)."
                        } else {
                            onManualAdd(manualName, manualIp, manualMac, manualLease)
                            manualName = ""
                            manualIp = ""
                            manualMac = ""
                            manualLease = ""
                            manualError = null
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("manual_entry_save_btn")
                ) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add Manual Record")
                }
            }
        }

        item {
            SectionHeader("How to Read TP-Link TL-WR840N V5 DHCP List")
        }
        item {
            NocCard {
                capability.manualExportSteps.forEachIndexed { idx, step ->
                    Text(
                        text = "${idx + 1}. $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (idx < capability.manualExportSteps.lastIndex) {
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}
