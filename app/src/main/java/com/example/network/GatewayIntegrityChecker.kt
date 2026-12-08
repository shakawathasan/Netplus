package com.example.network

import com.example.data.local.PortScanResultEntity
import com.example.data.local.ScanSessionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.util.UUID

data class IntegrityCheckItem(
    val title: String,
    val status: String, // PASS, ADVISORY, WARNING
    val detail: String,
    val mitigation: String
)

data class GatewayIntegrityReport(
    val checkedAt: Long,
    val overallStatus: String,
    val gatewayIp: String,
    val dnsSummary: String,
    val checks: List<IntegrityCheckItem>
)

object GatewayIntegrityChecker {

    suspend fun evaluate(
        snapshot: LocalNetworkSnapshot,
        recentSessions: List<ScanSessionEntity>,
        gatewayPorts: List<PortScanResultEntity>
    ): GatewayIntegrityReport = withContext(Dispatchers.IO) {
        val checks = mutableListOf<IntegrityCheckItem>()

        // 1. Gateway & DNS consistency check across historical scans on the same network name
        val sameNetworkHistory = recentSessions.filter {
            it.networkName == snapshot.networkName && it.networkName != "No Active Network"
        }
        val previousForSameNet = sameNetworkHistory.drop(1).firstOrNull()
        if (previousForSameNet != null) {
            val gwChanged = previousForSameNet.gatewayIp != snapshot.gatewayIp
            val dnsChanged = previousForSameNet.dnsServers != snapshot.dnsServers.joinToString(", ").ifBlank { "None" }
            if (gwChanged || dnsChanged) {
                checks += IntegrityCheckItem(
                    title = "Gateway / DNS Configuration Drift",
                    status = "WARNING",
                    detail = buildString {
                        if (gwChanged) append("Gateway changed from ${previousForSameNet.gatewayIp} to ${snapshot.gatewayIp}. ")
                        if (dnsChanged) append("DNS changed from ${previousForSameNet.dnsServers} to ${snapshot.dnsServers.joinToString(", ")}.")
                    },
                    mitigation = "Confirm whether DHCP router settings were intentionally updated. Unexpected gateway shifts can indicate rogue DHCP or ARP redirection."
                )
            } else {
                checks += IntegrityCheckItem(
                    title = "Gateway & DNS Baseline Consistency",
                    status = "PASS",
                    detail = "Gateway (${snapshot.gatewayIp}) and DNS servers match prior recorded scan for ${snapshot.networkName}.",
                    mitigation = "Continue periodic baseline scans."
                )
            }
        } else {
            checks += IntegrityCheckItem(
                title = "Gateway Baseline Recorded",
                status = "PASS",
                detail = "Gateway ${snapshot.gatewayIp} recorded for ${snapshot.networkName}. Future scans will detect drift.",
                mitigation = "Run a follow-up scan later to compare configuration consistency."
            )
        }

        // 2. DNS NXDOMAIN Hijacking Check (safe nonexistent .invalid domain per RFC 6761)
        val nxCheckDomain = "netpulse-check-${UUID.randomUUID().toString().take(8)}.invalid"
        val nxResolved = runCatching {
            InetAddress.getByName(nxCheckDomain).hostAddress
        }.getOrNull()
        if (nxResolved != null) {
            checks += IntegrityCheckItem(
                title = "DNS NXDOMAIN Redirection Detected",
                status = "WARNING",
                detail = "Nonexistent RFC 6761 '.invalid' domain unexpectedly resolved to $nxResolved.",
                mitigation = "Enable Android Private DNS (DNS-over-TLS) in System Settings -> Network & Internet -> Private DNS."
            )
        } else {
            checks += IntegrityCheckItem(
                title = "DNS NXDOMAIN Integrity",
                status = "PASS",
                detail = "Resolver properly returned NXDOMAIN for nonexistent test query ($nxCheckDomain).",
                mitigation = "For additional transport protection, enable DNS-over-TLS (Private DNS) on Android."
            )
        }

        // 3. Router/Gateway Exposed Cleartext Management Check
        val openGwPorts = gatewayPorts.filter { it.status == "OPEN" }.map { it.port }
        val riskyGw = openGwPorts.filter { it in listOf(21, 23, 80, 8080) }
        if (riskyGw.isNotEmpty()) {
            checks += IntegrityCheckItem(
                title = "Gateway Exposes Cleartext Management Ports",
                status = "ADVISORY",
                detail = "Gateway ${snapshot.gatewayIp} has cleartext port(s) open: ${riskyGw.joinToString(", ")}.",
                mitigation = "Disable Telnet/HTTP admin on your router and enforce HTTPS-only administration."
            )
        } else {
            checks += IntegrityCheckItem(
                title = "Gateway Management Surface",
                status = "PASS",
                detail = if (openGwPorts.isEmpty()) "No cleartext admin ports observed on gateway yet." else "No cleartext Telnet/HTTP admin ports detected (${openGwPorts.joinToString()}).",
                mitigation = "Keep router firmware updated and UPnP disabled if unused."
            )
        }

        // 4. Unencrypted Local DNS Resolver Advisory
        val hasLocalOnlyDns = snapshot.dnsServers.all { it == snapshot.gatewayIp || it.startsWith("192.168.") || it.startsWith("10.") }
        if (snapshot.dnsServers.isNotEmpty() && hasLocalOnlyDns) {
            checks += IntegrityCheckItem(
                title = "Local Network DNS Resolver Used",
                status = "ADVISORY",
                detail = "System DNS is routed through local LAN resolver (${snapshot.dnsServers.joinToString()}).",
                mitigation = "Use Android Private DNS (e.g., dns.google or one.one.one.one) for encrypted DNS-over-TLS on untrusted Wi-Fi."
            )
        }

        val overall = when {
            checks.any { it.status == "WARNING" } -> "WARNING"
            checks.any { it.status == "ADVISORY" } -> "ADVISORY"
            else -> "PASS"
        }

        GatewayIntegrityReport(
            checkedAt = System.currentTimeMillis(),
            overallStatus = overall,
            gatewayIp = snapshot.gatewayIp,
            dnsSummary = snapshot.dnsServers.joinToString(", ").ifBlank { "None" },
            checks = checks
        )
    }
}
