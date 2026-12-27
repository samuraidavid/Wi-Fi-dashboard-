package com.example.data.model

enum class ConfidenceLevel(val label: String, val description: String) {
    CONFIRMED("Confirmed", "Direct ICMP, TCP socket, or mDNS response received during scan"),
    LIKELY("Likely", "Partial local network signal detected (e.g., transient socket or service announce)"),
    UNCERTAIN("Uncertain", "Imported manually or inconclusive response; cannot confirm live presence"),
    UNVERIFIED("Unverified", "Initial historical record not yet confirmed by a live scan")
}

enum class DiscoveryMethod(val label: String) {
    ICMP("ICMP Ping"),
    TCP_PROBE("TCP Connect"),
    MDNS("mDNS / NSD"),
    ICMP_AND_TCP("ICMP + TCP"),
    MANUAL_IMPORT("Manual DHCP Import"),
    SEED("Historical Seed"),
    MANUAL_ENTRY("Manual Entry")
}

enum class DeviceSource(val label: String) {
    LIVE_SCAN("Live Scan"),
    MANUAL_IMPORT("Manual Import"),
    SEED("Initial Record")
}

enum class AlertSensitivityMode(
    val label: String,
    val description: String
) {
    CONFIRMED_ONLY(
        "Confirmed only",
        "Notify only when a newly discovered unknown device responds reliably (ICMP, TCP, or mDNS)."
    ),
    ALL_DISCOVERIES(
        "All discoveries",
        "Notify for any unknown discovery, including uncertain or partial probe results."
    ),
    BADGE_ONLY(
        "In-app badge only",
        "Do not post system notifications for unknown devices; show badges inside the app only."
    )
}

enum class AlertStatus(val label: String) {
    OPEN("Needs Review"),
    APPROVED("Approved (Trusted)"),
    DISMISSED("Kept Unknown")
}

enum class ScanTriggerType(val label: String) {
    MANUAL("Manual Scan"),
    MONITORING("Auto Monitoring"),
    MANUAL_IMPORT("Manual Import")
}

enum class ScanRunStatus(val label: String) {
    RUNNING("Scanning"),
    SUCCEEDED("Succeeded"),
    FAILED("Failed"),
    CANCELLED("Cancelled"),
    PERMISSION_DENIED("Permission Required"),
    NO_WIFI("No Wi-Fi")
}

data class NetworkSnapshot(
    val isWifiConnected: Boolean,
    val ssid: String?,
    val isSsidPermissionRestricted: Boolean,
    val localIpv4: String?,
    val gatewayIp: String?,
    val prefixLength: Int?,
    val subnetCidr: String?,
    val frequencyMhz: Int?,
    val linkSpeedMbps: Int?,
    val rssiDbm: Int?,
    val errorDetail: String? = null
)

sealed interface DashboardStatus {
    data class Connected(val network: NetworkSnapshot) : DashboardStatus
    data class Scanning(val network: NetworkSnapshot, val scanned: Int, val total: Int) : DashboardStatus
    data class ScanFailed(val reason: String, val network: NetworkSnapshot?) : DashboardStatus
    data class PermissionRequired(val missingPermissions: List<String>, val network: NetworkSnapshot?) : DashboardStatus
    data object NoWifiConnection : DashboardStatus
}

data class ScanProgress(
    val isRunning: Boolean = false,
    val scannedHosts: Int = 0,
    val totalHosts: Int = 0,
    val currentTargetIp: String? = null,
    val confirmedFound: Int = 0,
    val uncertainFound: Int = 0,
    val mdnsFound: Int = 0,
    val liveLog: List<String> = emptyList(),
    val statusMessage: String = "Ready to scan authorized Wi-Fi network"
)

data class MonitoringState(
    val isActive: Boolean = false,
    val isServiceRunning: Boolean = false,
    val statusText: String = "Stopped",
    val lastScanEpochMs: Long? = null,
    val nextScanEpochMs: Long? = null,
    val intervalSeconds: Int = 60,
    val fallbackNotice: String? = null,
    val stoppedUnexpectedly: Boolean = false
)

data class DiscoveredHost(
    val ipAddress: String,
    val hostName: String?,
    val macAddress: String? = null,
    val method: DiscoveryMethod,
    val confidenceLevel: ConfidenceLevel,
    val latencyMs: Long? = null,
    val openProbePorts: List<Int> = emptyList(),
    val detail: String = ""
)

data class DhcpClientEntry(
    val clientName: String,
    val ipAddress: String,
    val macAddress: String? = null,
    val leaseInfo: String? = null
)

data class DhcpImportResult(
    val validEntries: List<DhcpClientEntry>,
    val warnings: List<String>,
    val sourceLabel: String
)

data class WifiRttStatus(
    val featureDeclared: Boolean,
    val isManagerAvailable: Boolean,
    val hasRequiredPermissions: Boolean,
    val summaryMessage: String,
    val detailNotes: String,
    val compatibleApDetected: Boolean = false,
    val measuredDistanceMeters: Double? = null
) {
    val isPositioningAvailable: Boolean
        get() = featureDeclared && isManagerAvailable && hasRequiredPermissions && compatibleApDetected
}

data class PermissionStatusItem(
    val key: String,
    val title: String,
    val permissionName: String,
    val purpose: String,
    val isGranted: Boolean,
    val isRuntimePermission: Boolean,
    val isRequiredForCurrentSdk: Boolean = true
)
