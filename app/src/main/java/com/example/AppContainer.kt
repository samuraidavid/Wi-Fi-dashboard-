package com.example

import android.content.Context
import com.example.data.local.ShieldRadarDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.ShieldRadarRepository
import com.example.network.NetworkInfoProvider
import com.example.network.RouterIntegration
import com.example.network.SubnetScanner
import com.example.network.TpLinkWr840nV5Integration
import com.example.network.WifiRttChecker
import com.example.network.WifiTelemetryTracker
import com.example.service.NotificationHelper

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: ShieldRadarDatabase = ShieldRadarDatabase.getInstance(appContext)
    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val notificationHelper: NotificationHelper = NotificationHelper(appContext).also {
        it.ensureChannels()
    }
    val networkInfoProvider: NetworkInfoProvider = NetworkInfoProvider(appContext)
    val subnetScanner: SubnetScanner = SubnetScanner(appContext)
    val routerIntegration: RouterIntegration = TpLinkWr840nV5Integration()
    val wifiRttChecker: WifiRttChecker = WifiRttChecker(appContext)
    val wifiTelemetryTracker: WifiTelemetryTracker = WifiTelemetryTracker(appContext)

    val repository: ShieldRadarRepository = ShieldRadarRepository(
        dao = database.dao(),
        settingsRepository = settingsRepository,
        scanner = subnetScanner,
        notificationHelper = notificationHelper
    )
}
