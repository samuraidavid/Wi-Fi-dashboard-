package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.AlertStatus
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DeviceSource
import com.example.data.model.DiscoveryMethod
import com.example.data.model.ScanRunStatus
import com.example.data.model.ScanTriggerType

@Entity(
    tableName = "devices",
    indices = [
        Index(value = ["ipAddress"], unique = true)
    ]
)
data class DeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val ipAddress: String,
    /** Only populated if genuinely available (e.g., user-provided DHCP import). Never invented. */
    val macAddress: String? = null,
    val isTrusted: Boolean = false,
    val isOnline: Boolean = false,
    val isHistoricalSeed: Boolean = false,
    val firstDiscoveredAt: Long,
    val lastSeenAt: Long?,
    val lastDiscoveryMethod: String = DiscoveryMethod.SEED.name,
    val confidenceLevel: String = ConfidenceLevel.UNVERIFIED.name,
    val source: String = DeviceSource.LIVE_SCAN.name,
    val notes: String = "",
    val missedScanCount: Int = 0
) {
    val parsedMethod: DiscoveryMethod
        get() = runCatching { DiscoveryMethod.valueOf(lastDiscoveryMethod) }.getOrDefault(DiscoveryMethod.SEED)

    val parsedConfidence: ConfidenceLevel
        get() = runCatching { ConfidenceLevel.valueOf(confidenceLevel) }.getOrDefault(ConfidenceLevel.UNVERIFIED)

    val parsedSource: DeviceSource
        get() = runCatching { DeviceSource.valueOf(source) }.getOrDefault(DeviceSource.LIVE_SCAN)
}

@Entity(
    tableName = "scan_sessions",
    indices = [Index(value = ["startedAt"])]
)
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startedAt: Long,
    val completedAt: Long? = null,
    val triggerType: String = ScanTriggerType.MANUAL.name,
    val status: String = ScanRunStatus.RUNNING.name,
    val ssid: String? = null,
    val subnetCidr: String? = null,
    val gatewayIp: String? = null,
    val totalFound: Int = 0,
    val knownCount: Int = 0,
    val unknownCount: Int = 0,
    val newUnknownCount: Int = 0,
    val offlineCount: Int = 0,
    val errorMessage: String? = null
) {
    val parsedTrigger: ScanTriggerType
        get() = runCatching { ScanTriggerType.valueOf(triggerType) }.getOrDefault(ScanTriggerType.MANUAL)

    val parsedStatus: ScanRunStatus
        get() = runCatching { ScanRunStatus.valueOf(status) }.getOrDefault(ScanRunStatus.FAILED)
}

@Entity(
    tableName = "discovery_events",
    foreignKeys = [
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["id"],
            childColumns = ["deviceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["deviceId"]), Index(value = ["timestamp"])]
)
data class DiscoveryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceId: Long,
    val scanSessionId: Long? = null,
    val timestamp: Long,
    val ipAddress: String,
    val method: String,
    val confidenceLevel: String,
    val wasOnline: Boolean,
    val details: String
) {
    val parsedMethod: DiscoveryMethod
        get() = runCatching { DiscoveryMethod.valueOf(method) }.getOrDefault(DiscoveryMethod.SEED)

    val parsedConfidence: ConfidenceLevel
        get() = runCatching { ConfidenceLevel.valueOf(confidenceLevel) }.getOrDefault(ConfidenceLevel.UNCERTAIN)
}

@Entity(
    tableName = "device_alerts",
    foreignKeys = [
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["id"],
            childColumns = ["deviceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["deviceId"]), Index(value = ["createdAt"])]
)
data class DeviceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceId: Long,
    val ipAddress: String,
    val title: String,
    val message: String,
    val confidenceLevel: String,
    val createdAt: Long,
    val status: String = AlertStatus.OPEN.name,
    val notifiedAt: Long? = null
) {
    val parsedStatus: AlertStatus
        get() = runCatching { AlertStatus.valueOf(status) }.getOrDefault(AlertStatus.OPEN)

    val parsedConfidence: ConfidenceLevel
        get() = runCatching { ConfidenceLevel.valueOf(confidenceLevel) }.getOrDefault(ConfidenceLevel.UNCERTAIN)
}
