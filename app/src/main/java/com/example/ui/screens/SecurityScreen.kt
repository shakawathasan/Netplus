package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.DiscoveredDeviceEntity
import com.example.data.local.SecurityFindingEntity
import com.example.network.GatewayIntegrityReport
import com.example.network.LocalNetworkSnapshot
import com.example.network.TlsAuditReport
import com.example.ui.components.CyberCard
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.riskColorFor
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HighRiskOrange
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun SecurityScreen(
    devices: List<DiscoveredDeviceEntity>,
    findings: List<SecurityFindingEntity>,
    snapshot: LocalNetworkSnapshot,
    integrityReport: GatewayIntegrityReport?,
    isCheckingIntegrity: Boolean,
    tlsReport: TlsAuditReport?,
    isAuditingTls: Boolean,
    onRunIntegrityCheck: () -> Unit,
    onAuditTls: (String, Int) -> Unit,
    onDeviceClick: (String) -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit
) {
    var tlsHostInput by remember(snapshot.gatewayIp) {
        mutableStateOf(if (snapshot.gatewayIp != "-") snapshot.gatewayIp else "1.1.1.1")
    }
    var tlsPortInput by remember { mutableStateOf("443") }
    var showLabGuide by remember { mutableStateOf(false) }
    var severityFilter by remember { mutableStateOf("ALL") }

    val criticalCount = findings.count { it.severity == "CRITICAL" }
    val highCount = findings.count { it.severity == "HIGH" }
    val mediumCount = findings.count { it.severity == "MEDIUM" }
    val lowCount = findings.count { it.severity == "LOW" }

    val filtered = remember(findings, severityFilter) {
        if (severityFilter == "ALL") findings else findings.filter { it.severity == severityFilter }
    }

    val postureScore = remember(devices, findings) {
        if (devices.isEmpty()) 100
        else (100 - (criticalCount * 22 + highCount * 12 + mediumCount * 5)).coerceIn(5, 100)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Defensive Security Assessment", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Read-only exposure auditing & CVE/CWE advisory matching • Never exploits targets",
                style = MaterialTheme.typography.labelSmall,
                color = NeonGreen
            )
        }

        item {
            CyberCard(accentColor = if (postureScore >= 75) NeonGreen else if (postureScore >= 45) AmberWarning else CrimsonAlert) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("NETWORK POSTURE INDEX", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = "$postureScore / 100",
                            style = MaterialTheme.typography.displaySmall,
                            color = if (postureScore >= 75) NeonGreen else if (postureScore >= 45) AmberWarning else CrimsonAlert
                        )
                        Text(
                            text = "${devices.size} hosts audited • ${findings.size} advisories",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (postureScore >= 75) NeonGreen else AmberWarning,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SeverityStat("CRIT", criticalCount, CrimsonAlert)
                    SeverityStat("HIGH", highCount, HighRiskOrange)
                    SeverityStat("MED", mediumCount, AmberWarning)
                    SeverityStat("LOW", lowCount, NeonGreen)
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onExportPdf,
                        modifier = Modifier.weight(1f).testTag("security_export_pdf"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianBg)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }
                    OutlinedButton(
                        onClick = onExportCsv,
                        modifier = Modifier.weight(1f).testTag("security_export_csv")
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                }
            }
        }

        // Gateway & DNS Integrity Analyzer
        item {
            CyberCard(accentColor = ElectricBlue) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Gateway & DNS Integrity Check", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Detects gateway/DNS drift, NXDOMAIN redirection & cleartext router admin",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    integrityReport?.let {
                        StatusPill(
                            label = it.overallStatus,
                            active = it.overallStatus == "PASS",
                            activeColor = NeonGreen,
                            inactiveColor = if (it.overallStatus == "WARNING") CrimsonAlert else AmberWarning
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onRunIntegrityCheck,
                    enabled = !isCheckingIntegrity,
                    modifier = Modifier.fillMaxWidth().testTag("run_integrity_check_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = ObsidianBg)
                ) {
                    if (isCheckingIntegrity) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ObsidianBg)
                    } else {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Run Gateway & DNS Integrity Audit")
                }

                integrityReport?.let { report ->
                    Spacer(Modifier.height(10.dp))
                    report.checks.forEach { check ->
                        val color = when (check.status) {
                            "PASS" -> NeonGreen
                            "WARNING" -> CrimsonAlert
                            else -> AmberWarning
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("[${check.status}] ${check.title}", style = MaterialTheme.typography.labelMedium, color = color)
                        Text(check.detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("Defense: ${check.mitigation}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
            }
        }

        // Read-Only TLS Certificate & Cipher Inspector
        item {
            CyberCard(accentColor = NeonGreen) {
                Text("TLS Certificate & Cipher Inspector", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Verify X.509 certificate validity, self-signed state, SHA-256 fingerprint, and TLS version",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tlsHostInput,
                        onValueChange = { tlsHostInput = it },
                        label = { Text("Host / IP") },
                        singleLine = true,
                        modifier = Modifier.weight(2f).testTag("tls_host_input")
                    )
                    OutlinedTextField(
                        value = tlsPortInput,
                        onValueChange = { tlsPortInput = it },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("tls_port_input")
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val portNum = tlsPortInput.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 443
                        onAuditTls(tlsHostInput, portNum)
                    },
                    enabled = !isAuditingTls,
                    modifier = Modifier.fillMaxWidth().testTag("run_tls_audit_button")
                ) {
                    if (isAuditingTls) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Inspect TLS Handshake & Certificate")
                }

                tlsReport?.let { rep ->
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${rep.host}:${rep.port}", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                        RiskBadge(level = rep.riskLevel)
                    }
                    Text(rep.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (rep.reachable) {
                        Text("Subject: ${rep.subject}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("Issuer: ${rep.issuer}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("SHA-256: ${rep.sha256Fingerprint}", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                    }
                    Text(rep.recommendation, style = MaterialTheme.typography.bodySmall, color = NeonGreen)
                }
            }
        }

        // Authorized Defensive Lab & Anti-MITM Guide
        item {
            CyberCard(
                modifier = Modifier.clickable { showLabGuide = !showLabGuide }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.School, contentDescription = null, tint = ElectricBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("Educational Lab & MITM Defense Guide", style = MaterialTheme.typography.titleSmall)
                    }
                    Icon(
                        if (showLabGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle Guide"
                    )
                }
                if (showLabGuide) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "• Inspecting Your Own App: Use Android Studio's built-in Network Inspector to observe your app's own HTTP/HTTPS calls during development.\n• Passive LAN Packet Study: Configure Port Mirroring (SPAN) on an owned lab switch/router to capture traffic into Wireshark without spoofing.\n• Stopping MITM Risks: Enforce TLS 1.2/1.3, HSTS, Certificate Pinning, Android Private DNS (DNS-over-TLS), DNSSEC, and Dynamic ARP Inspection (DAI) on managed switches.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "CRITICAL", "HIGH", "MEDIUM", "LOW").forEach { sev ->
                    FilterChip(
                        selected = severityFilter == sev,
                        onClick = { severityFilter = sev },
                        label = { Text(sev) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                CyberCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = NeonGreen)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (findings.isEmpty()) {
                                "No security findings recorded yet. Run a subnet discovery or TCP port scan to evaluate device exposure."
                            } else {
                                "No findings in the $severityFilter category."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { finding ->
                CyberCard(
                    modifier = Modifier.clickable { onDeviceClick(finding.deviceIp) },
                    accentColor = riskColorFor(finding.severity)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${finding.deviceIp}:${finding.port}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricBlue
                        )
                        RiskBadge(level = finding.severity)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(finding.title, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(2.dp))
                    Text(finding.cveReference, style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                    Spacer(Modifier.height(6.dp))
                    Text(finding.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text("Recommendation: ${finding.recommendation}", style = MaterialTheme.typography.bodySmall, color = NeonGreen)
                }
            }
        }
    }
}

@Composable
private fun SeverityStat(label: String, count: Int, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(count.toString(), style = MaterialTheme.typography.titleLarge, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}
