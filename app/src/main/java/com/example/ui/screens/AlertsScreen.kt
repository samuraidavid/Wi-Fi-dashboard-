package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.local.DeviceAlertEntity
import com.example.data.model.AlertStatus
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.Formatters
import com.example.ui.components.NocCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.TextSecondary

@Composable
fun AlertsScreen(
    alerts: List<DeviceAlertEntity>,
    onApprove: (DeviceAlertEntity) -> Unit,
    onDismiss: (DeviceAlertEntity) -> Unit,
    onInspectDevice: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showResolved by remember { mutableStateOf(false) }
    val visible = remember(alerts, showResolved) {
        if (showResolved) alerts else alerts.filter { it.parsedStatus == AlertStatus.OPEN }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NoticeBanner(
                text = "An unknown device is simply not yet in your trusted list. Shield Radar never classifies a device as malicious or as a person automatically.",
                icon = Icons.Outlined.Info,
                toneColor = NeonCyan,
                containerColor = NeonCyanContainer
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showResolved) "All Alerts (${alerts.size})" else "Open Alerts (${visible.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                FilterChip(
                    selected = showResolved,
                    onClick = { showResolved = !showResolved },
                    label = { Text("Show Resolved") },
                    modifier = Modifier.testTag("alerts_show_resolved_chip")
                )
            }
        }

        if (visible.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.CheckCircle,
                    title = if (showResolved) "No alerts recorded" else "No open unknown-device alerts",
                    subtitle = "When a live scan discovers a device not in your trusted list, it will appear here for review."
                )
            }
        } else {
            items(visible, key = { it.id }) { alert ->
                val isOpen = alert.parsedStatus == AlertStatus.OPEN
                NocCard(
                    borderColor = if (isOpen) AmberWarning.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                ) {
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
                                imageVector = if (isOpen) Icons.Outlined.WarningAmber else Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = if (isOpen) AmberWarning else EmeraldSignal,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        StatusPill(
                            text = alert.parsedStatus.label.uppercase(),
                            color = when (alert.parsedStatus) {
                                AlertStatus.OPEN -> AmberWarning
                                AlertStatus.APPROVED -> EmeraldSignal
                                AlertStatus.DISMISSED -> TextSecondary
                            },
                            containerColor = when (alert.parsedStatus) {
                                AlertStatus.OPEN -> AmberContainer
                                AlertStatus.APPROVED -> EmeraldContainer
                                AlertStatus.DISMISSED -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            showDot = false
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = alert.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ConfidenceBadge(alert.parsedConfidence)
                        Text(
                            text = "First seen: ${Formatters.formatTimestamp(alert.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    if (isOpen) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApprove(alert) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("alert_approve_${alert.id}")
                            ) {
                                Icon(Icons.Outlined.VerifiedUser, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Approve")
                            }
                            OutlinedButton(
                                onClick = { onDismiss(alert) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("alert_dismiss_${alert.id}")
                            ) {
                                Text("Keep Unknown")
                            }
                        }
                    }
                    TextButton(
                        onClick = { onInspectDevice(alert.deviceId) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("View Device Details")
                    }
                }
            }
        }
    }
}
