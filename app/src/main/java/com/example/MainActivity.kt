package com.example

import android.Manifest
import android.app.Activity
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.NetPulseViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceDetailScreen
import com.example.ui.screens.DevicesAndMapScreen
import com.example.ui.screens.HistoryAndCompareScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SecurityScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TrafficScreen
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NetPulseTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted

object Routes {
    const val DASHBOARD = "dashboard"
    const val DEVICES = "devices"
    const val DEVICES_MAP = "devices_map"
    const val SCANNER = "scanner"
    const val TRAFFIC = "traffic"
    const val SECURITY = "security"
    const val HISTORY = "history"
    const val COMPARE = "compare"
    const val SETTINGS = "settings"
    const val DEVICE_DETAIL = "device_detail/{ip}"

    fun deviceDetail(ip: String): String = "device_detail/${Uri.encode(ip)}"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NetPulseTheme {
                NetPulseApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetPulseApp(viewModel: NetPulseViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.DASHBOARD

    val snapshot by viewModel.networkSnapshot.collectAsStateWithLifecycle()
    val scanState by viewModel.subnetScanState.collectAsStateWithLifecycle()
    val portScanState by viewModel.portScanState.collectAsStateWithLifecycle()
    val devices by viewModel.latestDevices.collectAsStateWithLifecycle()
    val findings by viewModel.allFindings.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val unreadAlerts by viewModel.unreadAlertCount.collectAsStateWithLifecycle()
    val trafficSamples by viewModel.recentTrafficSamples.collectAsStateWithLifecycle()
    val dnsLogs by viewModel.recentDnsLogs.collectAsStateWithLifecycle()
    val sessions by viewModel.scanSessions.collectAsStateWithLifecycle()
    val comparison by viewModel.comparisonResult.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isVpnActive by viewModel.isVpnInspectorActive.collectAsStateWithLifecycle()
    val procNetReadable by viewModel.procNetReadable.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val tlsAuditReport by viewModel.tlsAuditReport.collectAsStateWithLifecycle()
    val isAuditingTls by viewModel.isAuditingTls.collectAsStateWithLifecycle()
    val gatewayIntegrityReport by viewModel.gatewayIntegrityReport.collectAsStateWithLifecycle()
    val isCheckingIntegrity by viewModel.isCheckingIntegrity.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissBanner()
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshNetworkSnapshot()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.updateSettings { it.copy(notificationsEnabled = granted) }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.toggleVpnDnsMonitor(true)
        }
    }

    fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val primaryTabs = listOf(
        NavTab(Routes.DASHBOARD, "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
        NavTab(Routes.DEVICES, "Devices", Icons.Filled.Devices, Icons.Outlined.Devices),
        NavTab(Routes.SCANNER, "Scanner", Icons.Filled.Radar, Icons.Outlined.Radar),
        NavTab(Routes.TRAFFIC, "Traffic", Icons.Filled.ShowChart, Icons.Outlined.ShowChart),
        NavTab(Routes.SECURITY, "Security", Icons.Filled.Security, Icons.Outlined.Security)
    )

    val allRailTabs = primaryTabs + listOf(
        NavTab(Routes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History),
        NavTab(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Security,
                                contentDescription = null,
                                tint = NeonGreen,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("NetPulse", style = MaterialTheme.typography.titleMedium)
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { navigateSingleTop(Routes.DEVICES_MAP) },
                            modifier = Modifier.testTag("topbar_map_button")
                        ) {
                            Icon(Icons.Filled.Hub, contentDescription = "Topology Map", tint = ElectricBlue)
                        }
                        IconButton(
                            onClick = { navigateSingleTop(Routes.HISTORY) },
                            modifier = Modifier.testTag("topbar_history_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadAlerts > 0) {
                                        Badge { Text(unreadAlerts.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.History, contentDescription = "History & Alerts")
                            }
                        }
                        IconButton(
                            onClick = { navigateSingleTop(Routes.SETTINGS) },
                            modifier = Modifier.testTag("topbar_settings_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = CharcoalSurface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = CharcoalSurface,
                        contentColor = NeonGreen
                    ) {
                        primaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route ||
                                (tab.route == Routes.DEVICES && currentRoute == Routes.DEVICES_MAP)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateSingleTop(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonGreen,
                                    selectedTextColor = NeonGreen,
                                    indicatorColor = CharcoalCard,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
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
                    NavigationRail(containerColor = CharcoalSurface) {
                        allRailTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateSingleTop(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.DASHBOARD,
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            snapshot = snapshot,
                            scanState = scanState,
                            devices = devices,
                            findings = findings,
                            alerts = alerts,
                            trafficSamples = trafficSamples,
                            isVpnActive = isVpnActive,
                            onStartScan = { viewModel.startSubnetDiscovery() },
                            onCancelScan = { viewModel.cancelSubnetDiscovery() },
                            onRequestLocation = {
                                locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            },
                            onOpenDevices = { navigateSingleTop(Routes.DEVICES) },
                            onOpenMap = { navigateSingleTop(Routes.DEVICES_MAP) },
                            onOpenCompare = { navigateSingleTop(Routes.COMPARE) },
                            onOpenHistory = { navigateSingleTop(Routes.HISTORY) },
                            onOpenSecurity = { navigateSingleTop(Routes.SECURITY) },
                            onDeviceClick = { ip -> navController.navigate(Routes.deviceDetail(ip)) }
                        )
                    }

                    composable(Routes.DEVICES) {
                        DevicesAndMapScreen(
                            devices = devices,
                            snapshot = snapshot,
                            scanState = scanState,
                            initialMapMode = false,
                            onStartScan = { viewModel.startSubnetDiscovery() },
                            onDeviceClick = { ip -> navController.navigate(Routes.deviceDetail(ip)) },
                            onPortScanDevice = { ip ->
                                viewModel.selectScannerTarget(ip)
                                navigateSingleTop(Routes.SCANNER)
                            }
                        )
                    }

                    composable(Routes.DEVICES_MAP) {
                        DevicesAndMapScreen(
                            devices = devices,
                            snapshot = snapshot,
                            scanState = scanState,
                            initialMapMode = true,
                            onStartScan = { viewModel.startSubnetDiscovery() },
                            onDeviceClick = { ip -> navController.navigate(Routes.deviceDetail(ip)) },
                            onPortScanDevice = { ip ->
                                viewModel.selectScannerTarget(ip)
                                navigateSingleTop(Routes.SCANNER)
                            }
                        )
                    }

                    composable(
                        route = Routes.DEVICE_DETAIL,
                        arguments = listOf(navArgument("ip") { type = NavType.StringType })
                    ) { entry ->
                        val ip = entry.arguments?.getString("ip").orEmpty()
                        val device by viewModel.observeDevice(ip).collectAsStateWithLifecycle(initialValue = null)
                        val history by viewModel.observeDeviceHistory(ip).collectAsStateWithLifecycle(initialValue = emptyList())
                        val ports by viewModel.observeDevicePorts(ip).collectAsStateWithLifecycle(initialValue = emptyList())
                        val deviceFindings by viewModel.observeDeviceFindings(ip).collectAsStateWithLifecycle(initialValue = emptyList())

                        DeviceDetailScreen(
                            ipAddress = ip,
                            device = device,
                            history = history,
                            ports = ports,
                            findings = deviceFindings,
                            snapshot = snapshot,
                            tlsReport = tlsAuditReport,
                            isAuditingTls = isAuditingTls,
                            onBack = { navController.popBackStack() },
                            onScanPorts = { target ->
                                viewModel.selectScannerTarget(target)
                                navigateSingleTop(Routes.SCANNER)
                                viewModel.startPortScan()
                            },
                            onAuditTls = { host, port -> viewModel.auditTlsEndpoint(host, port) }
                        )
                    }

                    composable(Routes.SCANNER) {
                        ScannerScreen(
                            state = portScanState,
                            discoveredDevices = devices,
                            onTargetChanged = { viewModel.selectScannerTarget(it) },
                            onModeChanged = { viewModel.updateCustomRangeMode(it) },
                            onCustomRangeChanged = { viewModel.updateCustomRangeText(it) },
                            onStartScan = { viewModel.startPortScan() },
                            onCancelScan = { viewModel.cancelPortScan() },
                            onExportResults = { viewModel.exportPortScanCsv() }
                        )
                    }

                    composable(Routes.TRAFFIC) {
                        TrafficScreen(
                            snapshot = snapshot,
                            samples = trafficSamples,
                            dnsLogs = dnsLogs,
                            procNetReadable = procNetReadable,
                            isVpnActive = isVpnActive,
                            onToggleVpn = { enable ->
                                if (enable) {
                                    val prepareIntent = viewModel.prepareVpnIntent()
                                    if (prepareIntent != null) {
                                        vpnPermissionLauncher.launch(prepareIntent)
                                    } else {
                                        viewModel.toggleVpnDnsMonitor(true)
                                    }
                                } else {
                                    viewModel.toggleVpnDnsMonitor(false)
                                }
                            }
                        )
                    }

                    composable(Routes.SECURITY) {
                        SecurityScreen(
                            devices = devices,
                            findings = findings,
                            snapshot = snapshot,
                            integrityReport = gatewayIntegrityReport,
                            isCheckingIntegrity = isCheckingIntegrity,
                            tlsReport = tlsAuditReport,
                            isAuditingTls = isAuditingTls,
                            onRunIntegrityCheck = { viewModel.runGatewayIntegrityCheck() },
                            onAuditTls = { host, port -> viewModel.auditTlsEndpoint(host, port) },
                            onDeviceClick = { ip -> navController.navigate(Routes.deviceDetail(ip)) },
                            onExportPdf = { viewModel.exportPdfReport() },
                            onExportCsv = { viewModel.exportCsvReport() }
                        )
                    }

                    composable(Routes.HISTORY) {
                        HistoryAndCompareScreen(
                            sessions = sessions,
                            alerts = alerts,
                            comparison = comparison,
                            initialCompareMode = false,
                            onAutoCompare = { viewModel.autoCompareLatestTwo() },
                            onSelectComparePair = { baseId, tgtId -> viewModel.compareScans(baseId, tgtId) },
                            onMarkAlertsRead = { viewModel.markAllAlertsRead() },
                            onExportPdf = { viewModel.exportPdfReport() },
                            onExportCsv = { viewModel.exportCsvReport() }
                        )
                    }

                    composable(Routes.COMPARE) {
                        HistoryAndCompareScreen(
                            sessions = sessions,
                            alerts = alerts,
                            comparison = comparison,
                            initialCompareMode = true,
                            onAutoCompare = { viewModel.autoCompareLatestTwo() },
                            onSelectComparePair = { baseId, tgtId -> viewModel.compareScans(baseId, tgtId) },
                            onMarkAlertsRead = { viewModel.markAllAlertsRead() },
                            onExportPdf = { viewModel.exportPdfReport() },
                            onExportCsv = { viewModel.exportCsvReport() }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            snapshot = snapshot,
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onRequestLocationPermission = {
                                locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onClearHistory = { viewModel.clearAllHistory() }
                        )
                    }
                }
            }
        }
    }
}
