package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ALERTS = "shield_radar_alerts"
        const val CHANNEL_MONITORING = "shield_radar_monitoring"
        const val CHANNEL_STATUS = "shield_radar_status"

        const val NOTIF_ID_MONITORING = 1001
        const val NOTIF_ID_MONITORING_STOPPED = 1002
        const val NOTIF_ID_DISCONNECTED = 1003
        const val NOTIF_ID_PERMISSION = 1004
        const val NOTIF_ID_SCAN_FAILURE = 1005
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alerts_desc)
            enableVibration(true)
        }

        val monitoringChannel = NotificationChannel(
            CHANNEL_MONITORING,
            context.getString(R.string.channel_monitoring_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_monitoring_desc)
            setShowBadge(false)
        }

        val statusChannel = NotificationChannel(
            CHANNEL_STATUS,
            context.getString(R.string.channel_status_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_status_desc)
        }

        manager.createNotificationChannel(alertsChannel)
        manager.createNotificationChannel(monitoringChannel)
        manager.createNotificationChannel(statusChannel)
    }

    fun buildMonitoringNotification(
        statusLine: String,
        nextScanLine: String?
    ): Notification {
        ensureChannels()
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, NetworkMonitoringService::class.java).apply {
                action = NetworkMonitoringService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (nextScanLine != null) "$statusLine · $nextScanLine" else statusLine
        return NotificationCompat.Builder(context, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle("Shield Radar Monitoring Active")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(
                R.drawable.ic_stat_shield,
                context.getString(R.string.action_stop_monitoring),
                stopIntent
            )
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun notifyUnknownDevice(notificationId: Int, title: String, message: String): Boolean {
        return postSafely(
            id = notificationId,
            channel = CHANNEL_ALERTS,
            title = title,
            message = message,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyMonitoringStoppedUnexpectedly(reason: String): Boolean {
        return postSafely(
            id = NOTIF_ID_MONITORING_STOPPED,
            channel = CHANNEL_STATUS,
            title = "Monitoring Stopped Unexpectedly",
            message = reason,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyNetworkDisconnected(): Boolean {
        return postSafely(
            id = NOTIF_ID_DISCONNECTED,
            channel = CHANNEL_STATUS,
            title = "Wi-Fi Disconnected",
            message = "Active local network monitoring paused because Wi-Fi is no longer connected.",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyPermissionRequired(missing: String): Boolean {
        return postSafely(
            id = NOTIF_ID_PERMISSION,
            channel = CHANNEL_STATUS,
            title = "Permission Required",
            message = "Shield Radar needs $missing to read full network details or send alerts.",
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyScanFailure(reason: String): Boolean {
        return postSafely(
            id = NOTIF_ID_SCAN_FAILURE,
            channel = CHANNEL_STATUS,
            title = "Network Scan Failed",
            message = reason,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    private fun postSafely(
        id: Int,
        channel: String,
        title: String,
        message: String,
        priority: Int
    ): Boolean {
        ensureChannels()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val openIntent = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(priority)
            .setContentIntent(openIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        }.getOrDefault(false)
    }
}
