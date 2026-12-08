package com.example.data.repository

import com.example.data.local.AlertEventDao
import com.example.data.local.AlertEventEntity
import com.example.data.local.DiscoveredDeviceDao
import com.example.data.local.DiscoveredDeviceEntity
import com.example.data.local.DnsLogDao
import com.example.data.local.DnsLogEntity
import com.example.data.local.NetPulseDatabase
import com.example.data.local.PortScanDao
import com.example.data.local.PortScanResultEntity
import com.example.data.local.ScanSessionDao
import com.example.data.local.ScanSessionEntity
import com.example.data.local.SecurityFindingDao
import com.example.data.local.SecurityFindingEntity
import com.example.data.local.TrafficSampleDao
import com.example.data.local.TrafficSampleEntity
import kotlinx.coroutines.flow.Flow

data class ScanComparisonResult(
    val baselineSession: ScanSessionEntity,
    val targetSession: ScanSessionEntity,
    val newlyDiscoveredDevices: List<DiscoveredDeviceEntity>,
    val disappearedDevices: List<DiscoveredDeviceEntity>,
    val newlyExposedPorts: List<PortScanResultEntity>,
    val closedPorts: List<PortScanResultEntity>,
    val serviceChanges: List<String>,
    val networkConfigChanges: List<String>
)

class NetPulseRepository(private val db: NetPulseDatabase) {
    private val scanDao: ScanSessionDao = db.scanSessionDao()
    private val deviceDao: DiscoveredDeviceDao = db.discoveredDeviceDao()
    private val portDao: PortScanDao = db.portScanDao()
    private val findingDao: SecurityFindingDao = db.securityFindingDao()
    private val alertDao: AlertEventDao = db.alertEventDao()
    private val trafficDao: TrafficSampleDao = db.trafficSampleDao()
    private val dnsDao: DnsLogDao = db.dnsLogDao()

    val scanSessions: Flow<List<ScanSessionEntity>> = scanDao.observeAllSessions()
    val latestScanSession: Flow<ScanSessionEntity?> = scanDao.observeLatestSession()
    val latestDevices: Flow<List<DiscoveredDeviceEntity>> = deviceDao.observeLatestScanDevices()
    val allFindings: Flow<List<SecurityFindingEntity>> = findingDao.observeAllFindings()
    val allOpenPorts: Flow<List<PortScanResultEntity>> = portDao.observeAllOpenPorts()
    val alerts: Flow<List<AlertEventEntity>> = alertDao.observeAlerts()
    val unreadAlertCount: Flow<Int> = alertDao.observeUnreadCount()
    val recentTrafficSamples: Flow<List<TrafficSampleEntity>> = trafficDao.observeRecentSamples()
    val recentDnsLogs: Flow<List<DnsLogEntity>> = dnsDao.observeRecentDnsLogs()

    fun observeDeviceHistory(ip: String): Flow<List<DiscoveredDeviceEntity>> =
        deviceDao.observeDeviceHistory(ip)

    fun observeLatestDevice(ip: String): Flow<DiscoveredDeviceEntity?> =
        deviceDao.observeLatestDeviceByIp(ip)

    fun observePortsForDevice(ip: String): Flow<List<PortScanResultEntity>> =
        portDao.observePortsForDevice(ip)

    fun observeFindingsForDevice(ip: String): Flow<List<SecurityFindingEntity>> =
        findingDao.observeFindingsForDevice(ip)

    suspend fun createScanSession(session: ScanSessionEntity): Long =
        scanDao.insertSession(session)

    suspend fun updateSessionSummary(
        scanId: Long,
        deviceCount: Int,
        openPortCount: Int,
        highRiskCount: Int,
        durationMs: Long
    ) = scanDao.updateSessionSummary(scanId, deviceCount, openPortCount, highRiskCount, durationMs)

    suspend fun saveDevices(devices: List<DiscoveredDeviceEntity>) =
        deviceDao.insertDevices(devices)

    suspend fun getRecentSessions(limit: Int = 20): List<ScanSessionEntity> =
        scanDao.getRecentSessions(limit)

    suspend fun getDevicesForScan(scanId: Long): List<DiscoveredDeviceEntity> =
        deviceDao.getDevicesForScan(scanId)

    suspend fun getPortsForScan(scanId: Long): List<PortScanResultEntity> =
        portDao.getPortsForScan(scanId)

    suspend fun getFindingsForScan(scanId: Long): List<SecurityFindingEntity> =
        findingDao.getFindingsForScan(scanId)

