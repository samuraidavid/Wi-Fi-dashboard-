package com.example.data.repository

import com.example.data.local.DeviceAlertEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.DiscoveryEventEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.local.ShieldRadarDao
import com.example.data.local.ShieldRadarDatabase
import com.example.data.model.AlertStatus
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DeviceSource
import com.example.data.model.DhcpClientEntry
import com.example.data.model.DiscoveredHost
import com.example.data.model.DiscoveryMethod
import com.example.data.model.NetworkSnapshot
import com.example.data.model.ScanProgress
import com.example.data.model.ScanRunStatus
import com.example.data.model.ScanTriggerType
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.SettingsRepository
import com.example.network.DeviceClassifier
import com.example.network.SubnetCalculator
import com.example.network.SubnetScanner
import com.example.service.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class ShieldRadarRepository(
    private val dao: ShieldRadarDao,
    private val settingsRepository: SettingsRepository,
    private val scanner: SubnetScanner,
    private val notificationHelper: NotificationHelper
) {

    val devicesFlow: Flow<List<DeviceEntity>> = dao.observeAllDevices()
    val scanSessionsFlow: Flow<List<ScanSessionEntity>> = dao.observeScanSessions()
    val lastSuccessfulScanFlow: Flow<ScanSessionEntity?> = dao.observeLastSuccessfulScan()
    val allAlertsFlow: Flow<List<DeviceAlertEntity>> = dao.observeAllAlerts()
    val openAlertsFlow: Flow<List<DeviceAlertEntity>> = dao.observeOpenAlerts()

    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    private val _lastScanError = MutableStateFlow<String?>(null)
    val lastScanError: StateFlow<String?> = _lastScanError.asStateFlow()

    fun observeDevice(id: Long): Flow<DeviceEntity?> = dao.observeDeviceById(id)

    fun observeEventsForDevice(id: Long): Flow<List<DiscoveryEventEntity>> =
        dao.observeEventsForDevice(id)

    suspend fun runScan(
        snapshot: NetworkSnapshot,
        triggerType: ScanTriggerType
    ): Result<ScanSessionEntity> {
        val prefs = settingsRepository.preferencesFlow.first()
        if (!prefs.scanAuthorized) {
            val msg = "Explicit network authorization is required before scanning."
            _lastScanError.value = msg
            return Result.failure(SecurityException(msg))
        }

        if (!snapshot.isWifiConnected || snapshot.localIpv4 == null) {
            val now = System.currentTimeMillis()
            val failed = ScanSessionEntity(
                startedAt = now,
                completedAt = now,
                triggerType = triggerType.name,
                status = ScanRunStatus.NO_WIFI.name,
                errorMessage = "No active Wi-Fi connection detected."
            )
            dao.insertScanSession(failed)
            _lastScanError.value = failed.errorMessage
            if (prefs.notifyNetworkDisconnected) {
                notificationHelper.notifyNetworkDisconnected()
            }
            return Result.failure(IllegalStateException(failed.errorMessage))
        }

        _lastScanError.value = null
        val startedAt = System.currentTimeMillis()
        val sessionId = dao.insertScanSession(
            ScanSessionEntity(
                startedAt = startedAt,
                triggerType = triggerType.name,
                status = ScanRunStatus.RUNNING.name,
                ssid = snapshot.ssid,
                subnetCidr = snapshot.subnetCidr,
                gatewayIp = snapshot.gatewayIp
            )
        )

        _scanProgress.value = ScanProgress(
            isRunning = true,
            statusMessage = "Preparing authorized scan on ${snapshot.subnetCidr ?: snapshot.localIpv4}"
        )

        return try {
            val result = scanner.scanSubnet(snapshot) { progress ->
                _scanProgress.value = progress
            }

            result.fold(
                onSuccess = { hosts ->
                    val completed = persistScanResults(
                        sessionId = sessionId,
                        startedAt = startedAt,
                        snapshot = snapshot,
                        triggerType = triggerType,
                        discoveredHosts = hosts,
                        prefs = prefs
                    )
                    _scanProgress.value = _scanProgress.value.copy(
                        isRunning = false,
                        currentTargetIp = null,
                        statusMessage = "Scan complete · ${completed.totalFound} reachable host(s)"
                    )
                    Result.success(completed)
                },
                onFailure = { err ->
                    val msg = err.message ?: "Scan failed due to a network error."
                    val failed = ScanSessionEntity(
                        id = sessionId,
                        startedAt = startedAt,
                        completedAt = System.currentTimeMillis(),
                        triggerType = triggerType.name,
                        status = ScanRunStatus.FAILED.name,
                        ssid = snapshot.ssid,
                        subnetCidr = snapshot.subnetCidr,
                        gatewayIp = snapshot.gatewayIp,
                        errorMessage = msg
                    )
                    dao.updateScanSession(failed)
                    _lastScanError.value = msg
                    _scanProgress.value = _scanProgress.value.copy(
                        isRunning = false,
                        statusMessage = "Scan failed: $msg"
                    )
                    if (prefs.notifyScanFailure) {
                        notificationHelper.notifyScanFailure(msg)
                    }
                    Result.failure(err)
                }
            )
        } catch (ce: CancellationException) {
            dao.updateScanSession(
                ScanSessionEntity(
                    id = sessionId,
                    startedAt = startedAt,
                    completedAt = System.currentTimeMillis(),
                    triggerType = triggerType.name,
                    status = ScanRunStatus.CANCELLED.name,
                    ssid = snapshot.ssid,
                    subnetCidr = snapshot.subnetCidr,
                    gatewayIp = snapshot.gatewayIp,
                    errorMessage = "Scan cancelled by user."
                )
            )
            _scanProgress.value = _scanProgress.value.copy(
                isRunning = false,
                currentTargetIp = null,
                statusMessage = "Scan cancelled"
            )
            throw ce
        }
    }

    private suspend fun persistScanResults(
        sessionId: Long,
        startedAt: Long,
        snapshot: NetworkSnapshot,
        triggerType: ScanTriggerType,
        discoveredHosts: List<DiscoveredHost>,
        prefs: AppPreferences
    ): ScanSessionEntity {
        val now = System.currentTimeMillis()
        val existing = dao.getAllDevicesSnapshot()
        val reconciled = DeviceClassifier.reconcile(
            existingDevices = existing,
            discoveredHosts = discoveredHosts,
            scanSessionId = sessionId,
            nowEpochMs = now
        )

        val newlyInserted = mutableListOf<DeviceEntity>()
        for ((host, entity) in reconciled.devicesToInsert) {
            val newId = dao.insertDevice(entity)
            val inserted = entity.copy(id = newId)
            newlyInserted.add(inserted)
            dao.insertDiscoveryEvent(
                DiscoveryEventEntity(
                    deviceId = newId,
                    scanSessionId = sessionId,
                    timestamp = now,
                    ipAddress = inserted.ipAddress,
                    method = host.method.name,
                    confidenceLevel = host.confidenceLevel.name,
                    wasOnline = true,
                    details = DeviceClassifier.buildEventDetail(host)
                )
            )
        }

        reconciled.devicesToUpdate.forEach { dao.updateDevice(it) }
        reconciled.discoveryEvents.forEach { dao.insertDiscoveryEvent(it) }

        // Evaluate unknown device alerts for newly discovered devices & existing unapproved devices
        val allUnknownOnline = (newlyInserted + reconciled.devicesToUpdate)
            .filter { !it.isTrusted && it.isOnline }
            .distinctBy { it.id }

        for (device in allUnknownOnline) {
            val openAlert = dao.getOpenAlertForDevice(device.id)
            if (DeviceClassifier.shouldCreateAlert(device, openAlert != null)) {
                val shouldNotify = DeviceClassifier.shouldSendSystemNotification(
                    mode = prefs.alertSensitivityMode,
                    confidence = device.parsedConfidence,
                    notifyUnknownEnabled = prefs.notifyUnknownDevice,
                    existingOpenAlertNotifiedAt = openAlert?.notifiedAt
                )
                val notifiedAt = if (shouldNotify) {
                    val posted = notificationHelper.notifyUnknownDevice(
                        notificationId = 2000 + (device.id.toInt() % 500),
                        title = "Unknown device: ${device.displayName}",
                        message = "IP ${device.ipAddress} (${device.parsedConfidence.label}) detected on your Wi-Fi."
                    )
                    if (posted) now else null
                } else null
                dao.insertAlert(DeviceClassifier.buildAlertEntity(device, now, notifiedAt))
            }
        }

        val completedSession = ScanSessionEntity(
            id = sessionId,
            startedAt = startedAt,
            completedAt = now,
            triggerType = triggerType.name,
            status = ScanRunStatus.SUCCEEDED.name,
            ssid = snapshot.ssid,
            subnetCidr = snapshot.subnetCidr,
            gatewayIp = snapshot.gatewayIp,
            totalFound = reconciled.totalFound,
            knownCount = reconciled.knownOnlineCount,
            unknownCount = reconciled.unknownOnlineCount,
            newUnknownCount = newlyInserted.size,
            offlineCount = reconciled.offlineMarkedDevices.size
        )
        dao.updateScanSession(completedSession)
        return completedSession
    }

    suspend fun importDhcpClients(entries: List<DhcpClientEntry>, sourceLabel: String): Int {
        val now = System.currentTimeMillis()
        var mergedCount = 0
        val sessionId = dao.insertScanSession(
            ScanSessionEntity(
                startedAt = now,
                completedAt = now,
                triggerType = ScanTriggerType.MANUAL_IMPORT.name,
                status = ScanRunStatus.SUCCEEDED.name,
                totalFound = entries.size,
                errorMessage = "Manual DHCP import ($sourceLabel) — not a live router scan."
            )
        )

        entries.forEach { entry ->
            if (!SubnetCalculator.isValidIpv4(entry.ipAddress)) return@forEach
            val existing = dao.getDeviceByIp(entry.ipAddress)
            val validMac = SubnetCalculator.normalizeMac(entry.macAddress)
            if (existing != null) {
                val updated = existing.copy(
                    displayName = if (existing.displayName.startsWith("Device ") && entry.clientName.isNotBlank()) {
                        entry.clientName
                    } else existing.displayName,
                    macAddress = existing.macAddress ?: validMac,
                    notes = if (entry.leaseInfo != null && !existing.notes.contains(entry.leaseInfo)) {
                        listOf(existing.notes, "Lease: ${entry.leaseInfo}").filter { it.isNotBlank() }.joinToString("\n")
                    } else existing.notes
                )
                dao.updateDevice(updated)
                dao.insertDiscoveryEvent(
                    DiscoveryEventEntity(
                        deviceId = existing.id,
                        scanSessionId = sessionId,
                        timestamp = now,
                        ipAddress = existing.ipAddress,
                        method = DiscoveryMethod.MANUAL_IMPORT.name,
                        confidenceLevel = ConfidenceLevel.UNCERTAIN.name,
                        wasOnline = existing.isOnline,
                        details = "Merged from $sourceLabel (manual import, not live verification)."
                    )
                )
            } else {
                val newId = dao.insertDevice(
                    DeviceEntity(
                        displayName = entry.clientName.ifBlank { "Imported ${entry.ipAddress.substringAfterLast('.')}" },
                        ipAddress = entry.ipAddress,
                        macAddress = validMac,
                        isTrusted = false,
                        isOnline = false, // Manual import never claims live online presence
                        isHistoricalSeed = false,
                        firstDiscoveredAt = now,
                        lastSeenAt = null,
                        lastDiscoveryMethod = DiscoveryMethod.MANUAL_IMPORT.name,
                        confidenceLevel = ConfidenceLevel.UNCERTAIN.name,
                        source = DeviceSource.MANUAL_IMPORT.name,
                        notes = entry.leaseInfo?.let { "Imported lease: $it" } ?: "Manually imported from DHCP list."
                    )
                )
                dao.insertDiscoveryEvent(
                    DiscoveryEventEntity(
                        deviceId = newId,
                        scanSessionId = sessionId,
                        timestamp = now,
                        ipAddress = entry.ipAddress,
                        method = DiscoveryMethod.MANUAL_IMPORT.name,
                        confidenceLevel = ConfidenceLevel.UNCERTAIN.name,
                        wasOnline = false,
                        details = "Added via $sourceLabel. Not yet confirmed by a live scan."
                    )
                )
            }
            mergedCount++
        }
        return mergedCount
    }

    suspend fun setDeviceTrusted(deviceId: Long, trusted: Boolean) {
        val device = dao.getDeviceById(deviceId) ?: return
        dao.updateDevice(device.copy(isTrusted = trusted))
        if (trusted) {
            dao.resolveOpenAlertsForDevice(deviceId, AlertStatus.APPROVED.name)
        }
    }

    suspend fun renameDevice(deviceId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val device = dao.getDeviceById(deviceId) ?: return
        dao.updateDevice(device.copy(displayName = trimmed))
    }

    suspend fun updateDeviceNotes(deviceId: Long, notes: String) {
        val device = dao.getDeviceById(deviceId) ?: return
        dao.updateDevice(device.copy(notes = notes.trim()))
    }

    suspend fun removeDevice(deviceId: Long) {
        dao.deleteDeviceById(deviceId)
    }

    suspend fun approveAlert(alert: DeviceAlertEntity) {
        dao.updateDevice(
            (dao.getDeviceById(alert.deviceId) ?: return).copy(isTrusted = true)
        )
        dao.updateAlert(alert.copy(status = AlertStatus.APPROVED.name))
    }

    suspend fun dismissAlert(alert: DeviceAlertEntity) {
        dao.updateAlert(alert.copy(status = AlertStatus.DISMISSED.name))
    }

    suspend fun clearAllLocalData(reseedHistorical: Boolean) {
        dao.clearAlerts()
        dao.clearDiscoveryEvents()
        dao.clearScanSessions()
        dao.clearDevices()
        settingsRepository.clearAllPreferences()
        _lastScanError.value = null
        _scanProgress.value = ScanProgress()
        if (reseedHistorical) {
            ShieldRadarDatabase.seedInitialHistoricalDevices(dao)
        }
    }
}
