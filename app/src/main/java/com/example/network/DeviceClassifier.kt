package com.example.network

import com.example.data.local.DeviceAlertEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.DiscoveryEventEntity
import com.example.data.model.AlertSensitivityMode
import com.example.data.model.AlertStatus
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DeviceSource
import com.example.data.model.DiscoveredHost

/**
 * Pure, testable classification engine that reconciles discovered hosts against stored devices
 * and applies alert sensitivity + deduplication rules.
 */
object DeviceClassifier {

    data class ReconciliationResult(
        val devicesToInsert: List<Pair<DiscoveredHost, DeviceEntity>>,
        val devicesToUpdate: List<DeviceEntity>,
        val discoveryEvents: List<DiscoveryEventEntity>,
        val newlyDiscoveredUnknownIps: Set<String>,
        val offlineMarkedDevices: List<DeviceEntity>,
        val totalFound: Int,
        val knownOnlineCount: Int,
        val unknownOnlineCount: Int
    )

    fun reconcile(
        existingDevices: List<DeviceEntity>,
        discoveredHosts: List<DiscoveredHost>,
        scanSessionId: Long?,
        nowEpochMs: Long
    ): ReconciliationResult {
        val byIp = existingDevices.associateBy { it.ipAddress }
        val discoveredByIp = discoveredHosts.associateBy { it.ipAddress }

        val toInsert = mutableListOf<Pair<DiscoveredHost, DeviceEntity>>()
        val toUpdate = mutableListOf<DeviceEntity>()
        val events = mutableListOf<DiscoveryEventEntity>()
        val newUnknownIps = mutableSetOf<String>()
        val offlineMarked = mutableListOf<DeviceEntity>()

        var knownOnline = 0
        var unknownOnline = 0

        for (host in discoveredByIp.values) {
            val existing = byIp[host.ipAddress]
            if (existing != null) {
                val resolvedName = if (
                    !host.hostName.isNullOrBlank() &&
                    existing.displayName.startsWith("Device ")
                ) {
                    host.hostName
                } else {
                    existing.displayName
                }
                val updatedMac = existing.macAddress ?: SubnetCalculator.normalizeMac(host.macAddress)
                val updated = existing.copy(
                    displayName = resolvedName,
                    macAddress = updatedMac,
                    isOnline = true,
                    isHistoricalSeed = false,
                    lastSeenAt = nowEpochMs,
                    lastDiscoveryMethod = host.method.name,
                    confidenceLevel = host.confidenceLevel.name,
                    source = DeviceSource.LIVE_SCAN.name,
                    missedScanCount = 0
                )
                toUpdate.add(updated)
                if (updated.isTrusted) knownOnline++ else unknownOnline++

                events.add(
                    DiscoveryEventEntity(
                        deviceId = existing.id,
                        scanSessionId = scanSessionId,
                        timestamp = nowEpochMs,
                        ipAddress = host.ipAddress,
                        method = host.method.name,
                        confidenceLevel = host.confidenceLevel.name,
                        wasOnline = true,
                        details = buildEventDetail(host)
                    )
                )
            } else {
                val fallbackName = host.hostName?.takeIf { it.isNotBlank() }
                    ?: "Device ${host.ipAddress.substringAfterLast('.')}"
                val newEntity = DeviceEntity(
                    displayName = fallbackName,
                    ipAddress = host.ipAddress,
                    macAddress = SubnetCalculator.normalizeMac(host.macAddress),
                    isTrusted = false,
                    isOnline = true,
                    isHistoricalSeed = false,
                    firstDiscoveredAt = nowEpochMs,
                    lastSeenAt = nowEpochMs,
                    lastDiscoveryMethod = host.method.name,
                    confidenceLevel = host.confidenceLevel.name,
                    source = DeviceSource.LIVE_SCAN.name,
                    notes = "",
                    missedScanCount = 0
                )
                toInsert.add(host to newEntity)
                newUnknownIps.add(host.ipAddress)
                unknownOnline++
            }
        }

        // Devices not responding in this scan are marked offline honestly (never proven absent).
        for (existing in existingDevices) {
            if (existing.ipAddress !in discoveredByIp) {
                val wasOnline = existing.isOnline
                val updated = existing.copy(
                    isOnline = false,
                    missedScanCount = existing.missedScanCount + 1
                )
                toUpdate.add(updated)
                offlineMarked.add(updated)
                if (wasOnline) {
                    events.add(
                        DiscoveryEventEntity(
                            deviceId = existing.id,
                            scanSessionId = scanSessionId,
                            timestamp = nowEpochMs,
                            ipAddress = existing.ipAddress,
                            method = existing.lastDiscoveryMethod,
                            confidenceLevel = ConfidenceLevel.UNCERTAIN.name,
                            wasOnline = false,
                            details = "No response during scan. Note: A missed probe does not prove physical absence."
                        )
                    )
                }
            }
        }

        return ReconciliationResult(
            devicesToInsert = toInsert,
            devicesToUpdate = toUpdate,
            discoveryEvents = events,
            newlyDiscoveredUnknownIps = newUnknownIps,
            offlineMarkedDevices = offlineMarked,
            totalFound = discoveredByIp.size,
            knownOnlineCount = knownOnline,
            unknownOnlineCount = unknownOnline
        )
    }

    /**
     * Evaluates whether a newly discovered unknown device should post a push notification
     * under the user's selected [AlertSensitivityMode], preventing duplicate alerts.
     */
    fun shouldCreateAlert(
        device: DeviceEntity,
        hasExistingOpenAlert: Boolean
    ): Boolean {
        if (device.isTrusted) return false
        if (hasExistingOpenAlert) return false
        return true
    }

    fun shouldSendSystemNotification(
        mode: AlertSensitivityMode,
        confidence: ConfidenceLevel,
        notifyUnknownEnabled: Boolean,
        existingOpenAlertNotifiedAt: Long?
    ): Boolean {
        if (!notifyUnknownEnabled) return false
        if (existingOpenAlertNotifiedAt != null) return false
        return when (mode) {
            AlertSensitivityMode.CONFIRMED_ONLY ->
                confidence == ConfidenceLevel.CONFIRMED || confidence == ConfidenceLevel.LIKELY
            AlertSensitivityMode.ALL_DISCOVERIES -> true
            AlertSensitivityMode.BADGE_ONLY -> false
        }
    }

    fun buildAlertEntity(device: DeviceEntity, nowEpochMs: Long, notifiedAt: Long?): DeviceAlertEntity {
        val conf = device.parsedConfidence
        val macLabel = device.macAddress ?: "Unavailable"
        return DeviceAlertEntity(
            deviceId = device.id,
            ipAddress = device.ipAddress,
            title = "Unknown device detected: ${device.displayName}",
            message = "IP ${device.ipAddress} · MAC: $macLabel · Confidence: ${conf.label}. Review and approve or keep unknown.",
            confidenceLevel = conf.name,
            createdAt = nowEpochMs,
            status = AlertStatus.OPEN.name,
            notifiedAt = notifiedAt
        )
    }

    fun buildEventDetail(host: DiscoveredHost): String {
        val parts = mutableListOf<String>()
        parts.add(host.method.label)
        host.latencyMs?.let { parts.add("${it}ms") }
        if (host.openProbePorts.isNotEmpty()) {
            parts.add("TCP ports ${host.openProbePorts.joinToString(",")}")
        }
        if (host.detail.isNotBlank()) {
            parts.add(host.detail)
        }
        return parts.joinToString(" · ")
    }
}
