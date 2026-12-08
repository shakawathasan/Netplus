package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AlertEventEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.repository.ScanComparisonResult
import com.example.ui.components.CyberCard
import com.example.ui.components.Formatters
import com.example.ui.components.RiskBadge
import com.example.ui.components.riskColorFor
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun HistoryAndCompareScreen(
    sessions: List<ScanSessionEntity>,
    alerts: List<AlertEventEntity>,
    comparison: ScanComparisonResult?,
    initialCompareMode: Boolean = false,
    onAutoCompare: () -> Unit,
    onSelectComparePair: (Long, Long) -> Unit,
    onMarkAlertsRead: () -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit
) {
    var activeTab by remember(initialCompareMode) {
        mutableStateOf(if (initialCompareMode) "COMPARE" else "SCANS")
    }
    var searchQuery by remember { mutableStateOf("") }
    var selectedBaselineId by remember { mutableStateOf<Long?>(null) }
    var selectedTargetId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(activeTab, sessions.size) {
        if (activeTab == "COMPARE" && comparison == null && sessions.size >= 2) {
            onAutoCompare()
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Reports, History & Diff", style = MaterialTheme.typography.headlineSmall)
                Text("${sessions.size} scan sessions • ${alerts.size} alerts", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onExportPdf, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onExportCsv, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    Icon(Icons.Default.TableView, contentDescription = "Export CSV", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = activeTab == "SCANS",
                onClick = { activeTab = "SCANS" },
                label = { Text("Scan History") },
                leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            FilterChip(
                selected = activeTab == "COMPARE",
                onClick = { activeTab = "COMPARE" },
                label = { Text("Compare") },
                leadingIcon = { Icon(Icons.Default.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("history_compare_tab")
            )
            FilterChip(
                selected = activeTab == "ALERTS",
                onClick = { activeTab = "ALERTS" },
                label = { Text("Alerts (${alerts.count { !it.isRead }})") }
            )
        }

        Spacer(Modifier.height(10.dp))

        when (activeTab) {
            "SCANS" -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search network name, gateway, or subnet") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(Modifier.height(10.dp))
                val filteredSessions = sessions.filter {
                    searchQuery.isBlank() ||
                        it.networkName.contains(searchQuery, ignoreCase = true) ||
                        it.subnetCidr.contains(searchQuery, ignoreCase = true) ||
                        it.gatewayIp.contains(searchQuery, ignoreCase = true)
                }
                if (filteredSessions.isEmpty()) {
                    CyberCard {
                        Text("No scan sessions stored yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filteredSessions, key = { it.id }) { s ->
                            CyberCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(s.networkName, style = MaterialTheme.typography.titleSmall, color = NeonGreen)
                                    Text(Formatters.formatDateTime(s.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("Subnet: ${s.subnetCidr} • GW: ${s.gatewayIp} • Local: ${s.localIp}", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Devices: ${s.deviceCount} • Open Ports: ${s.openPortCount} • High Risk: ${s.highRiskCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            "COMPARE" -> {
                if (sessions.size < 2) {
                    CyberCard {
                        Text("Need at Least 2 Scans to Compare", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Run two subnet scans (either on the same network over time or across configuration changes) to compare new devices, disappeared devices, and newly exposed ports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            CyberCard(accentColor = ElectricBlue) {
                                Text("Select Baseline & Target Scans", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(6.dp))
                                sessions.take(6).forEach { s ->
                                    val isBase = selectedBaselineId == s.id
                                    val isTarget = selectedTargetId == s.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (selectedBaselineId == null || (selectedBaselineId != null && selectedTargetId != null)) {
                                                    selectedBaselineId = s.id
                                                    selectedTargetId = null
                                                } else if (s.id != selectedBaselineId) {
                                                    selectedTargetId = s.id
                                                    onSelectComparePair(selectedBaselineId!!, s.id)
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "#${s.id} • ${s.networkName} (${s.deviceCount} hosts)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isBase) AmberWarning else if (isTarget) NeonGreen else TextSecondary
                                        )
                                        Text(
                                            text = if (isBase) "BASELINE" else if (isTarget) "TARGET" else Formatters.formatDateTime(s.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isBase) AmberWarning else if (isTarget) NeonGreen else TextMuted
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Button(
                                    onClick = onAutoCompare,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianBg)
                                ) {
                                    Text("Compare Latest Two Scans")
                                }
                            }
                        }

                        comparison?.let { diff ->
                            item {
                                CyberCard(accentColor = NeonGreen) {
                                    Text(
                                        "Diff: Scan #${diff.baselineSession.id} → Scan #${diff.targetSession.id}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = NeonGreen
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    DiffSection("Newly Discovered Devices (${diff.newlyDiscoveredDevices.size})", diff.newlyDiscoveredDevices.map { "${it.ipAddress} (${it.hostname})" }, NeonGreen)
                                    DiffSection("Disappeared Devices (${diff.disappearedDevices.size})", diff.disappearedDevices.map { "${it.ipAddress} (${it.hostname})" }, AmberWarning)
                                    DiffSection("Newly Exposed Ports (${diff.newlyExposedPorts.size})", diff.newlyExposedPorts.map { "${it.deviceIp}:${it.port}/${it.serviceName}" }, CrimsonAlert)
                                    DiffSection("Closed Ports (${diff.closedPorts.size})", diff.closedPorts.map { "${it.deviceIp}:${it.port}/${it.serviceName}" }, ElectricBlue)
                                    DiffSection("Service / Banner Changes (${diff.serviceChanges.size})", diff.serviceChanges, AmberWarning)
                                    DiffSection("Network Config Changes (${diff.networkConfigChanges.size})", diff.networkConfigChanges, ElectricBlue)
                                }
                            }
                        }
                    }
                }
            }

            "ALERTS" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onMarkAlertsRead) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mark All Read")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (alerts.isEmpty()) {
                    CyberCard {
                        Text("No alerts generated yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(alerts, key = { it.id }) { alert ->
                            CyberCard(accentColor = riskColorFor(alert.severity)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(alert.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    RiskBadge(level = alert.severity)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(alert.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text(Formatters.formatDateTime(alert.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffSection(title: String, items: List<String>, color: androidx.compose.ui.graphics.Color) {
    Spacer(Modifier.height(8.dp))
    Text(title, style = MaterialTheme.typography.labelMedium, color = color)
    if (items.isEmpty()) {
        Text("  • None", style = MaterialTheme.typography.bodySmall, color = TextMuted)
    } else {
        items.forEach { line ->
            Text("  • $line", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}
