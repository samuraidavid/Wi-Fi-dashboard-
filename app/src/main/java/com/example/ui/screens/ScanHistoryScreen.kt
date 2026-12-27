package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.ScanSessionEntity
import com.example.data.model.ScanRunStatus
import com.example.data.model.ScanTriggerType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.Formatters
import com.example.ui.components.NocCard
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

@Composable
fun ScanHistoryScreen(
    sessions: List<ScanSessionEntity>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (sessions.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.History,
                    title = "No scan history yet",
                    subtitle = "Completed manual scans, monitoring runs, failed attempts, and manual DHCP imports are logged here."
                )
            }
        } else {
            items(sessions, key = { it.id }) { session ->
                val isImport = session.parsedTrigger == ScanTriggerType.MANUAL_IMPORT
                val (badgeColor, badgeBg) = when {
                    isImport -> AmberWarning to AmberContainer
                    session.parsedStatus == ScanRunStatus.SUCCEEDED -> EmeraldSignal to EmeraldContainer
                    session.parsedStatus == ScanRunStatus.RUNNING -> NeonCyan to NeonCyanContainer
                    session.parsedStatus == ScanRunStatus.CANCELLED -> TextSecondary to MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> CoralError to CoralContainer
                }
                val badgeText = if (isImport) "MANUAL IMPORT" else session.parsedStatus.label.uppercase()

                NocCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = session.parsedTrigger.label,
                            style = MaterialTheme.typography.titleMedium
                        )
                        StatusPill(badgeText, badgeColor, badgeBg, showDot = false)
                    }
                    Spacer(Modifier.height(6.dp))
                    TelemetryRow("Started", Formatters.formatTimestamp(session.startedAt))
                    if (!isImport) {
                        TelemetryRow("Duration", Formatters.formatDuration(session.startedAt, session.completedAt))
                        TelemetryRow("Subnet", session.subnetCidr ?: "Unavailable")
                        TelemetryRow("SSID", session.ssid ?: "Hidden / Unavailable", monospace = false)
                        TelemetryRow(
                            "Results",
                            "${session.totalFound} found · ${session.knownCount} known · ${session.unknownCount} unknown (${session.newUnknownCount} new)"
                        )
                        TelemetryRow("Not Responding", session.offlineCount.toString())
                    } else {
                        TelemetryRow("Clients Imported", session.totalFound.toString())
                    }
                    if (!session.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = session.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isImport) AmberWarning else CoralError
                        )
                    }
                }
            }
        }
    }
}
