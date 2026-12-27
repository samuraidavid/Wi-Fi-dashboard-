package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ShieldRadarApplication
import com.example.data.local.DeviceAlertEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.DiscoveryEventEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.model.AlertSensitivityMode
import com.example.data.model.DashboardStatus
import com.example.data.model.DhcpClientEntry
import com.example.data.model.DhcpImportResult
import com.example.data.model.MonitoringState
import com.example.data.model.NetworkSnapshot
import com.example.data.model.PermissionStatusItem
import com.example.data.model.ScanProgress
import com.example.data.model.ScanTriggerType
import com.example.data.model.WifiRttStatus
import com.example.data.preferences.AppPreferences
import com.example.network.AdvancedNetworkTelemetry
import com.example.network.RouterIntegrationCapability
import com.example.network.SecurityAuditEngine
import com.example.network.SecurityReportExporter
import com.example.service.NetworkMonitoringService
import com.example.service.PermissionHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ShieldRadarUiState(
    val dashboardStatus: DashboardStatus = DashboardStatus.NoWifiConnection,
    val network: NetworkSnapshot = NetworkSnapshot(
        isWifiConnected = false,
        ssid = null,
        isSsidPermissionRestricted = false,
        localIpv4 = null,
        gatewayIp = null,
        prefixLength = null,
        subnetCidr = null,
        frequencyMhz = null,
        linkSpeedMbps = null,
        rssiDbm = null
    ),
    val devices: List<DeviceEntity> = emptyList(),
    val scanSessions: List<ScanSessionEntity> = emptyList(),
    val lastSuccessfulScan: ScanSessionEntity? = null,
    val allAlerts: List<DeviceAlertEntity> = emptyList(),
    val openAlerts: List<DeviceAlertEntity> = emptyList(),
    val scanProgress: ScanProgress = ScanProgress(),
    val monitoring: MonitoringState = MonitoringState(),
    val preferences: AppPreferences = AppPreferences(),
    val wifiRttStatus: WifiRttStatus = WifiRttStatus(
        featureDeclared = false,
        isManagerAvailable = false,
        hasRequiredPermissions = false,
        summaryMessage = "Precise Wi-Fi RTT positioning is unavailable on the current hardware.",
        detailNotes = "Tap refresh to check runtime Wi-Fi RTT capability."
    ),
    val permissions: List<PermissionStatusItem> = emptyList(),
    val lastScanError: String? = null,
    val statusBannerMessage: String? = null,
    val postureReport: SecurityAuditEngine.PostureReport = SecurityAuditEngine.PostureReport(
        score = 68,
        ratingLabel = "INITIALIZING",
        deductions = emptyList(),
        positiveChecks = emptyList()
    ),
    val baselineDrift: SecurityAuditEngine.BaselineDrift = SecurityAuditEngine.BaselineDrift(
        hasBaseline = false,
        baselineHash = null,
        currentHash = "",
        matchesBaseline = false,
        addedTrustedIps = emptyList(),
        removedTrustedIps = emptyList(),
        modifiedTrustedIps = emptyList(),
        macChangeAlerts = emptyList(),
        unapprovedUnknownCount = 0
    )
) {
    val totalDeviceCount: Int get() = devices.size
    val knownCount: Int get() = devices.count { it.isTrusted }
    val unknownCount: Int get() = devices.count { !it.isTrusted }
    val offlineCount: Int get() = devices.count { !it.isOnline }
    val onlineCount: Int get() = devices.count { it.isOnline }
    val openAlertCount: Int get() = openAlerts.size
}

class ShieldRadarViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ShieldRadarApplication
    private val container = app.container

    val routerCapability: RouterIntegrationCapability = container.routerIntegration.capability

    private val _permissions = MutableStateFlow(PermissionHelper.buildPermissionStatusList(app))
    private val _rttStatus = MutableStateFlow(container.wifiRttChecker.checkCapability())
    private val _networkSnapshot = MutableStateFlow(container.networkInfoProvider.getCurrentSnapshot())
    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _importPreview = MutableStateFlow<DhcpImportResult?>(null)
    val importPreview: StateFlow<DhcpImportResult?> = _importPreview.asStateFlow()

    private val _telemetry = MutableStateFlow<AdvancedNetworkTelemetry?>(null)
    val telemetry: StateFlow<AdvancedNetworkTelemetry?> = _telemetry.asStateFlow()

    private var activeScanJob: Job? = null

    init {
        viewModelScope.launch {
            container.networkInfoProvider.observeNetworkChanges().collect { snapshot ->
                _networkSnapshot.value = snapshot
                refreshRttStatus()
            }
        }
    }

    private data class DataBundle(
        val devices: List<DeviceEntity>,
        val scans: List<ScanSessionEntity>,
        val lastSuccess: ScanSessionEntity?,
        val allAlerts: List<DeviceAlertEntity>,
        val openAlerts: List<DeviceAlertEntity>
    )

    private val dataBundleFlow: Flow<DataBundle> = combine(
        container.repository.devicesFlow,
        container.repository.scanSessionsFlow,
        container.repository.lastSuccessfulScanFlow,
        container.repository.allAlertsFlow,
        container.repository.openAlertsFlow
    ) { devices, scans, lastSuccess, allAlerts, openAlerts ->
        DataBundle(devices, scans, lastSuccess, allAlerts, openAlerts)
    }

    private data class SystemBundle(
        val network: NetworkSnapshot,
        val scanProgress: ScanProgress,
        val monitoring: MonitoringState,
        val prefs: AppPreferences,
        val lastError: String?
    )

    private val systemBundleFlow: Flow<SystemBundle> = combine(
        _networkSnapshot,
        container.repository.scanProgress,
        NetworkMonitoringService.state,
        container.settingsRepository.preferencesFlow,
        container.repository.lastScanError
    ) { net, progress, monitoring, prefs, err ->
        SystemBundle(net, progress, monitoring, prefs, err)
    }

    val uiState: StateFlow<ShieldRadarUiState> = combine(
        dataBundleFlow,
        systemBundleFlow,
        _rttStatus,
        _permissions,
        _statusBanner
    ) { data, sys, rtt, perms, banner ->
        val missingRuntime = perms.filter { it.isRuntimePermission && !it.isGranted }.map { it.title }
        val dashboardStatus = deriveDashboardStatus(
            network = sys.network,
            scanProgress = sys.scanProgress,
            lastError = sys.lastError,
            missingRuntimePermissions = missingRuntime
        )
        val drift = SecurityAuditEngine.evaluateDrift(
            savedSnapshot = sys.prefs.baselineSnapshot,
            savedHash = sys.prefs.baselineHash,
            currentDevices = data.devices
        )
        val posture = SecurityAuditEngine.calculatePostureScore(
            network = sys.network,
            scanAuthorized = sys.prefs.scanAuthorized,
            missingRuntimePermissions = missingRuntime.size,
            devices = data.devices,
            alerts = data.allAlerts,
            sessions = data.scans,
            drift = drift,
            nowEpochMs = System.currentTimeMillis()
        )
        ShieldRadarUiState(
            dashboardStatus = dashboardStatus,
            network = sys.network,
            devices = data.devices,
            scanSessions = data.scans,
            lastSuccessfulScan = data.lastSuccess,
            allAlerts = data.allAlerts,
            openAlerts = data.openAlerts,
            scanProgress = sys.scanProgress,
            monitoring = sys.monitoring.copy(
                intervalSeconds = sys.prefs.monitoringIntervalSeconds,
                lastScanEpochMs = sys.monitoring.lastScanEpochMs ?: sys.prefs.lastMonitoringScanEpochMs,
                nextScanEpochMs = sys.monitoring.nextScanEpochMs ?: sys.prefs.lastMonitoringNextRunEpochMs,
                stoppedUnexpectedly = sys.monitoring.stoppedUnexpectedly || sys.prefs.monitoringStoppedUnexpectedly
            ),
            preferences = sys.prefs,
            wifiRttStatus = rtt,
            permissions = perms,
            lastScanError = sys.lastError,
            statusBannerMessage = banner,
            postureReport = posture,
            baselineDrift = drift
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ShieldRadarUiState()
    )

    fun observeDevice(id: Long): Flow<DeviceEntity?> = container.repository.observeDevice(id)

    fun observeDeviceEvents(id: Long): Flow<List<DiscoveryEventEntity>> =
        container.repository.observeEventsForDevice(id)

    fun refreshSystemState() {
        _permissions.value = PermissionHelper.buildPermissionStatusList(app)
        _networkSnapshot.value = container.networkInfoProvider.getCurrentSnapshot()
        _rttStatus.value = container.wifiRttChecker.checkCapability()
    }

    fun refreshRttStatus() {
        _rttStatus.value = container.wifiRttChecker.checkCapability()
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    fun sampleTelemetryOnce() {
        viewModelScope.launch {
            val gw = _networkSnapshot.value.gatewayIp
            val prev = _telemetry.value?.samples ?: emptyList()
            _telemetry.value = container.wifiTelemetryTracker.sampleOnce(gw, prev)
        }
    }

    fun lockTrustedBaseline() {
        viewModelScope.launch {
            val devices = uiState.value.devices
            val hash = SecurityAuditEngine.computeTrustedBaselineHash(devices)
            val snapshot = SecurityAuditEngine.serializeBaselineSnapshot(devices)
            container.settingsRepository.setTrustedBaseline(hash, snapshot, System.currentTimeMillis())
            _statusBanner.value = "Locked SHA-256 trusted baseline (${hash.take(10)}…)."
        }
    }

    fun clearTrustedBaseline() {
        viewModelScope.launch {
            container.settingsRepository.clearTrustedBaseline()
            _statusBanner.value = "Trusted baseline unlocked."
        }
    }

    fun buildAuditJson(): String {
        val state = uiState.value
        return SecurityReportExporter.buildJsonReport(
            generatedAtMs = System.currentTimeMillis(),
            network = state.network,
            posture = state.postureReport,
            drift = state.baselineDrift,
            devices = state.devices,
            sessions = state.scanSessions
        )
    }

    fun buildAuditCsv(): String = SecurityReportExporter.buildCsvReport(uiState.value.devices)

    fun setScanAuthorized(authorized: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setScanAuthorized(authorized)
        }
    }

    fun startManualScan() {
        if (activeScanJob?.isActive == true) return
        val snapshot = container.networkInfoProvider.getCurrentSnapshot()
        _networkSnapshot.value = snapshot

        activeScanJob = viewModelScope.launch {
            try {
                val result = container.repository.runScan(snapshot, ScanTriggerType.MANUAL)
                result.fold(
                    onSuccess = { session ->
                        _statusBanner.value = "Scan complete: ${session.totalFound} reachable device(s) found."
                    },
                    onFailure = { err ->
                        _statusBanner.value = err.message ?: "Scan failed."
                    }
                )
            } catch (_: CancellationException) {
                _statusBanner.value = "Scan cancelled."
            }
        }
    }

    fun cancelScan() {
        activeScanJob?.cancel()
        activeScanJob = null
    }

    fun startMonitoring() {
        viewModelScope.launch {
            if (!uiState.value.preferences.scanAuthorized) {
                _statusBanner.value = "Please confirm explicit network authorization before starting monitoring."
                return@launch
            }
            if (!container.networkInfoProvider.getCurrentSnapshot().isWifiConnected) {
                _statusBanner.value = "Connect to your Wi-Fi network before starting automatic monitoring."
                return@launch
            }
            container.settingsRepository.setMonitoringState(enabled = true, stoppedUnexpectedly = false)
            NetworkMonitoringService.start(app)
            _statusBanner.value = "Foreground monitoring started. Android battery policies may throttle background intervals."
        }
    }

    fun stopMonitoring() {
        NetworkMonitoringService.stop(app)
        _statusBanner.value = "Automatic monitoring stopped."
    }

    fun setDeviceTrusted(deviceId: Long, trusted: Boolean) {
        viewModelScope.launch {
            container.repository.setDeviceTrusted(deviceId, trusted)
            _statusBanner.value = if (trusted) "Device marked as Trusted." else "Device marked as Unknown."
        }
    }

    fun renameDevice(deviceId: Long, newName: String) {
        viewModelScope.launch {
            container.repository.renameDevice(deviceId, newName)
            _statusBanner.value = "Device renamed."
        }
    }

    fun updateDeviceNotes(deviceId: Long, notes: String) {
        viewModelScope.launch {
            container.repository.updateDeviceNotes(deviceId, notes)
            _statusBanner.value = "Notes saved locally."
        }
    }

    fun removeDevice(deviceId: Long) {
        viewModelScope.launch {
            container.repository.removeDevice(deviceId)
            _statusBanner.value = "Device removed from local inventory."
        }
    }

    fun approveAlert(alert: DeviceAlertEntity) {
        viewModelScope.launch {
            container.repository.approveAlert(alert)
            _statusBanner.value = "Approved and marked ${alert.ipAddress} as Trusted."
        }
    }

    fun dismissAlert(alert: DeviceAlertEntity) {
        viewModelScope.launch {
            container.repository.dismissAlert(alert)
            _statusBanner.value = "Kept ${alert.ipAddress} as Unknown."
        }
    }

    // Router DHCP import flows
    fun previewJsonImport(rawText: String) {
        _importPreview.value = container.routerIntegration.parseJsonImport(rawText)
    }

    fun previewCsvImport(rawText: String) {
        _importPreview.value = container.routerIntegration.parseCsvImport(rawText)
    }

    fun clearImportPreview() {
        _importPreview.value = null
    }

    fun confirmImportPreview() {
        val preview = _importPreview.value ?: return
        if (preview.validEntries.isEmpty()) return
        viewModelScope.launch {
            val count = container.repository.importDhcpClients(preview.validEntries, preview.sourceLabel)
            _importPreview.value = null
            _statusBanner.value = "Imported $count client(s) as Manual Import (not live scan)."
        }
    }

    fun addManualDhcpEntry(name: String, ip: String, mac: String?, lease: String?) {
        val entry = DhcpClientEntry(
            clientName = name.trim().ifBlank { "Manual ${ip.substringAfterLast('.')}" },
            ipAddress = ip.trim(),
            macAddress = mac?.trim()?.takeIf { it.isNotBlank() },
            leaseInfo = lease?.trim()?.takeIf { it.isNotBlank() }
        )
        viewModelScope.launch {
            val count = container.repository.importDhcpClients(listOf(entry), "Manual Entry")
            _statusBanner.value = "Saved $count manual DHCP entry locally (not live verified)."
        }
    }

    // Settings
    fun setAlertSensitivity(mode: AlertSensitivityMode) {
        viewModelScope.launch {
            container.settingsRepository.setAlertSensitivityMode(mode)
        }
    }

    fun setMonitoringInterval(seconds: Int) {
        viewModelScope.launch {
            container.settingsRepository.setMonitoringIntervalSeconds(seconds)
        }
    }

    fun updateNotificationToggle(
        unknownDevice: Boolean? = null,
        monitoringStopped: Boolean? = null,
        networkDisconnected: Boolean? = null,
        permissionRequired: Boolean? = null,
        scanFailure: Boolean? = null
    ) {
        viewModelScope.launch {
            container.settingsRepository.updateNotificationToggles(
                unknownDevice = unknownDevice,
                monitoringStopped = monitoringStopped,
                networkDisconnected = networkDisconnected,
                permissionRequired = permissionRequired,
                scanFailure = scanFailure
            )
        }
    }

    fun clearLocalData(reseedHistorical: Boolean) {
        viewModelScope.launch {
            NetworkMonitoringService.stop(app)
            container.repository.clearAllLocalData(reseedHistorical)
            _statusBanner.value = if (reseedHistorical) {
                "Local data cleared. Initial historical records restored."
            } else {
                "All local data cleared."
            }
        }
    }

    companion object {
        fun deriveDashboardStatus(
            network: NetworkSnapshot,
            scanProgress: ScanProgress,
            lastError: String?,
            missingRuntimePermissions: List<String>
        ): DashboardStatus {
            return when {
                scanProgress.isRunning -> DashboardStatus.Scanning(
                    network = network,
                    scanned = scanProgress.scannedHosts,
                    total = scanProgress.totalHosts
                )
                !network.isWifiConnected -> DashboardStatus.NoWifiConnection
                !lastError.isNullOrBlank() -> DashboardStatus.ScanFailed(lastError, network)
                missingRuntimePermissions.isNotEmpty() -> DashboardStatus.PermissionRequired(
                    missingPermissions = missingRuntimePermissions,
                    network = network
                )
                else -> DashboardStatus.Connected(network)
            }
        }
    }
}
