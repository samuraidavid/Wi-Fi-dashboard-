package com.example.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.service.PermissionHelper
import com.example.ui.screens.AboutPrivacyScreen
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceDetailsScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.PermissionsGuideScreen
import com.example.ui.screens.RadarTopologyScreen
import com.example.ui.screens.RouterIntegrationScreen
import com.example.ui.screens.ScanHistoryScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SecurityIntelScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.PanelSlate
import com.example.ui.theme.VoidNavy
import com.example.ui.viewmodel.ShieldRadarViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShieldRadarApp(
    viewModel: ShieldRadarViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.SPLASH

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.statusBanner.collectAsStateWithLifecycle()
    val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var menuExpanded by remember { mutableStateOf(false) }

    // Refresh permissions & network state whenever app returns to foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemState()
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val isSplash = currentRoute == Routes.SPLASH
    val isTopLevel = TopLevelDestination.entries.any { it.route == currentRoute }

    val screenTitle = when {
        currentRoute == Routes.DASHBOARD -> "Shield Radar"
        currentRoute == Routes.SCANNER -> "Network Scanner"
        currentRoute == Routes.RADAR -> "Network Topology"
        currentRoute == Routes.DEVICES -> "Device Inventory"
        currentRoute == Routes.ALERTS -> "Unknown Device Alerts"
        currentRoute.startsWith("device_details") -> "Device Details"
        currentRoute == Routes.SCAN_HISTORY -> "Scan History"
        currentRoute == Routes.ROUTER -> "Router Integration"
        currentRoute == Routes.SETTINGS -> "Settings"
        currentRoute == Routes.PERMISSIONS -> "Permissions Guide"
        currentRoute == Routes.ABOUT -> "About & Privacy"
        currentRoute == Routes.SECURITY_INTEL -> "Security Intel"
        else -> "Shield Radar"
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp && !isSplash

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = VoidNavy,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (!isSplash) {
                    TopAppBar(
                        title = {
                            Text(
                                text = screenTitle,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            if (!isTopLevel) {
                                IconButton(
                                    onClick = { navController.popBackStack() },
                                    modifier = Modifier.testTag("topbar_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Navigate back"
                                    )
                                }
                            }
                        },
                        actions = {
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.testTag("topbar_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "More screens"
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Security Intel") },
                                        leadingIcon = { Icon(Icons.Outlined.Shield, null) },
                                        onClick = {
                                            menuExpanded = false
                                            navController.navigate(Routes.SECURITY_INTEL)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Scan History") },
                                        leadingIcon = { Icon(Icons.Outlined.History, null) },
                                        onClick = {
                                            menuExpanded = false
                                            navController.navigate(Routes.SCAN_HISTORY)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Router Integration") },
                                        leadingIcon = { Icon(Icons.Outlined.Router, null) },
                                        onClick = {
                                            menuExpanded = false
                                            navController.navigate(Routes.ROUTER)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Settings") },
                                        leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                        onClick = {
                                            menuExpanded = false
                                            navController.navigate(Routes.SETTINGS)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Permissions Guide") },
                                        leadingIcon = { Icon(Icons.Outlined.Security, null) },
                                        onClick = {
                                            menuExpanded = false
                                            navController.navigate(Routes.PERMISSIONS)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("About & Privacy") },
                                        leadingIcon = { Icon(Icons.Outlined.Info, null) },
                                        onClick = {
                                            menuExpanded = false
                                            navController.navigate(Routes.ABOUT)
                                        }
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = PanelSlate,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            },
            bottomBar = {
                if (!isSplash && !useRail) {
                    NavigationBar(
                        containerColor = PanelSlate,
                        tonalElevation = 0.dp
                    ) {
                        TopLevelDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    if (dest == TopLevelDestination.ALERTS && uiState.openAlertCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(uiState.openAlertCount.coerceAtMost(99).toString())
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = NeonCyanContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = PanelSlate,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TopLevelDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.SPLASH,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = if (isSplash) 2000.dp else 720.dp)
                    ) {
                        composable(Routes.SPLASH) {
                            SplashScreen(
                                onFinished = {
                                    navController.navigate(Routes.DASHBOARD) {
                                        popUpTo(Routes.SPLASH) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.DASHBOARD) {
                            DashboardScreen(
                                uiState = uiState,
                                onAuthorizeChanged = viewModel::setScanAuthorized,
                                onScanClick = {
                                    viewModel.startManualScan()
                                    navigateTopLevel(Routes.SCANNER)
                                },
                                onStartMonitoring = viewModel::startMonitoring,
                                onStopMonitoring = viewModel::stopMonitoring,
                                onNavigateToScanner = { navigateTopLevel(Routes.SCANNER) },
                                onNavigateToDevices = { navigateTopLevel(Routes.DEVICES) },
                                onNavigateToAlerts = { navigateTopLevel(Routes.ALERTS) },
                                onNavigateToHistory = { navController.navigate(Routes.SCAN_HISTORY) },
                                onNavigateToRouter = { navController.navigate(Routes.ROUTER) },
                                onNavigateToPermissions = { navController.navigate(Routes.PERMISSIONS) },
                                onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                                onNavigateToAbout = { navController.navigate(Routes.ABOUT) },
                                onNavigateToIntel = { navController.navigate(Routes.SECURITY_INTEL) },
                                onRequestPermissions = {
                                    permissionLauncher.launch(PermissionHelper.requiredRuntimePermissionArray())
                                }
                            )
                        }

                        composable(Routes.SCANNER) {
                            ScannerScreen(
                                uiState = uiState,
                                onAuthorizeChanged = viewModel::setScanAuthorized,
                                onStartScan = viewModel::startManualScan,
                                onCancelScan = viewModel::cancelScan
                            )
                        }

                        composable(Routes.RADAR) {
                            RadarTopologyScreen(
                                uiState = uiState,
                                onDeviceTap = { id -> navController.navigate(Routes.deviceDetails(id)) },
                                onRefreshRtt = viewModel::refreshRttStatus
                            )
                        }

                        composable(Routes.DEVICES) {
                            DevicesScreen(
                                devices = uiState.devices,
                                onDeviceClick = { id -> navController.navigate(Routes.deviceDetails(id)) },
                                onToggleTrusted = viewModel::setDeviceTrusted
                            )
                        }

                        composable(Routes.ALERTS) {
                            AlertsScreen(
                                alerts = uiState.allAlerts,
                                onApprove = viewModel::approveAlert,
                                onDismiss = viewModel::dismissAlert,
                                onInspectDevice = { id -> navController.navigate(Routes.deviceDetails(id)) }
                            )
                        }

                        composable(
                            route = Routes.DEVICE_DETAILS,
                            arguments = listOf(navArgument("deviceId") { type = NavType.LongType })
                        ) { entry ->
                            val deviceId = entry.arguments?.getLong("deviceId") ?: -1L
                            val device by remember(deviceId) { viewModel.observeDevice(deviceId) }
                                .collectAsStateWithLifecycle(initialValue = null)
                            val events by remember(deviceId) { viewModel.observeDeviceEvents(deviceId) }
                                .collectAsStateWithLifecycle(initialValue = emptyList())

                            DeviceDetailsScreen(
                                device = device,
                                events = events,
                                onBack = { navController.popBackStack() },
                                onToggleTrusted = { trusted -> viewModel.setDeviceTrusted(deviceId, trusted) },
                                onRename = { newName -> viewModel.renameDevice(deviceId, newName) },
                                onSaveNotes = { notes -> viewModel.updateDeviceNotes(deviceId, notes) },
                                onRemove = { viewModel.removeDevice(deviceId) },
                                gatewayIp = uiState.network.gatewayIp
                            )
                        }

                        composable(Routes.SCAN_HISTORY) {
                            ScanHistoryScreen(
                                sessions = uiState.scanSessions,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.ROUTER) {
                            RouterIntegrationScreen(
                                capability = viewModel.routerCapability,
                                importPreview = importPreview,
                                onPreviewJson = viewModel::previewJsonImport,
                                onPreviewCsv = viewModel::previewCsvImport,
                                onConfirmImport = viewModel::confirmImportPreview,
                                onClearPreview = viewModel::clearImportPreview,
                                onManualAdd = viewModel::addManualDhcpEntry,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                preferences = uiState.preferences,
                                onAlertModeChanged = viewModel::setAlertSensitivity,
                                onMonitoringIntervalChanged = viewModel::setMonitoringInterval,
                                onToggleUnknownNotif = { viewModel.updateNotificationToggle(unknownDevice = it) },
                                onToggleStoppedNotif = { viewModel.updateNotificationToggle(monitoringStopped = it) },
                                onToggleDisconnectNotif = { viewModel.updateNotificationToggle(networkDisconnected = it) },
                                onTogglePermissionNotif = { viewModel.updateNotificationToggle(permissionRequired = it) },
                                onToggleFailureNotif = { viewModel.updateNotificationToggle(scanFailure = it) },
                                onOpenPermissionsGuide = { navController.navigate(Routes.PERMISSIONS) },
                                onOpenAbout = { navController.navigate(Routes.ABOUT) },
                                onClearLocalData = viewModel::clearLocalData,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.PERMISSIONS) {
                            PermissionsGuideScreen(
                                permissions = uiState.permissions,
                                onRequestRuntimePermissions = {
                                    permissionLauncher.launch(PermissionHelper.requiredRuntimePermissionArray())
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.ABOUT) {
                            AboutPrivacyScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.SECURITY_INTEL) {
                            SecurityIntelScreen(
                                uiState = uiState,
                                telemetry = telemetry,
                                onSampleTelemetry = viewModel::sampleTelemetryOnce,
                                onLockBaseline = viewModel::lockTrustedBaseline,
                                onClearBaseline = viewModel::clearTrustedBaseline,
                                onBuildJsonExport = viewModel::buildAuditJson,
                                onBuildCsvExport = viewModel::buildAuditCsv,
                                onShowMessage = viewModel::showMessage,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
