package com.example.network

import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import com.example.data.model.WifiRttStatus
import com.example.service.PermissionHelper

/**
 * Performs genuine runtime Android Wi-Fi RTT (IEEE 802.11mc / FTM) hardware & permission checks.
 * Never fabricates distances or converts RSSI into physical coordinates.
 */
class WifiRttChecker(private val context: Context) {

    fun checkCapability(): WifiRttStatus {
        val unavailableMsg = "Precise Wi-Fi RTT positioning is unavailable on the current hardware."
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return WifiRttStatus(
                featureDeclared = false,
                isManagerAvailable = false,
                hasRequiredPermissions = false,
                summaryMessage = unavailableMsg,
                detailNotes = "Android 9 (API 28) or newer is required for Wi-Fi RTT (IEEE 802.11mc). Even on newer devices, both the phone chipset and the Wi-Fi router must support FTM."
            )
        }

        val pm = context.packageManager
        val hasFeature = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
        val rttManager = if (hasFeature) {
            context.getSystemService(WifiRttManager::class.java)
        } else null
        val isAvailable = rttManager?.isAvailable == true
        val hasPerms = PermissionHelper.hasRttPermissions(context)

        return when {
            !hasFeature -> WifiRttStatus(
                featureDeclared = false,
                isManagerAvailable = false,
                hasRequiredPermissions = hasPerms,
                summaryMessage = unavailableMsg,
                detailNotes = "PackageManager.FEATURE_WIFI_RTT is false on this device. Additionally, TP-Link TL-WR840N V5 does not advertise IEEE 802.11mc/FTM support. Signal strength (RSSI) is never shown as precise distance."
            )
            !hasPerms -> WifiRttStatus(
                featureDeclared = true,
                isManagerAvailable = isAvailable,
                hasRequiredPermissions = false,
                summaryMessage = unavailableMsg,
                detailNotes = "Device declares Wi-Fi RTT support, but required location/nearby Wi-Fi permissions are not granted. Note that TP-Link TL-WR840N V5 does not support IEEE 802.11mc/FTM ranging."
            )
            !isAvailable -> WifiRttStatus(
                featureDeclared = true,
                isManagerAvailable = false,
                hasRequiredPermissions = true,
                summaryMessage = unavailableMsg,
                detailNotes = "WifiRttManager is currently unavailable (Wi-Fi or Location services may be disabled, or the hardware driver does not expose RTT). Compatible 802.11mc access points are also required."
            )
            else -> WifiRttStatus(
                featureDeclared = true,
                isManagerAvailable = true,
                hasRequiredPermissions = true,
                summaryMessage = "Wi-Fi RTT hardware is ready, but no IEEE 802.11mc/FTM responder AP is verified.",
                detailNotes = "Your phone reports Wi-Fi RTT availability. However, the TP-Link TL-WR840N V5 must NOT be assumed to support 802.11mc/FTM. No simulated distances or coordinates are shown.",
                compatibleApDetected = false,
                measuredDistanceMeters = null
            )
        }
    }
}