    suspend fun replaceDevicePortAndFindings(
        scanId: Long,
        deviceIp: String,
        ports: List<PortScanResultEntity>,
        findings: List<SecurityFindingEntity>,
        riskLevel: String,
        riskScore: Int
    ) {
        portDao.deleteResultsForDeviceInScan(scanId, deviceIp)
        findingDao.deleteFindingsForDeviceInScan(scanId, deviceIp)
        if (ports.isNotEmpty()) portDao.insertPortResults(ports)
        if (findings.isNotEmpty()) findingDao.insertFindings(findings)
        val openSummary = ports.filter { it.status == "OPEN" }
            .joinToString(", ") { "${it.port}/${it.serviceName}" }
        deviceDao.updateDeviceRisk(scanId, deviceIp, riskLevel, riskScore, openSummary)
    }

    suspend fun addAlert(alert: AlertEventEntity) = alertDao.insertAlert(alert)
    suspend fun markAllAlertsRead() = alertDao.markAllRead()

    suspend fun recordTrafficSample(sample: TrafficSampleEntity) {
        trafficDao.insertSample(sample)
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        trafficDao.pruneOlderThan(cutoff)
    }

    suspend fun recordDnsLog(log: DnsLogEntity) = dnsDao.insertDnsLog(log)

    suspend fun getTrafficHistory(): List<TrafficSampleEntity> = trafficDao.getHistorySamples()
    suspend fun getDnsHistory(): List<DnsLogEntity> = dnsDao.getAllDnsLogs()

    suspend fun compareScans(baselineId: Long, targetId: Long): ScanComparisonResult? {
        val baseline = scanDao.getSessionById(baselineId) ?: return null
        val target = scanDao.getSessionById(targetId) ?: return null
        val baseDevices = deviceDao.getDevicesForScan(baselineId)
        val targetDevices = deviceDao.getDevicesForScan(targetId)
        val basePorts = portDao.getPortsForScan(baselineId).filter { it.status == "OPEN" }
        val targetPorts = portDao.getPortsForScan(targetId).filter { it.status == "OPEN" }

        val baseIpSet = baseDevices.map { it.ipAddress }.toSet()
        val targetIpSet = targetDevices.map { it.ipAddress }.toSet()

        val newlyDiscovered = targetDevices.filter { it.ipAddress !in baseIpSet }
        val disappeared = baseDevices.filter { it.ipAddress !in targetIpSet }

        val basePortKeys = basePorts.associateBy { "${it.deviceIp}:${it.port}" }
        val targetPortKeys = targetPorts.associateBy { "${it.deviceIp}:${it.port}" }

        val newlyExposed = targetPorts.filter { "${it.deviceIp}:${it.port}" !in basePortKeys }
        val closedPorts = basePorts.filter { "${it.deviceIp}:${it.port}" !in targetPortKeys }

        val serviceChanges = mutableListOf<String>()
        for ((key, tPort) in targetPortKeys) {
            val bPort = basePortKeys[key]
            if (bPort != null && (bPort.serviceName != tPort.serviceName || bPort.banner != tPort.banner)) {
                serviceChanges += "$key changed from ${bPort.serviceName} (${bPort.banner.ifBlank { "no banner" }}) to ${tPort.serviceName} (${tPort.banner.ifBlank { "no banner" }})"
            }
        }

        val configChanges = mutableListOf<String>()
        if (baseline.networkName != target.networkName) {
            configChanges += "Network SSID/Interface changed: ${baseline.networkName} -> ${target.networkName}"
        }
        if (baseline.gatewayIp != target.gatewayIp) {
            configChanges += "Gateway IP changed: ${baseline.gatewayIp} -> ${target.gatewayIp}"
        }
        if (baseline.subnetCidr != target.subnetCidr) {
            configChanges += "Subnet CIDR changed: ${baseline.subnetCidr} -> ${target.subnetCidr}"
        }
        if (baseline.localIp != target.localIp) {
            configChanges += "Local IP changed: ${baseline.localIp} -> ${target.localIp}"
        }
        if (baseline.dnsServers != target.dnsServers) {
            configChanges += "DNS servers changed: ${baseline.dnsServers} -> ${target.dnsServers}"
        }

        return ScanComparisonResult(
            baselineSession = baseline,
            targetSession = target,
            newlyDiscoveredDevices = newlyDiscovered,
            disappearedDevices = disappeared,
            newlyExposedPorts = newlyExposed,
            closedPorts = closedPorts,
            serviceChanges = serviceChanges,
            networkConfigChanges = configChanges
        )
    }

    suspend fun clearAllHistory() {
        scanDao.clearAll()
        deviceDao.clearAll()
        portDao.clearAll()
        findingDao.clearAll()
        alertDao.clearAll()
        trafficDao.clearAll()
        dnsDao.clearAll()
    }
}
