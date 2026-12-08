package com.example.network

import com.example.data.local.PortScanResultEntity
import com.example.data.local.SecurityFindingEntity

data class DeviceRiskSummary(
    val riskLevel: String,
    val riskScore: Int,
    val findings: List<SecurityFindingEntity>
)

object SecurityAssessmentEngine {

    fun classifyPortRisk(port: Int, banner: String): String {
        val lower = banner.lowercase()
        return when (port) {
            23, 445, 6379 -> "CRITICAL"
            21, 139, 1433, 3306, 3389, 5432, 5900, 27017 -> "HIGH"
            80, 110, 143, 554, 1723, 1883, 5000, 8000, 8080, 9000 -> "MEDIUM"
            22 -> if (lower.contains("ssh-1.") || lower.contains("openssh_5") || lower.contains("openssh_6")) "HIGH" else "LOW"
            else -> "LOW"
        }
    }

    fun assessDevice(
        scanId: Long,
        deviceIp: String,
        openPorts: List<PortScanResultEntity>
    ): DeviceRiskSummary {
        val now = System.currentTimeMillis()
        val findings = mutableListOf<SecurityFindingEntity>()
        var score = 0

        for (portEntity in openPorts.filter { it.status == "OPEN" }) {
            val finding = evaluatePort(scanId, deviceIp, portEntity, now)
            if (finding != null) {
                findings.add(finding)
                score += when (finding.severity) {
                    "CRITICAL" -> 35
                    "HIGH" -> 24
                    "MEDIUM" -> 14
                    else -> 6
                }
            }
        }

        val cappedScore = score.coerceIn(0, 100)
        val overallLevel = when {
            findings.any { it.severity == "CRITICAL" } || cappedScore >= 70 -> "CRITICAL"
            findings.any { it.severity == "HIGH" } || cappedScore >= 40 -> "HIGH"
            findings.any { it.severity == "MEDIUM" } || cappedScore >= 15 -> "MEDIUM"
            else -> "LOW"
        }

        return DeviceRiskSummary(
            riskLevel = overallLevel,
            riskScore = cappedScore,
            findings = findings
        )
    }

