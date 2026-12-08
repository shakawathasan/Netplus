package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.DiscoveredDeviceEntity
import com.example.data.local.PortScanResultEntity
import com.example.data.local.SecurityFindingEntity
import com.example.network.LocalNetworkSnapshot
import com.example.network.TlsAuditReport
import com.example.ui.components.CyberCard
import com.example.ui.components.Formatters
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.riskColorFor
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun DeviceDetailScreen(
    ipAddress: String,
    device: DiscoveredDeviceEntity?,
    history: List<DiscoveredDeviceEntity>,
    ports: List<PortScanResultEntity>,
    findings: List<SecurityFindingEntity>,
    snapshot: LocalNetworkSnapshot,
    tlsReport: TlsAuditReport?,
    isAuditingTls: Boolean,
    onBack: () -> Unit,
    onScanPorts: (String) -> Unit,
    onAuditTls: (String, Int) -> Unit
) {
    val openPorts = ports.filter { it.status == "OPEN" }.distinctBy { it.port }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("device_detail_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(ipAddress, style = MaterialTheme.typography.headlineSmall, color = ElectricBlue)
                    Text(
                        text = device?.hostname ?: "Device Profile",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                device?.let { RiskBadge(level = it.riskLevel) }
            }
        }

        if (device != null) {
            item {
                CyberCard(accentColor = if (device.isGateway) NeonGreen else ElectricBlue) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Endpoint Telemetry", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            label = if (device.isOnline) "REACHABLE (${device.latencyMs}ms)" else "OFFLINE",
                            active = device.isOnline
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    DetailRow("IP Address", device.ipAddress)
                    DetailRow("Hostname", device.hostname)
                    DetailRow("MAC Address", device.macAddress)
                    DetailRow("Manufacturer", device.manufacturer)
                    DetailRow("Device Class", device.deviceType)
                    DetailRow("Discovery Probe", device.discoverySource)
                    DetailRow("Network", "${snapshot.networkName} (${snapshot.subnetCidr})")
                    DetailRow("Last Detected", Formatters.formatDateTime(device.lastSeenTimestamp))
                    DetailRow("Risk Score", "${device.riskScore}/100 (${device.riskLevel})")

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onScanPorts(device.ipAddress) },
                        modifier = Modifier.fillMaxWidth().testTag("detail_scan_ports_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Run Full TCP Port & Service Scan")
                    }
                    Spacer(Modifier.height(8.dp))
                    val tlsPort = openPorts.firstOrNull { it.port in listOf(443, 8443, 993, 995) }?.port ?: 443
                    OutlinedButton(
                        onClick = { onAuditTls(device.ipAddress, tlsPort) },
                        enabled = !isAuditingTls,
                        modifier = Modifier.fillMaxWidth().testTag("detail_audit_tls_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isAuditingTls) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Inspect TLS Certificate (:$tlsPort)")
                    }
                }
            }
        }

        if (tlsReport != null && tlsReport.host == ipAddress) {
            item {
                CyberCard(accentColor = riskColorFor(tlsReport.riskLevel)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TLS Certificate Audit (:${tlsReport.port})", style = MaterialTheme.typography.titleSmall)
                        RiskBadge(level = tlsReport.riskLevel)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (tlsReport.reachable) {
                        DetailRow("Protocol", tlsReport.protocol)
                        DetailRow("Cipher", tlsReport.cipherSuite)
                        DetailRow("Subject", tlsReport.subject)
                        DetailRow("Issuer", tlsReport.issuer)
                        DetailRow("Self-Signed", if (tlsReport.isSelfSigned) "Yes" else "No")
                        DetailRow("Days Left", if (tlsReport.isExpired) "EXPIRED" else "${tlsReport.daysUntilExpiry}d")
                        Text("SHA-256: ${tlsReport.sha256Fingerprint}", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                        Spacer(Modifier.height(4.dp))
                        Text(tlsReport.recommendation, style = MaterialTheme.typography.bodySmall, color = NeonGreen)
                    } else {
                        Text(tlsReport.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        item {
            Text("Open Ports & Services (${openPorts.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (openPorts.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        text = "No open TCP ports recorded yet for $ipAddress. Run a port scan to probe services and grab read-only banners.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(openPorts, key = { "${it.id}_${it.port}" }) { port ->
                CyberCard(accentColor = riskColorFor(port.riskLevel)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${port.port}/${port.protocol} — ${port.serviceName}", style = MaterialTheme.typography.titleSmall)
                        RiskBadge(level = port.riskLevel)
                    }
                    if (port.banner.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Banner: ${port.banner}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue
                        )
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Security Assessment (${findings.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (findings.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        text = "No risky exposures flagged for $ipAddress based on current read-only checks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(findings, key = { it.id }) { finding ->
                CyberCard(accentColor = riskColorFor(finding.severity)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(finding.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        RiskBadge(level = finding.severity)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(finding.cveReference, style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                    Spacer(Modifier.height(4.dp))
                    Text(finding.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text("Mitigation: ${finding.recommendation}", style = MaterialTheme.typography.bodySmall, color = NeonGreen)
                }
            }
        }

        item {
            Text("Scan History for $ipAddress (${history.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(history.take(8), key = { it.id }) { entry ->
            CyberCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(Formatters.formatDateTime(entry.lastSeenTimestamp), style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = if (entry.isOnline) "Online (${entry.latencyMs}ms) • ${entry.riskLevel}" else "Offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (entry.isOnline) NeonGreen else TextMuted
                    )
                }
                if (entry.openPortsSummary.isNotBlank()) {
                    Text("Ports: ${entry.openPortsSummary}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
