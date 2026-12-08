package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "scan_sessions")
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val networkName: String,
    val interfaceName: String,
    val localIp: String,
    val gatewayIp: String,
    val subnetCidr: String,
    val dnsServers: String,
    val deviceCount: Int,
    val openPortCount: Int,
    val highRiskCount: Int,
    val durationMs: Long
)

@Entity(
    tableName = "discovered_devices",
    indices = [Index(value = ["scanId"]), Index(value = ["ipAddress"])]
)
data class DiscoveredDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scanId: Long,
    val ipAddress: String,
    val hostname: String,
    val macAddress: String,
    val manufacturer: String,
    val deviceType: String,
    val isOnline: Boolean,
    val isGateway: Boolean,
    val isLocalDevice: Boolean,
    val latencyMs: Long,
    val riskLevel: String,
    val riskScore: Int,
    val discoverySource: String,
    val openPortsSummary: String,
    val lastSeenTimestamp: Long
)

@Entity(
    tableName = "port_scan_results",
    indices = [Index(value = ["deviceIp"]), Index(value = ["scanId"])]
)
data class PortScanResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scanId: Long,
    val deviceIp: String,
    val port: Int,
    val protocol: String,
    val status: String, // OPEN, CLOSED, FILTERED
    val serviceName: String,
    val banner: String,
    val riskLevel: String,
    val timestamp: Long
)

@Entity(
    tableName = "security_findings",
    indices = [Index(value = ["deviceIp"]), Index(value = ["scanId"])]
)
data class SecurityFindingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scanId: Long,
    val deviceIp: String,
    val port: Int,
    val title: String,
    val severity: String, // LOW, MEDIUM, HIGH, CRITICAL
    val cveReference: String,
    val description: String,
    val recommendation: String,
    val detectedAt: Long
)

@Entity(tableName = "alert_events")
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val type: String,
    val severity: String,
    val title: String,
    val message: String,
    val deviceIp: String?,
    val isRead: Boolean = false
)

@Entity(tableName = "traffic_samples")
data class TrafficSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long,
    val gatewayLatencyMs: Long,
    val packetLossPercent: Float,
    val tcpCount: Int,
    val udpCount: Int,
    val dnsQueryCount: Int
)

@Entity(tableName = "dns_logs")
data class DnsLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val domain: String,
    val queryType: String,
    val upstreamServer: String,
    val responseCode: String,
    val latencyMs: Long,
    val isSuspicious: Boolean,
    val reason: String
)
