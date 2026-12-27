package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AlertSensitivityMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.shieldRadarDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shield_radar_prefs"
)

data class AppPreferences(
    val scanAuthorized: Boolean = false,
    val alertSensitivityMode: AlertSensitivityMode = AlertSensitivityMode.CONFIRMED_ONLY,
    val monitoringEnabled: Boolean = false,
    val monitoringIntervalSeconds: Int = 60,
    val monitoringStoppedUnexpectedly: Boolean = false,
    val lastMonitoringNextRunEpochMs: Long? = null,
    val lastMonitoringScanEpochMs: Long? = null,
    val notifyUnknownDevice: Boolean = true,
    val notifyMonitoringStopped: Boolean = true,
    val notifyNetworkDisconnected: Boolean = true,
    val notifyPermissionRequired: Boolean = true,
    val notifyScanFailure: Boolean = true,
    val routerModelName: String = "TP-Link TL-WR840N V5",
    val baselineHash: String? = null,
    val baselineSnapshot: String? = null,
    val baselineLockedAtEpochMs: Long? = null
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SCAN_AUTHORIZED = booleanPreferencesKey("scan_authorized")
        val ALERT_MODE = stringPreferencesKey("alert_sensitivity_mode")
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val MONITORING_INTERVAL = intPreferencesKey("monitoring_interval_seconds")
        val MONITORING_STOPPED_UNEXPECTEDLY = booleanPreferencesKey("monitoring_stopped_unexpectedly")
        val NEXT_MONITORING_EPOCH = longPreferencesKey("last_monitoring_next_run_epoch")
        val LAST_MONITORING_SCAN_EPOCH = longPreferencesKey("last_monitoring_scan_epoch")
        val NOTIFY_UNKNOWN = booleanPreferencesKey("notify_unknown_device")
        val NOTIFY_MONITORING_STOPPED = booleanPreferencesKey("notify_monitoring_stopped")
        val NOTIFY_DISCONNECTED = booleanPreferencesKey("notify_network_disconnected")
        val NOTIFY_PERMISSION = booleanPreferencesKey("notify_permission_required")
        val NOTIFY_SCAN_FAILURE = booleanPreferencesKey("notify_scan_failure")
        val ROUTER_MODEL = stringPreferencesKey("router_model_name")
        val BASELINE_HASH = stringPreferencesKey("trusted_baseline_sha256")
        val BASELINE_SNAPSHOT = stringPreferencesKey("trusted_baseline_snapshot")
        val BASELINE_LOCKED_AT = longPreferencesKey("trusted_baseline_locked_at")
    }

    val preferencesFlow: Flow<AppPreferences> = context.shieldRadarDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            val modeName = prefs[Keys.ALERT_MODE] ?: AlertSensitivityMode.CONFIRMED_ONLY.name
            val mode = runCatching { AlertSensitivityMode.valueOf(modeName) }
                .getOrDefault(AlertSensitivityMode.CONFIRMED_ONLY)
            AppPreferences(
                scanAuthorized = prefs[Keys.SCAN_AUTHORIZED] ?: false,
                alertSensitivityMode = mode,
                monitoringEnabled = prefs[Keys.MONITORING_ENABLED] ?: false,
                monitoringIntervalSeconds = (prefs[Keys.MONITORING_INTERVAL] ?: 60).coerceIn(60, 900),
                monitoringStoppedUnexpectedly = prefs[Keys.MONITORING_STOPPED_UNEXPECTEDLY] ?: false,
                lastMonitoringNextRunEpochMs = prefs[Keys.NEXT_MONITORING_EPOCH]?.takeIf { it > 0L },
                lastMonitoringScanEpochMs = prefs[Keys.LAST_MONITORING_SCAN_EPOCH]?.takeIf { it > 0L },
                notifyUnknownDevice = prefs[Keys.NOTIFY_UNKNOWN] ?: true,
                notifyMonitoringStopped = prefs[Keys.NOTIFY_MONITORING_STOPPED] ?: true,
                notifyNetworkDisconnected = prefs[Keys.NOTIFY_DISCONNECTED] ?: true,
                notifyPermissionRequired = prefs[Keys.NOTIFY_PERMISSION] ?: true,
                notifyScanFailure = prefs[Keys.NOTIFY_SCAN_FAILURE] ?: true,
                routerModelName = prefs[Keys.ROUTER_MODEL] ?: "TP-Link TL-WR840N V5",
                baselineHash = prefs[Keys.BASELINE_HASH],
                baselineSnapshot = prefs[Keys.BASELINE_SNAPSHOT],
                baselineLockedAtEpochMs = prefs[Keys.BASELINE_LOCKED_AT]?.takeIf { it > 0L }
            )
        }

    suspend fun setScanAuthorized(authorized: Boolean) {
        context.shieldRadarDataStore.edit { it[Keys.SCAN_AUTHORIZED] = authorized }
    }

    suspend fun setAlertSensitivityMode(mode: AlertSensitivityMode) {
        context.shieldRadarDataStore.edit { it[Keys.ALERT_MODE] = mode.name }
    }

    suspend fun setMonitoringState(
        enabled: Boolean,
        nextScanEpochMs: Long? = null,
        lastScanEpochMs: Long? = null,
        stoppedUnexpectedly: Boolean = false
    ) {
        context.shieldRadarDataStore.edit { prefs ->
            prefs[Keys.MONITORING_ENABLED] = enabled
            prefs[Keys.MONITORING_STOPPED_UNEXPECTEDLY] = stoppedUnexpectedly
            if (nextScanEpochMs != null) {
                prefs[Keys.NEXT_MONITORING_EPOCH] = nextScanEpochMs
            } else {
                prefs.remove(Keys.NEXT_MONITORING_EPOCH)
            }
            if (lastScanEpochMs != null) {
                prefs[Keys.LAST_MONITORING_SCAN_EPOCH] = lastScanEpochMs
            }
        }
    }

    suspend fun setMonitoringIntervalSeconds(seconds: Int) {
        context.shieldRadarDataStore.edit {
            it[Keys.MONITORING_INTERVAL] = seconds.coerceIn(60, 900)
        }
    }

    suspend fun updateNotificationToggles(
        unknownDevice: Boolean? = null,
        monitoringStopped: Boolean? = null,
        networkDisconnected: Boolean? = null,
        permissionRequired: Boolean? = null,
        scanFailure: Boolean? = null
    ) {
        context.shieldRadarDataStore.edit { prefs ->
            unknownDevice?.let { prefs[Keys.NOTIFY_UNKNOWN] = it }
            monitoringStopped?.let { prefs[Keys.NOTIFY_MONITORING_STOPPED] = it }
            networkDisconnected?.let { prefs[Keys.NOTIFY_DISCONNECTED] = it }
            permissionRequired?.let { prefs[Keys.NOTIFY_PERMISSION] = it }
            scanFailure?.let { prefs[Keys.NOTIFY_SCAN_FAILURE] = it }
        }
    }

    suspend fun setTrustedBaseline(hash: String, snapshot: String, lockedAtEpochMs: Long) {
        context.shieldRadarDataStore.edit { prefs ->
            prefs[Keys.BASELINE_HASH] = hash
            prefs[Keys.BASELINE_SNAPSHOT] = snapshot
            prefs[Keys.BASELINE_LOCKED_AT] = lockedAtEpochMs
        }
    }

    suspend fun clearTrustedBaseline() {
        context.shieldRadarDataStore.edit { prefs ->
            prefs.remove(Keys.BASELINE_HASH)
            prefs.remove(Keys.BASELINE_SNAPSHOT)
            prefs.remove(Keys.BASELINE_LOCKED_AT)
        }
    }

    suspend fun clearAllPreferences() {
        context.shieldRadarDataStore.edit { it.clear() }
    }
}