    private fun evaluatePort(
        scanId: Long,
        deviceIp: String,
        portInfo: PortScanResultEntity,
        timestamp: Long
    ): SecurityFindingEntity? {
        val port = portInfo.port
        val banner = portInfo.banner
        val lower = banner.lowercase()

        return when (port) {
            23 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "Unencrypted Telnet Service Exposed",
                severity = "CRITICAL",
                cveReference = "CWE-319 / CVE-2011-4862 (Legacy Telnet Advisory)",
                description = "Telnet transmits credentials and interactive shell commands in cleartext across the local network.${bannerNote(banner)}",
                recommendation = "Disable Telnet in device firmware/router settings and enforce SSHv2 with key-based authentication.",
                detectedAt = timestamp
            )
            21 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "Cleartext FTP Service Detected",
                severity = "HIGH",
                cveReference = "CWE-319 / CVE-2015-3306 (FTP Daemon Advisory)",
                description = "FTP transmits authentication credentials without transport encryption and may allow anonymous access.${bannerNote(banner)}",
                recommendation = "Migrate file transfers to SFTP (SSH) or FTPS, and disable anonymous login.",
                detectedAt = timestamp
            )
            445, 139 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "SMB / NetBIOS File Sharing Exposed",
                severity = if (port == 445) "CRITICAL" else "HIGH",
                cveReference = "CVE-2017-0144 / CVE-2020-0796 (SMBv1/v3 Advisory)",
                description = "SMB file sharing is reachable on the LAN. Unpatched SMBv1/v3 implementations carry critical remote execution risks.${bannerNote(banner)}",
                recommendation = "Disable SMBv1, require SMB signing, patch OS/NAS firmware, and restrict port $port to trusted hosts.",
                detectedAt = timestamp
            )
            3389 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "Remote Desktop Protocol (RDP) Exposed",
                severity = "HIGH",
                cveReference = "CVE-2019-0708 / CWE-287 (RDP Exposure Advisory)",
                description = "RDP is listening on the network, increasing exposure to credential stuffing and legacy RDP protocol flaws.${bannerNote(banner)}",
                recommendation = "Enable Network Level Authentication (NLA), enforce strong passwords/MFA, and place RDP behind a VPN.",
                detectedAt = timestamp
            )
            5900 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "VNC Remote Display Service Exposed",
                severity = "HIGH",
                cveReference = "CVE-2019-15681 / CWE-319 (VNC Advisory)",
                description = "VNC often uses weak authentication and unencrypted framebuffer transport on local subnets.${bannerNote(banner)}",
                recommendation = "Tunnel VNC over an SSH tunnel or enable VeNCrypt TLS authentication.",
                detectedAt = timestamp
            )
            6379 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "Redis Data Store Exposed on Network",
                severity = "CRITICAL",
                cveReference = "CVE-2022-0543 / CWE-306 (Unauthenticated Redis Advisory)",
                description = "Redis listening on a non-loopback address can expose cached data or allow unauthorized state modification if ACLs are absent.${bannerNote(banner)}",
                recommendation = "Bind Redis to 127.0.0.1, configure ACL/requirepass, and enable TLS.",
                detectedAt = timestamp
            )
            27017 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "MongoDB Port Reachable on LAN",
                severity = "HIGH",
                cveReference = "CWE-306 (Exposed Database Interface)",
                description = "MongoDB is reachable over the local network.${bannerNote(banner)}",
                recommendation = "Restrict bindIp to localhost or private app subnets and require SCRAM-SHA-256 auth.",
                detectedAt = timestamp
            )
            1433, 3306, 5432 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "${portInfo.serviceName} Database Port Exposed",
                severity = "HIGH",
                cveReference = "CWE-284 (Improper Access Control)",
                description = "${portInfo.serviceName} is accepting TCP connections on the LAN.${bannerNote(banner)}",
                recommendation = "Bind database listeners to loopback or isolate them behind host-based firewall rules.",
                detectedAt = timestamp
            )
            80, 8000, 8080, 5000, 9000 -> {
                val oldServer = lower.contains("apache/2.2") || lower.contains("boa/") || lower.contains("goahead") || lower.contains("mini_httpd")
                SecurityFindingEntity(
                    scanId = scanId,
                    deviceIp = deviceIp,
                    port = port,
                    title = if (oldServer) "Embedded / Legacy HTTP Admin Interface" else "Unencrypted HTTP Service Detected",
                    severity = if (oldServer) "HIGH" else "MEDIUM",
                    cveReference = if (oldServer) "CVE-2017-9798 / Embedded Web Server Advisory" else "CWE-319 (Cleartext HTTP Transmission)",
                    description = "HTTP service on port $port lacks transport encryption; admin credentials or tokens sent here are visible on-path.${bannerNote(banner)}",
                    recommendation = "Enable HTTPS with valid TLS certificates and disable UPnP/HTTP management on untrusted segments.",
                    detectedAt = timestamp
                )
            }
            1883 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "Unencrypted MQTT IoT Broker",
                severity = "MEDIUM",
                cveReference = "CWE-319 (Cleartext IoT Telemetry)",
                description = "MQTT on port 1883 exchanges IoT topics and credentials without TLS encryption.${bannerNote(banner)}",
                recommendation = "Switch IoT clients to MQTT over TLS (port 8883) and require username/client-certificate auth.",
                detectedAt = timestamp
            )
            554 -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "RTSP Media / Camera Stream Open",
                severity = "MEDIUM",
                cveReference = "CWE-287 (Media Stream Authentication Check)",
                description = "RTSP streaming port is open; misconfigured IP cameras frequently allow unauthenticated video feeds.${bannerNote(banner)}",
                recommendation = "Verify strong camera passwords, disable default accounts, and isolate cameras on an IoT VLAN.",
                detectedAt = timestamp
            )
            22 -> {
                val legacySsh = lower.contains("ssh-1.") || lower.contains("openssh_5") || lower.contains("openssh_6") || lower.contains("openssh_7.")
                SecurityFindingEntity(
                    scanId = scanId,
                    deviceIp = deviceIp,
                    port = port,
                    title = if (legacySsh) "Outdated SSH Server Banner Detected" else "SSH Remote Shell Accessible",
                    severity = if (legacySsh) "HIGH" else "LOW",
                    cveReference = if (legacySsh) "CVE-2018-15473 / CVE-2024-6387 (OpenSSH Advisory)" else "CWE-284 (Remote Shell Hardening)",
                    description = if (legacySsh) {
                        "SSH banner indicates an older version that should be audited against known OpenSSH advisories.${bannerNote(banner)}"
                    } else {
                        "SSH is accessible on the local network.${bannerNote(banner)}"
                    },
                    recommendation = "Enforce Ed25519 key authentication, disable password/root login, and keep OpenSSH updated.",
                    detectedAt = timestamp
                )
            }
            443, 8443 -> {
                val weakTls = lower.contains("tlsv1.0") || lower.contains("tlsv1.1") || lower.contains("sslv3")
                SecurityFindingEntity(
                    scanId = scanId,
                    deviceIp = deviceIp,
                    port = port,
                    title = if (weakTls) "Deprecated TLS Protocol Version Supported" else "HTTPS Service Verified",
                    severity = if (weakTls) "HIGH" else "LOW",
                    cveReference = if (weakTls) "CVE-2014-3566 / CWE-326 (Legacy TLS Advisory)" else "TLS Audit (Informational)",
                    description = if (weakTls) {
                        "Service negotiated a deprecated TLS/SSL version.${bannerNote(banner)}"
                    } else {
                        "Encrypted HTTPS endpoint reachable on port $port.${bannerNote(banner)}"
                    },
                    recommendation = if (weakTls) "Disable TLS 1.0/1.1 and enforce TLS 1.2 or TLS 1.3." else "Keep TLS certificates valid and firmware patched.",
                    detectedAt = timestamp
                )
            }
            else -> SecurityFindingEntity(
                scanId = scanId,
                deviceIp = deviceIp,
                port = port,
                title = "${portInfo.serviceName} Port Open ($port/TCP)",
                severity = "LOW",
                cveReference = "Exposure Inventory (Informational)",
                description = "TCP port $port (${portInfo.serviceName}) accepted connections.${bannerNote(banner)}",
                recommendation = "Confirm this service is intentionally exposed and restrict firewall access if unneeded.",
                detectedAt = timestamp
            )
        }
    }

    private fun bannerNote(banner: String): String =
        if (banner.isNotBlank()) " Observed banner: \"$banner\"." else ""
}
