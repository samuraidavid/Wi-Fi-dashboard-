package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShieldRadarDao {

    // Devices
    @Query("SELECT * FROM devices ORDER BY isOnline DESC, isTrusted ASC, ipAddress ASC")
    fun observeAllDevices(): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices")
    suspend fun getAllDevicesSnapshot(): List<DeviceEntity>

    @Query("SELECT * FROM devices WHERE id = :id LIMIT 1")
    fun observeDeviceById(id: Long): Flow<DeviceEntity?>

    @Query("SELECT * FROM devices WHERE id = :id LIMIT 1")
    suspend fun getDeviceById(id: Long): DeviceEntity?

    @Query("SELECT * FROM devices WHERE ipAddress = :ip LIMIT 1")
    suspend fun getDeviceByIp(ip: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDevice(device: DeviceEntity): Long

    @Update
    suspend fun updateDevice(device: DeviceEntity)

    @Delete
    suspend fun deleteDevice(device: DeviceEntity)

    @Query("DELETE FROM devices WHERE id = :id")
    suspend fun deleteDeviceById(id: Long)

    @Query("DELETE FROM devices")
    suspend fun clearDevices()

    // Discovery Events
    @Query("SELECT * FROM discovery_events WHERE deviceId = :deviceId ORDER BY timestamp DESC")
    fun observeEventsForDevice(deviceId: Long): Flow<List<DiscoveryEventEntity>>

    @Insert
    suspend fun insertDiscoveryEvent(event: DiscoveryEventEntity): Long

    @Query("DELETE FROM discovery_events")
    suspend fun clearDiscoveryEvents()

    // Scan Sessions
    @Query("SELECT * FROM scan_sessions ORDER BY startedAt DESC")
    fun observeScanSessions(): Flow<List<ScanSessionEntity>>

    @Query("SELECT * FROM scan_sessions WHERE status = 'SUCCEEDED' AND triggerType != 'MANUAL_IMPORT' ORDER BY completedAt DESC LIMIT 1")
    fun observeLastSuccessfulScan(): Flow<ScanSessionEntity?>

    @Insert
    suspend fun insertScanSession(session: ScanSessionEntity): Long

    @Update
    suspend fun updateScanSession(session: ScanSessionEntity)

    @Query("DELETE FROM scan_sessions")
    suspend fun clearScanSessions()

    // Alerts
    @Query("SELECT * FROM device_alerts ORDER BY createdAt DESC")
    fun observeAllAlerts(): Flow<List<DeviceAlertEntity>>

    @Query("SELECT * FROM device_alerts WHERE status = 'OPEN' ORDER BY createdAt DESC")
    fun observeOpenAlerts(): Flow<List<DeviceAlertEntity>>

    @Query("SELECT * FROM device_alerts WHERE deviceId = :deviceId AND status = 'OPEN' LIMIT 1")
    suspend fun getOpenAlertForDevice(deviceId: Long): DeviceAlertEntity?

    @Insert
    suspend fun insertAlert(alert: DeviceAlertEntity): Long

    @Update
    suspend fun updateAlert(alert: DeviceAlertEntity)

    @Query("UPDATE device_alerts SET status = :status WHERE deviceId = :deviceId AND status = 'OPEN'")
    suspend fun resolveOpenAlertsForDevice(deviceId: Long, status: String)

    @Query("DELETE FROM device_alerts")
    suspend fun clearAlerts()
}
