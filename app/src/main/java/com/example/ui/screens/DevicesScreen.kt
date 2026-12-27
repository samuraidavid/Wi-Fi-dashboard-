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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.local.DeviceEntity
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.Formatters
import com.example.ui.components.NocCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TextSecondary

private enum class DeviceFilter(val label: String) {
    ALL("All"),
    ONLINE("Online"),
    OFFLINE("Offline"),
    TRUSTED("Trusted"),
    UNKNOWN("Unknown")
}

@Composable
fun DevicesScreen(
    devices: List<DeviceEntity>,
    onDeviceClick: (Long) -> Unit,
    onToggleTrusted: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(DeviceFilter.ALL) }

    val filtered = remember(devices, query, filter) {
        devices.filter { d ->
            val matchesFilter = when (filter) {
                DeviceFilter.ALL -> true
                DeviceFilter.ONLINE -> d.isOnline
                DeviceFilter.OFFLINE -> !d.isOnline
                DeviceFilter.TRUSTED -> d.isTrusted
                DeviceFilter.UNKNOWN -> !d.isTrusted
            }
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                d.displayName.lowercase().contains(q) ||
                d.ipAddress.contains(q) ||
                (d.macAddress?.lowercase()?.contains(q) == true)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search name, IP, or MAC") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("devices_search_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DeviceFilter.entries) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) },
                        modifier = Modifier.testTag("devices_filter_${f.name.lowercase()}")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.DevicesOther,
                    title = "No matching devices",
                    subtitle = "Run a network scan or import a DHCP client list to populate inventory records."
                )
            }
        } else {
            items(filtered, key = { it.id }) { device ->
                DeviceInventoryRow(
                    device = device,
                    onClick = { onDeviceClick(device.id) },
                    onToggleTrusted = { onToggleTrusted(device.id, !device.isTrusted) }
                )
            }
        }
    }
}

@Composable
private fun DeviceInventoryRow(
    device: DeviceEntity,
    onClick: () -> Unit,
    onToggleTrusted: () -> Unit
) {
    NocCard(
        modifier = Modifier.testTag("device_card_${device.id}"),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (device.isTrusted) Icons.Outlined.VerifiedUser else Icons.Outlined.WarningAmber,
                    contentDescription = if (device.isTrusted) "Trusted device" else "Unknown device",
                    tint = if (device.isTrusted) EmeraldSignal else AmberWarning,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${device.ipAddress} · MAC: ${device.macAddress ?: "Unknown"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusPill(
                text = if (device.isOnline) "ONLINE" else "OFFLINE",
                color = if (device.isOnline) EmeraldSignal else TextSecondary,
                containerColor = if (device.isOnline) EmeraldContainer else MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConfidenceBadge(device.parsedConfidence)
                StatusPill(
                    text = if (device.isTrusted) "TRUSTED" else "UNKNOWN",
                    color = if (device.isTrusted) EmeraldSignal else AmberWarning,
                    containerColor = if (device.isTrusted) EmeraldContainer else AmberContainer,
                    showDot = false
                )
            }
            TextButton(
                onClick = onToggleTrusted,
                modifier = Modifier.testTag("device_trust_toggle_${device.id}")
            ) {
                Text(if (device.isTrusted) "Mark Unknown" else "Mark Trusted")
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = buildString {
                append(device.parsedMethod.label)
                if (device.isHistoricalSeed && device.lastSeenAt == null) {
                    append(" · Historical record (not yet verified live)")
                } else {
                    append(" · Last seen: ${Formatters.formatTimestamp(device.lastSeenAt)}")
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
