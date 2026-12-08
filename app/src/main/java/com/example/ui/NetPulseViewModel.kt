package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.NetPulseApplication
import com.example.alerts.AlertNotifier
import com.example.data.local.AlertEventEntity
import com.example.data.local.DiscoveredDeviceEntity
import com.example.data.local.DnsLogEntity
import com.example.data.local.PortScanResultEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.local.SecurityFindingEntity
import com.example.data.local.TrafficSampleEntity
import com.example.data.preferences.MonitorSettings
import com.example.data.repository.ScanComparisonResult
import com.example.export.ReportExporter
import com.example.network.DiscoveryProgress
import com.example.network.GatewayIntegrityChecker
import com.example.network.GatewayIntegrityReport
import com.example.network.LiveTrafficMonitor
import com.example.network.LocalNetworkSnapshot
import com.example.network.NetPulseVpnService
import com.example.network.NetworkDiscoveryEngine
import com.example.network.NetworkInfoProvider
import com.example.network.PortCatalog
import com.example.network.PortScanProgress
import com.example.network.PortScannerEngine
import com.example.network.SecurityAssessmentEngine
import com.example.network.TlsAuditReport
import com.example.network.TlsAuditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SubnetScanUiState(
    val isScanning: Boolean = false,
    val scannedHosts: Int = 0,
    val totalHosts: Int = 0,
    val foundCount: Int = 0,
    val currentTarget: String = "",
    val lastError: String? = null
)

data class PortScanUiState(
    val targetIp: String = "",
    val portRangeInput: String = "common",
    val useCustomRange: Boolean = false,
    val customRangeText: String = "1-1024",
    val isScanning: Boolean = false,
    val scannedPorts: Int = 0,
    val totalPorts: Int = 0,
    val openCount: Int = 0,
    val currentPort: Int = 0,
    val activeResults: List<PortScanResultEntity> = emptyList(),
    val errorMessage: String? = null
)

class NetPulseViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NetPulseApplication
    private val repo = app.repository
    private val settingsStore = app.settingsDataStore
    private val networkInfoProvider = NetworkInfoProvider(application)
    private val discoveryEngine = NetworkDiscoveryEngine(application)
    private val portScannerEngine = PortScannerEngine()
    private val trafficMonitor = LiveTrafficMonitor()

    val settings: StateFlow<MonitorSettings> = settingsStore.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        MonitorSettings()
    )

    val scanSessions: StateFlow<List<ScanSessionEntity>> = repo.scanSessions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val latestSession: StateFlow<ScanSessionEntity?> = repo.latestScanSession.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    val latestDevices: StateFlow<List<DiscoveredDeviceEntity>> = repo.latestDevices.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val allFindings: StateFlow<List<SecurityFindingEntity>> = repo.allFindings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val allOpenPorts: StateFlow<List<PortScanResultEntity>> = repo.allOpenPorts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val alerts: StateFlow<List<AlertEventEntity>> = repo.alerts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val unreadAlertCount: StateFlow<Int> = repo.unreadAlertCount.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0
    )

    val recentTrafficSamples: StateFlow<List<TrafficSampleEntity>> = repo.recentTrafficSamples.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val recentDnsLogs: StateFlow<List<DnsLogEntity>> = repo.recentDnsLogs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val isVpnInspectorActive: StateFlow<Boolean> = NetPulseVpnService.isRunning

    private val _networkSnapshot = MutableStateFlow(networkInfoProvider.getSnapshot())
    val networkSnapshot: StateFlow<LocalNetworkSnapshot> = _networkSnapshot.asStateFlow()

    private val _subnetScanState = MutableStateFlow(SubnetScanUiState())
    val subnetScanState: StateFlow<SubnetScanUiState> = _subnetScanState.asStateFlow()

    private val _portScanState = MutableStateFlow(PortScanUiState())
    val portScanState: StateFlow<PortScanUiState> = _portScanState.asStateFlow()

    private val _procNetReadable = MutableStateFlow(false)
    val procNetReadable: StateFlow<Boolean> = _procNetReadable.asStateFlow()

    private val _comparisonResult = MutableStateFlow<ScanComparisonResult?>(null)
    val comparisonResult: StateFlow<ScanComparisonResult?> = _comparisonResult.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _tlsAuditReport = MutableStateFlow<TlsAuditReport?>(null)
    val tlsAuditReport: StateFlow<TlsAuditReport?> = _tlsAuditReport.asStateFlow()

    private val _isAuditingTls = MutableStateFlow(false)
    val isAuditingTls: StateFlow<Boolean> = _isAuditingTls.asStateFlow()

    private val _gatewayIntegrityReport = MutableStateFlow<GatewayIntegrityReport?>(null)
    val gatewayIntegrityReport: StateFlow<GatewayIntegrityReport?> = _gatewayIntegrityReport.asStateFlow()

    private val _isCheckingIntegrity = MutableStateFlow(false)
    val isCheckingIntegrity: StateFlow<Boolean> = _isCheckingIntegrity.asStateFlow()

    private var discoveryJob: Job? = null
    private var portScanJob: Job? = null

    init {
        refreshNetworkSnapshot()
        startTrafficLoop()
    }

    fun refreshNetworkSnapshot() {
        val snap = networkInfoProvider.getSnapshot()
        _networkSnapshot.value = snap
        if (_portScanState.value.targetIp.isBlank() && snap.gatewayIp != "-") {
            _portScanState.value = _portScanState.value.copy(targetIp = snap.gatewayIp)
        }
    }

    private fun startTrafficLoop() {
        viewModelScope.launch {
            while (isActive) {
                val cfg = settings.value
                val snap = networkInfoProvider.getSnapshot()
                _networkSnapshot.value = snap

                if (cfg.autoMonitorTraffic && snap.isConnected) {
                    val dnsCount = recentDnsLogs.value.count {
                        it.timestamp >= System.currentTimeMillis() - 60_000L
                    }
                    val (sample, procOk) = trafficMonitor.captureSample(snap.gatewayIp, dnsCount)
                    _procNetReadable.value = procOk
                    repo.recordTrafficSample(sample)

                    if (sample.gatewayLatencyMs > cfg.highLatencyThresholdMs) {
                        emitAlert(
                            type = "HIGH_LATENCY",
                            severity = "MEDIUM",
                            title = "High Gateway Latency (${sample.gatewayLatencyMs} ms)",
                            message = "RTT to ${snap.gatewayIp} exceeded threshold (${cfg.highLatencyThresholdMs} ms).",
                            deviceIp = snap.gatewayIp
                        )
                    }
                }
                delay(1800L)
            }
        }
    }

    fun startSubnetDiscovery() {
        if (discoveryJob?.isActive == true) return
        val snap = networkInfoProvider.getSnapshot()
        _networkSnapshot.value = snap
        if (!snap.isConnected) {
            _subnetScanState.value = SubnetScanUiState(lastError = "Connect to Wi-Fi or Ethernet to scan the local subnet.")
            return
        }

        discoveryJob = viewModelScope.launch {
            val previousSessions = repo.getRecentSessions(1)
            val prevDevices = if (previousSessions.isNotEmpty()) {
                repo.getDevicesForScan(previousSessions.first().id)
            } else {
                emptyList()
            }
            val prevSession = previousSessions.firstOrNull()

            if (prevSession != null && prevSession.gatewayIp != snap.gatewayIp && snap.gatewayIp != "-") {
                emitAlert(
                    type = "NETWORK_CHANGE",
                    severity = "MEDIUM",
                    title = "Network Gateway Changed",
                    message = "Gateway shifted from ${prevSession.gatewayIp} to ${snap.gatewayIp} (${snap.networkName}).",
                    deviceIp = snap.gatewayIp
                )
            }

            val scanId = repo.createScanSession(
                ScanSessionEntity(
                    timestamp = System.currentTimeMillis(),
                    networkName = snap.networkName,
                    interfaceName = snap.interfaceName,
                    localIp = snap.localIp,
                    gatewayIp = snap.gatewayIp,
                    subnetCidr = snap.subnetCidr,
                    dnsServers = snap.dnsServers.joinToString(", ").ifBlank { "None" },
                    deviceCount = 0,
                    openPortCount = 0,
                    highRiskCount = 0,
                    durationMs = 0L
                )
            )

            _subnetScanState.value = SubnetScanUiState(isScanning = true)

            discoveryEngine.discoverSubnet(
                scanId = scanId,
                snapshot = snap,
                probeTimeoutMs = settings.value.hostProbeTimeoutMs
            ).collect { progress ->
                when (progress) {
                    is DiscoveryProgress.Scanning -> {
                        _subnetScanState.value = SubnetScanUiState(
                            isScanning = true,
                            scannedHosts = progress.scannedCount,
                            totalHosts = progress.totalCount,
                            foundCount = progress.foundCount,
                            currentTarget = progress.currentTarget
                        )
                    }
                    is DiscoveryProgress.Completed -> {
                        repo.saveDevices(progress.devices)
                        repo.updateSessionSummary(
                            scanId = scanId,
                            deviceCount = progress.devices.size,
                            openPortCount = 0,
                            highRiskCount = 0,
                            durationMs = progress.durationMs
                        )
                        evaluateDiscoveryDeltas(prevDevices, progress.devices)
                        _subnetScanState.value = SubnetScanUiState(
                            isScanning = false,
                            scannedHosts = progress.devices.size,
                            totalHosts = progress.devices.size,
                            foundCount = progress.devices.size
                        )
                        // Automatically audit the gateway & discovered devices with common port checks in background
                        runQuickPortAuditOnDevices(scanId, progress.devices.take(8))
                    }
                }
            }
        }
    }

    fun cancelSubnetDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
        _subnetScanState.value = _subnetScanState.value.copy(isScanning = false)
    }

    private suspend fun runQuickPortAuditOnDevices(
        scanId: Long,
        devices: List<DiscoveredDeviceEntity>
    ) {
        val quickPorts = listOf(21, 22, 23, 53, 80, 443, 445, 554, 1883, 3389, 5900, 6379, 8080, 8443, 9100)
        var totalOpen = 0
        var highRiskDevices = 0

        for (device in devices) {
            if (!device.isOnline) continue
            var completedResults: List<PortScanResultEntity> = emptyList()
            portScannerEngine.scanPorts(
                scanId = scanId,
                targetIp = device.ipAddress,
                ports = quickPorts,
                timeoutMs = 280
            ).collect { p ->
                if (p is PortScanProgress.Completed) {
                    completedResults = p.results
                }
            }
            val openOnly = completedResults.filter { it.status == "OPEN" }
            totalOpen += openOnly.size
            val summary = SecurityAssessmentEngine.assessDevice(scanId, device.ipAddress, openOnly)
            if (summary.riskLevel == "HIGH" || summary.riskLevel == "CRITICAL") {
                highRiskDevices++
                emitAlert(
                    type = "HIGH_RISK_PORT",
                    severity = summary.riskLevel,
                    title = "${summary.riskLevel} Exposure on ${device.ipAddress}",
                    message = "Detected ${openOnly.size} open port(s): ${openOnly.joinToString { "${it.port}/${it.serviceName}" }}",
                    deviceIp = device.ipAddress
                )
            }
            repo.replaceDevicePortAndFindings(
                scanId = scanId,
                deviceIp = device.ipAddress,
                ports = completedResults,
                findings = summary.findings,
                riskLevel = summary.riskLevel,
                riskScore = summary.riskScore
            )
        }
        repo.updateSessionSummary(
            scanId = scanId,
            deviceCount = devices.size,
            openPortCount = totalOpen,
            highRiskCount = highRiskDevices,
            durationMs = 0L
        )
    }

    private suspend fun evaluateDiscoveryDeltas(
        previous: List<DiscoveredDeviceEntity>,
        current: List<DiscoveredDeviceEntity>
    ) {
        if (previous.isEmpty()) return
        val cfg = settings.value
        val prevIps = previous.map { it.ipAddress }.toSet()
        val currIps = current.map { it.ipAddress }.toSet()

        if (cfg.notifyNewDevice) {
            for (d in current) {
                if (d.ipAddress !in prevIps) {
                    emitAlert(
                        type = "NEW_DEVICE",
                        severity = "INFO",
                        title = "New Device Joined Network",
                        message = "${d.ipAddress} (${d.hostname}) — ${d.manufacturer}",
                        deviceIp = d.ipAddress
                    )
                }
            }
        }
        if (cfg.notifyDeviceOffline) {
            for (d in previous) {
                if (d.ipAddress !in currIps) {
                    emitAlert(
                        type = "DEVICE_OFFLINE",
                        severity = "LOW",
                        title = "Known Device Unavailable",
                        message = "${d.ipAddress} (${d.hostname}) did not respond during latest sweep.",
                        deviceIp = d.ipAddress
                    )
                }
            }
        }
    }

    fun selectScannerTarget(ip: String) {
        _portScanState.value = _portScanState.value.copy(targetIp = ip, errorMessage = null)
    }

    fun updateCustomRangeMode(useCustom: Boolean) {
        _portScanState.value = _portScanState.value.copy(useCustomRange = useCustom, errorMessage = null)
    }

    fun updateCustomRangeText(text: String) {
        _portScanState.value = _portScanState.value.copy(customRangeText = text, errorMessage = null)
    }

    fun startPortScan() {
        val state = _portScanState.value
        val targetIp = state.targetIp.trim()
        if (targetIp.isBlank()) {
            _portScanState.value = state.copy(errorMessage = "Enter a valid local IPv4 address.")
            return
        }
        val ports = if (state.useCustomRange) {
            PortCatalog.parsePortSpec(state.customRangeText)
        } else {
            PortCatalog.commonPorts
        }
        if (ports.isEmpty()) {
            _portScanState.value = state.copy(errorMessage = "Invalid port specification. Example: 22,80,443 or 1-1024")
            return
        }

        portScanJob?.cancel()
        portScanJob = viewModelScope.launch {
            val existingScanId = latestSession.value?.id ?: repo.createScanSession(
                ScanSessionEntity(
                    timestamp = System.currentTimeMillis(),
                    networkName = networkSnapshot.value.networkName,
                    interfaceName = networkSnapshot.value.interfaceName,
                    localIp = networkSnapshot.value.localIp,
                    gatewayIp = networkSnapshot.value.gatewayIp,
                    subnetCidr = networkSnapshot.value.subnetCidr,
                    dnsServers = networkSnapshot.value.dnsServers.joinToString(", "),
                    deviceCount = latestDevices.value.size,
                    openPortCount = 0,
                    highRiskCount = 0,
                    durationMs = 0L
                )
            )

            _portScanState.value = _portScanState.value.copy(
                isScanning = true,
                scannedPorts = 0,
                totalPorts = ports.size,
                openCount = 0,
                activeResults = emptyList(),
                errorMessage = null
            )

            portScannerEngine.scanPorts(
                scanId = existingScanId,
                targetIp = targetIp,
                ports = ports,
                timeoutMs = settings.value.portTimeoutMs
            ).collect { progress ->
                when (progress) {
                    is PortScanProgress.Scanning -> {
                        _portScanState.value = _portScanState.value.copy(
                            scannedPorts = progress.scannedCount,
                            totalPorts = progress.totalCount,
                            openCount = progress.openCount,
                            currentPort = progress.currentPort
                        )
                    }
                    is PortScanProgress.Completed -> {
                        val assessment = SecurityAssessmentEngine.assessDevice(
                            scanId = existingScanId,
                            deviceIp = targetIp,
                            openPorts = progress.results
                        )
                        repo.replaceDevicePortAndFindings(
                            scanId = existingScanId,
                            deviceIp = targetIp,
                            ports = progress.results,
                            findings = assessment.findings,
                            riskLevel = assessment.riskLevel,
                            riskScore = assessment.riskScore
                        )
                        val openPorts = progress.results.filter { it.status == "OPEN" }
                        if (settings.value.notifyNewOpenPort && openPorts.any { it.riskLevel == "HIGH" || it.riskLevel == "CRITICAL" }) {
                            emitAlert(
                                type = "EXPOSED_PORT",
                                severity = assessment.riskLevel,
                                title = "High-Risk Ports Open on $targetIp",
                                message = "Port scan detected ${openPorts.size} open port(s). Review Security report.",
                                deviceIp = targetIp
                            )
                        }
                        _portScanState.value = _portScanState.value.copy(
                            isScanning = false,
                            scannedPorts = ports.size,
                            totalPorts = ports.size,
                            openCount = openPorts.size,
                            activeResults = progress.results
                        )
                    }
                }
            }
        }
    }

    fun cancelPortScan() {
        portScanJob?.cancel()
        portScanJob = null
        _portScanState.value = _portScanState.value.copy(isScanning = false)
    }

    fun observeDevice(ip: String): Flow<DiscoveredDeviceEntity?> = repo.observeLatestDevice(ip)
    fun observeDeviceHistory(ip: String): Flow<List<DiscoveredDeviceEntity>> = repo.observeDeviceHistory(ip)
    fun observeDevicePorts(ip: String): Flow<List<PortScanResultEntity>> = repo.observePortsForDevice(ip)
    fun observeDeviceFindings(ip: String): Flow<List<SecurityFindingEntity>> = repo.observeFindingsForDevice(ip)

    fun compareScans(baselineId: Long, targetId: Long) {
        viewModelScope.launch {
            _comparisonResult.value = repo.compareScans(baselineId, targetId)
        }
    }

    fun autoCompareLatestTwo() {
        viewModelScope.launch {
            val sessions = repo.getRecentSessions(2)
            if (sessions.size >= 2) {
                _comparisonResult.value = repo.compareScans(sessions[1].id, sessions[0].id)
            } else {
                _comparisonResult.value = null
            }
        }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch { repo.markAllAlertsRead() }
    }

    fun auditTlsEndpoint(host: String, port: Int = 443) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) return
        viewModelScope.launch {
            _isAuditingTls.value = true
            _tlsAuditReport.value = TlsAuditor.auditEndpoint(cleanHost, port)
            _isAuditingTls.value = false
        }
    }

    fun runGatewayIntegrityCheck() {
        viewModelScope.launch {
            _isCheckingIntegrity.value = true
            val snap = networkInfoProvider.getSnapshot()
            _networkSnapshot.value = snap
            val recent = repo.getRecentSessions(10)
            val latestId = recent.firstOrNull()?.id
            val gwPorts = if (latestId != null && snap.gatewayIp != "-") {
                repo.getPortsForScan(latestId).filter { it.deviceIp == snap.gatewayIp }
            } else {
                emptyList()
            }
            val report = GatewayIntegrityChecker.evaluate(snap, recent, gwPorts)
            _gatewayIntegrityReport.value = report
            if (report.overallStatus == "WARNING") {
                emitAlert(
                    type = "INTEGRITY_WARNING",
                    severity = "HIGH",
                    title = "Gateway / DNS Integrity Warning",
                    message = report.checks.firstOrNull { it.status == "WARNING" }?.detail ?: "Configuration drift or DNS hijack detected.",
                    deviceIp = snap.gatewayIp
                )
            }
            _isCheckingIntegrity.value = false
        }
    }

    fun prepareVpnIntent(): Intent? = VpnService.prepare(app)

    fun toggleVpnDnsMonitor(enable: Boolean) {
        if (enable) {
            val intent = Intent(app, NetPulseVpnService::class.java)
            app.startService(intent)
        } else {
            val intent = Intent(app, NetPulseVpnService::class.java).apply {
                action = NetPulseVpnService.ACTION_STOP
            }
            app.startService(intent)
        }
    }

    fun exportCsvReport() {
        viewModelScope.launch {
            val session = latestSession.value
            val devices = latestDevices.value
            val ports = if (session != null) repo.getPortsForScan(session.id) else allOpenPorts.value
            val findings = if (session != null) repo.getFindingsForScan(session.id) else allFindings.value
            val dnsLogs = repo.getDnsHistory()
            val file = withContext(Dispatchers.IO) {
                ReportExporter.exportCsvToCache(app, session, devices, ports, findings, dnsLogs)
            }
            ReportExporter.shareFile(app, file, "text/csv", "Export NetPulse CSV Report")
            _statusBanner.value = "Exported CSV report (${file.name})"
        }
    }

    fun exportPdfReport() {
        viewModelScope.launch {
            val session = latestSession.value
            val devices = latestDevices.value
            val ports = if (session != null) repo.getPortsForScan(session.id) else allOpenPorts.value
            val findings = if (session != null) repo.getFindingsForScan(session.id) else allFindings.value
            val file = withContext(Dispatchers.IO) {
                ReportExporter.exportPdfToCache(app, session, devices, ports, findings)
            }
            ReportExporter.shareFile(app, file, "application/pdf", "Export NetPulse PDF Security Report")
            _statusBanner.value = "Exported PDF security report (${file.name})"
        }
    }

    fun exportPortScanCsv() {
        viewModelScope.launch {
            val results = _portScanState.value.activeResults
            if (results.isEmpty()) {
                _statusBanner.value = "Run a port scan first before exporting."
                return@launch
            }
            val file = withContext(Dispatchers.IO) {
                ReportExporter.exportCsvToCache(
                    context = app,
                    session = latestSession.value,
                    devices = emptyList(),
                    ports = results,
                    findings = emptyList(),
                    dnsLogs = emptyList()
                )
            }
            ReportExporter.shareFile(app, file, "text/csv", "Export Port Scan Results")
        }
    }

    fun updateSettings(transform: (MonitorSettings) -> MonitorSettings) {
        viewModelScope.launch { settingsStore.updateSettings(transform) }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repo.clearAllHistory()
            _comparisonResult.value = null
            _statusBanner.value = "Local Room scan & traffic history cleared."
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    private suspend fun emitAlert(
        type: String,
        severity: String,
        title: String,
        message: String,
        deviceIp: String?
    ) {
        repo.addAlert(
            AlertEventEntity(
                timestamp = System.currentTimeMillis(),
                type = type,
                severity = severity,
                title = title,
                message = message,
                deviceIp = deviceIp
            )
        )
        AlertNotifier.postNotification(
            context = app,
            id = (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
            title = title,
            message = message,
            enabled = settings.value.notificationsEnabled
        )
    }
}
