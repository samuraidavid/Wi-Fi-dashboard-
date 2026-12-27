package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val SPLASH = "splash"
    const val DASHBOARD = "dashboard"
    const val SCANNER = "scanner"
    const val RADAR = "radar"
    const val DEVICES = "devices"
    const val ALERTS = "alerts"
    const val DEVICE_DETAILS = "device_details/{deviceId}"
    const val SCAN_HISTORY = "scan_history"
    const val ROUTER = "router_integration"
    const val SETTINGS = "settings"
    const val PERMISSIONS = "permissions_guide"
    const val ABOUT = "about_privacy"
    const val SECURITY_INTEL = "security_intel"

    fun deviceDetails(deviceId: Long): String = "device_details/$deviceId"
}

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD(Routes.DASHBOARD, "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    SCANNER(Routes.SCANNER, "Scanner", Icons.Filled.Search, Icons.Outlined.Search, "nav_scanner"),
    RADAR(Routes.RADAR, "Radar", Icons.Filled.Radar, Icons.Outlined.Radar, "nav_radar"),
    DEVICES(Routes.DEVICES, "Devices", Icons.Filled.DevicesOther, Icons.Outlined.DevicesOther, "nav_devices"),
    ALERTS(Routes.ALERTS, "Alerts", Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive, "nav_alerts")
}
