package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.PermissionStatusItem

object PermissionHelper {

    fun hasFineLocation(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNearbyWifi(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasRttPermissions(context: Context): Boolean {
        return hasFineLocation(context) && hasNearbyWifi(context)
    }

    fun missingRuntimePermissions(context: Context): List<String> {
        val missing = mutableListOf<String>()
        if (!hasFineLocation(context)) missing.add("Location (for Wi-Fi SSID & RTT)")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNearbyWifi(context)) {
            missing.add("Nearby Wi-Fi Devices")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission(context)) {
            missing.add("Notifications")
        }
        return missing
    }

    fun requiredRuntimePermissionArray(): Array<String> {
        val list = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list.toTypedArray()
    }

    fun buildPermissionStatusList(context: Context): List<PermissionStatusItem> {
        val items = mutableListOf(
            PermissionStatusItem(
                key = "internet",
                title = "Local Network Access",
                permissionName = Manifest.permission.INTERNET,
                purpose = "Allows sending gentle ICMP/TCP discovery probes to devices on your own Wi-Fi subnet. No data is sent to external servers.",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED,
                isRuntimePermission = false
            ),
            PermissionStatusItem(
                key = "network_state",
                title = "Network & Wi-Fi State",
                permissionName = "${Manifest.permission.ACCESS_NETWORK_STATE}, ${Manifest.permission.ACCESS_WIFI_STATE}",
                purpose = "Detects whether Wi-Fi is connected and reads local IPv4, gateway, subnet prefix, and link metrics.",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_NETWORK_STATE) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_WIFI_STATE) == PackageManager.PERMISSION_GRANTED,
                isRuntimePermission = false
            ),
            PermissionStatusItem(
                key = "multicast",
                title = "Local Multicast (mDNS)",
                permissionName = Manifest.permission.CHANGE_WIFI_MULTICAST_STATE,
                purpose = "Briefly receives local mDNS/DNS-SD service broadcasts so devices advertising names can be identified.",
                isGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CHANGE_WIFI_MULTICAST_STATE) == PackageManager.PERMISSION_GRANTED,
                isRuntimePermission = false
            ),
            PermissionStatusItem(
                key = "fgs",
                title = "Connected-Device Foreground Service",
                permissionName = Manifest.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE,
                purpose = "Required on Android 14–16+ to run user-enabled automatic local-network monitoring with a visible ongoing notification.",
                isGranted = true,
                isRuntimePermission = false
            ),
            PermissionStatusItem(
                key = "fine_location",
                title = "Precise Location (Wi-Fi SSID & RTT)",
                permissionName = Manifest.permission.ACCESS_FINE_LOCATION,
                purpose = "Android requires Location permission to read the connected Wi-Fi SSID name and check Wi-Fi RTT availability. Shield Radar never tracks your GPS coordinates.",
                isGranted = hasFineLocation(context),
                isRuntimePermission = true
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            items.add(
                PermissionStatusItem(
                    key = "nearby_wifi",
                    title = "Nearby Wi-Fi Devices",
                    permissionName = Manifest.permission.NEARBY_WIFI_DEVICES,
                    purpose = "Required on Android 13+ for Wi-Fi RTT hardware capability checks and local Wi-Fi metadata.",
                    isGranted = hasNearbyWifi(context),
                    isRuntimePermission = true
                )
            )
            items.add(
                PermissionStatusItem(
                    key = "notifications",
                    title = "Security Alert Notifications",
                    permissionName = Manifest.permission.POST_NOTIFICATIONS,
                    purpose = "Delivers alerts for unknown devices, Wi-Fi disconnection, scan failures, and active monitoring status.",
                    isGranted = hasNotificationPermission(context),
                    isRuntimePermission = true
                )
            )
        }
        return items
    }
}
