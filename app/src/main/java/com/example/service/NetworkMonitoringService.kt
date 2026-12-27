package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.ShieldRadarApplication
import com.example.data.model.MonitoringState
import com.example.data.model.ScanTriggerType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * User-visible foreground service (connectedDevice) for automatic local Wi-Fi monitoring.
 * Honestly discloses Android 16+ / OEM battery throttling and stops cleanly on user action or Wi-Fi loss.
 */
class NetworkMonitoringService : Service() {

    companion object {
        const val ACTION_START = "com.shieldradar.app.action.START_MONITORING"
        const val ACTION_STOP = "com.shieldradar.app.action.STOP_MONITORING"

        private val _state = MutableStateFlow(MonitoringState())
        val state: StateFlow<MonitoringState> = _state.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, NetworkMonitoringService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, NetworkMonitoringService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        private fun formatShortTime(epochMs: Long): String {
            return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var stoppedByUser = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as ShieldRadarApplication
        val container = app.container

        if (intent?.action == ACTION_STOP) {
            stoppedByUser = true
            monitorJob?.cancel()
            serviceScope.launch {
                container.settingsRepository.setMonitoringState(
                    enabled = false,
                    nextScanEpochMs = null,
                    stoppedUnexpectedly = false
                )
            }
            _state.value = _state.value.copy(
                isActive = false,
                isServiceRunning = false,
                statusText = "Stopped by user",
                nextScanEpochMs = null,
                stoppedUnexpectedly = false
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        stoppedByUser = false
        val notif = container.notificationHelper.buildMonitoringNotification(
            statusLine = "Monitoring authorized Wi-Fi",
            nextScanLine = "Starting initial scan"
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.NOTIF_ID_MONITORING,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NotificationHelper.NOTIF_ID_MONITORING, notif)
            }
        } catch (ex: Exception) {
            serviceScope.launch {
                container.settingsRepository.setMonitoringState(
                    enabled = false,
                    nextScanEpochMs = null,
                    stoppedUnexpectedly = true
                )
                val prefs = container.settingsRepository.preferencesFlow.first()
                if (prefs.notifyMonitoringStopped) {
                    container.notificationHelper.notifyMonitoringStoppedUnexpectedly(
                        "Android blocked foreground monitoring (${ex.message ?: "restriction active"}). Run manual scans or allow unrestricted battery usage."
                    )
                }
            }
            _state.value = MonitoringState(
                isActive = false,
                isServiceRunning = false,
                statusText = "Restricted by Android OS",
                fallbackNotice = "Foreground monitoring could not start on this device/state. Manual scanning remains available.",
                stoppedUnexpectedly = true
            )
            stopSelf()
            return START_NOT_STICKY
        }

        startMonitoringLoop(container)
        return START_STICKY
    }

    private fun startMonitoringLoop(container: com.example.AppContainer) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val initialPrefs = container.settingsRepository.preferencesFlow.first()
            val intervalSec = initialPrefs.monitoringIntervalSeconds.coerceIn(60, 900)
            val fallbackText =
                "Android 16+ Doze & OEM battery savers may delay 1-minute scans while the screen is off. " +
                    "Target cadence is every ${intervalSec}s via foreground service."

            _state.value = MonitoringState(
                isActive = true,
                isServiceRunning = true,
                statusText = "Active (target every ${intervalSec}s)",
                intervalSeconds = intervalSec,
                fallbackNotice = fallbackText,
                stoppedUnexpectedly = false
            )

            while (isActive && !stoppedByUser) {
                val prefs = container.settingsRepository.preferencesFlow.first()
                if (!prefs.scanAuthorized) {
                    _state.value = _state.value.copy(
                        isActive = false,
                        isServiceRunning = false,
                        statusText = "Authorization required",
                        fallbackNotice = "Explicit network authorization was revoked. Monitoring stopped."
                    )
                    container.settingsRepository.setMonitoringState(false, null, stoppedUnexpectedly = true)
                    if (prefs.notifyPermissionRequired) {
                        container.notificationHelper.notifyPermissionRequired("explicit network authorization")
                    }
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                val snapshot = container.networkInfoProvider.getCurrentSnapshot()
                if (!snapshot.isWifiConnected) {
                    if (prefs.notifyNetworkDisconnected) {
                        container.notificationHelper.notifyNetworkDisconnected()
                    }
                    _state.value = _state.value.copy(
                        statusText = "Paused — No Wi-Fi connection",
                        nextScanEpochMs = System.currentTimeMillis() + (intervalSec * 1000L)
                    )
                    updateNotification("Paused — No Wi-Fi", "Will re-check shortly")
                } else {
                    val scanResult = container.repository.runScan(snapshot, ScanTriggerType.MONITORING)
                    val finishedAt = System.currentTimeMillis()
                    val nextAt = finishedAt + (intervalSec * 1000L)
                    container.settingsRepository.setMonitoringState(
                        enabled = true,
                        nextScanEpochMs = nextAt,
                        lastScanEpochMs = finishedAt,
                        stoppedUnexpectedly = false
                    )
                    val summary = scanResult.fold(
                        onSuccess = { "Last scan ${formatShortTime(finishedAt)} · ${it.totalFound} online" },
                        onFailure = { "Last scan failed: ${it.message ?: "error"}" }
                    )
                    _state.value = _state.value.copy(
                        isActive = true,
                        isServiceRunning = true,
                        statusText = summary,
                        lastScanEpochMs = finishedAt,
                        nextScanEpochMs = nextAt,
                        intervalSeconds = intervalSec,
                        fallbackNotice = fallbackText
                    )
                    updateNotification(summary, "Next est. ${formatShortTime(nextAt)}")
                }

                try {
                    delay(intervalSec * 1000L)
                } catch (_: CancellationException) {
                    break
                }
            }
        }
    }

    private fun updateNotification(status: String, nextLine: String?) {
        val app = application as ShieldRadarApplication
        val notif = app.container.notificationHelper.buildMonitoringNotification(status, nextLine)
        runCatching {
            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager?.notify(NotificationHelper.NOTIF_ID_MONITORING, notif)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // If user swipes away task while monitoring is active, keep honest notice if OS stops us
    }

    override fun onDestroy() {
        val wasUnexpected = _state.value.isActive && !stoppedByUser
        monitorJob?.cancel()
        if (wasUnexpected) {
            val app = application as ShieldRadarApplication
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                app.container.settingsRepository.setMonitoringState(
                    enabled = false,
                    nextScanEpochMs = null,
                    stoppedUnexpectedly = true
                )
                val prefs = app.container.settingsRepository.preferencesFlow.first()
                if (prefs.notifyMonitoringStopped) {
                    app.container.notificationHelper.notifyMonitoringStoppedUnexpectedly(
                        "Android stopped background monitoring to save resources or due to app closure."
                    )
                }
            }
            _state.value = _state.value.copy(
                isActive = false,
                isServiceRunning = false,
                statusText = "Stopped unexpectedly",
                nextScanEpochMs = null,
                stoppedUnexpectedly = true
            )
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
