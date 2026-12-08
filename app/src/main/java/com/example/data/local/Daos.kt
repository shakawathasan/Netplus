package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanSessionDao {
    @Query("SELECT * FROM scan_sessions ORDER BY timestamp DESC")
    fun observeAllSessions(): Flow<List<ScanSessionEntity>>

    @Query("SELECT * FROM scan_sessions ORDER BY timestamp DESC LIMIT 1")
    fun observeLatestSession(): Flow<ScanSessionEntity?>

    @Query("SELECT * FROM scan_sessions WHERE id = :scanId")
    suspend fun getSessionById(scanId: Long): ScanSessionEntity?

    @Query("SELECT * FROM scan_sessions ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentSessions(limit: Int = 20): List<ScanSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ScanSessionEntity): Long

    @Query("UPDATE scan_sessions SET deviceCount = :deviceCount, openPortCount = :openPortCount, highRiskCount = :highRiskCount, durationMs = :durationMs WHERE id = :scanId")
    suspend fun updateSessionSummary(
        scanId: Long,
        deviceCount: Int,
        openPortCount: Int,
        highRiskCount: Int,
        durationMs: Long
    )

    @Query("DELETE FROM scan_sessions")
    suspend fun clearAll()
}

@Dao
interface DiscoveredDeviceDao {
    @Query("SELECT * FROM discovered_devices WHERE scanId = (SELECT id FROM scan_sessions ORDER BY timestamp DESC LIMIT 1) ORDER BY isGateway DESC, isOnline DESC, ipAddress ASC")
    fun observeLatestScanDevices(): Flow<List<DiscoveredDeviceEntity>>

    @Query("SELECT * FROM discovered_devices WHERE scanId = :scanId ORDER BY isGateway DESC, ipAddress ASC")
    fun observeDevicesForScan(scanId: Long): Flow<List<DiscoveredDeviceEntity>>

    @Query("SELECT * FROM discovered_devices WHERE scanId = :scanId")
    suspend fun getDevicesForScan(scanId: Long): List<DiscoveredDeviceEntity>

    @Query("SELECT * FROM discovered_devices WHERE ipAddress = :ip ORDER BY lastSeenTimestamp DESC")
    fun observeDeviceHistory(ip: String): Flow<List<DiscoveredDeviceEntity>>

    @Query("SELECT * FROM discovered_devices WHERE ipAddress = :ip ORDER BY lastSeenTimestamp DESC LIMIT 1")
    fun observeLatestDeviceByIp(ip: String): Flow<DiscoveredDeviceEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevices(devices: List<DiscoveredDeviceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: DiscoveredDeviceEntity)

    @Query("UPDATE discovered_devices SET riskLevel = :riskLevel, riskScore = :riskScore, openPortsSummary = :openPortsSummary WHERE scanId = :scanId AND ipAddress = :ip")
    suspend fun updateDeviceRisk(scanId: Long, ip: String, riskLevel: String, riskScore: Int, openPortsSummary: String)

    @Query("DELETE FROM discovered_devices")
    suspend fun clearAll()
}

@Dao
interface PortScanDao {
    @Query("SELECT * FROM port_scan_results WHERE deviceIp = :ip ORDER BY timestamp DESC, port ASC")
    fun observePortsForDevice(ip: String): Flow<List<PortScanResultEntity>>

    @Query("SELECT * FROM port_scan_results WHERE scanId = :scanId ORDER BY deviceIp ASC, port ASC")
    fun observePortsForScan(scanId: Long): Flow<List<PortScanResultEntity>>

    @Query("SELECT * FROM port_scan_results WHERE scanId = :scanId")
    suspend fun getPortsForScan(scanId: Long): List<PortScanResultEntity>

    @Query("SELECT * FROM port_scan_results WHERE status = 'OPEN' ORDER BY timestamp DESC")
    fun observeAllOpenPorts(): Flow<List<PortScanResultEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPortResults(results: List<PortScanResultEntity>)

    @Query("DELETE FROM port_scan_results WHERE scanId = :scanId AND deviceIp = :ip")
    suspend fun deleteResultsForDeviceInScan(scanId: Long, ip: String)

    @Query("DELETE FROM port_scan_results")
    suspend fun clearAll()
}

@Dao
interface SecurityFindingDao {
    @Query("SELECT * FROM security_findings ORDER BY detectedAt DESC")
    fun observeAllFindings(): Flow<List<SecurityFindingEntity>>

    @Query("SELECT * FROM security_findings WHERE deviceIp = :ip ORDER BY detectedAt DESC, port ASC")
    fun observeFindingsForDevice(ip: String): Flow<List<SecurityFindingEntity>>

    @Query("SELECT * FROM security_findings WHERE scanId = :scanId")
    suspend fun getFindingsForScan(scanId: Long): List<SecurityFindingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFindings(findings: List<SecurityFindingEntity>)

    @Query("DELETE FROM security_findings WHERE scanId = :scanId AND deviceIp = :ip")
    suspend fun deleteFindingsForDeviceInScan(scanId: Long, ip: String)

    @Query("DELETE FROM security_findings")
    suspend fun clearAll()
}

@Dao
interface AlertEventDao {
    @Query("SELECT * FROM alert_events ORDER BY timestamp DESC LIMIT 200")
    fun observeAlerts(): Flow<List<AlertEventEntity>>

    @Query("SELECT COUNT(*) FROM alert_events WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: AlertEventEntity)

    @Query("UPDATE alert_events SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM alert_events")
    suspend fun clearAll()
}

@Dao
interface TrafficSampleDao {
    @Query("SELECT * FROM traffic_samples ORDER BY timestamp DESC LIMIT 120")
    fun observeRecentSamples(): Flow<List<TrafficSampleEntity>>

    @Query("SELECT * FROM traffic_samples ORDER BY timestamp DESC LIMIT 500")
    suspend fun getHistorySamples(): List<TrafficSampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSample(sample: TrafficSampleEntity)

    @Query("DELETE FROM traffic_samples WHERE timestamp < :cutoff")
    suspend fun pruneOlderThan(cutoff: Long)

    @Query("DELETE FROM traffic_samples")
    suspend fun clearAll()
}

@Dao
interface DnsLogDao {
    @Query("SELECT * FROM dns_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeRecentDnsLogs(): Flow<List<DnsLogEntity>>

    @Query("SELECT * FROM dns_logs ORDER BY timestamp DESC LIMIT 500")
    suspend fun getAllDnsLogs(): List<DnsLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDnsLog(log: DnsLogEntity)

    @Query("DELETE FROM dns_logs")
    suspend fun clearAll()
}
