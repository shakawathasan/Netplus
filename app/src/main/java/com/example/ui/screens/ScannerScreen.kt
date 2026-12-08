package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.DiscoveredDeviceEntity
import com.example.ui.PortScanUiState
import com.example.ui.components.CyberCard
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.riskColorFor
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun ScannerScreen(
    state: PortScanUiState,
    discoveredDevices: List<DiscoveredDeviceEntity>,
    onTargetChanged: (String) -> Unit,
    onModeChanged: (Boolean) -> Unit,
    onCustomRangeChanged: (String) -> Unit,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onExportResults: () -> Unit
) {
    var statusFilter by remember { mutableStateOf("OPEN") }

    val visibleResults = remember(state.activeResults, statusFilter) {
        when (statusFilter) {
            "OPEN" -> state.activeResults.filter { it.status == "OPEN" }
            "CLOSED" -> state.activeResults.filter { it.status == "CLOSED" }
            "FILTERED" -> state.activeResults.filter { it.status == "FILTERED" }
            else -> state.activeResults
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("TCP Port & Service Scanner", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Rootless non-destructive connect scan & banner check",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue
                    )
                }
                if (state.activeResults.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onExportResults,
                        modifier = Modifier.testTag("export_port_scan_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV")
                    }
                }
            }
        }

        item {
            CyberCard(accentColor = ElectricBlue) {
                OutlinedTextField(
                    value = state.targetIp,
                    onValueChange = onTargetChanged,
                    label = { Text("Target Host IP (e.g. Gateway or LAN Device)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("scanner_target_input"),
                    shape = RoundedCornerShape(10.dp)
                )

                if (discoveredDevices.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Quick-Pick Discovered Hosts:", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        discoveredDevices.take(10).forEach { dev ->
                            FilterChip(
                                selected = state.targetIp == dev.ipAddress,
                                onClick = { onTargetChanged(dev.ipAddress) },
                                label = {
                                    Text(
                                        if (dev.isGateway) "${dev.ipAddress} (GW)" else dev.ipAddress,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !state.useCustomRange,
                        onClick = { onModeChanged(false) },
                        label = { Text("Common Ports (40)") },
                        modifier = Modifier.testTag("mode_common_ports")
                    )
                    FilterChip(
                        selected = state.useCustomRange,
                        onClick = { onModeChanged(true) },
                        label = { Text("Custom Range") },
                        modifier = Modifier.testTag("mode_custom_ports")
                    )
                }

                if (state.useCustomRange) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.customRangeText,
                        onValueChange = onCustomRangeChanged,
                        label = { Text("Port Range (e.g. 1-1024 or 22,80,443,8080-8090)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("scanner_custom_range_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                state.errorMessage?.let { err ->
                    Spacer(Modifier.height(8.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = CrimsonAlert)
                }

                Spacer(Modifier.height(12.dp))
                if (state.isScanning) {
                    val progress = if (state.totalPorts > 0) {
                        state.scannedPorts.toFloat() / state.totalPorts.toFloat()
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = NeonGreen,
                        trackColor = ObsidianBg
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Port ${state.currentPort} (${state.scannedPorts}/${state.totalPorts}) • Open: ${state.openCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonGreen
                        )
                        OutlinedButton(
                            onClick = onCancelScan,
                            modifier = Modifier.testTag("cancel_port_scan_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Cancel", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancel")
                        }
                    }
                } else {
                    Button(
                        onClick = onStartScan,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("start_port_scan_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Radar, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("START TCP PORT SCAN", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (state.activeResults.isNotEmpty()) {
            item {
                val openCount = state.activeResults.count { it.status == "OPEN" }
                val closedCount = state.activeResults.count { it.status == "CLOSED" }
                val filteredCount = state.activeResults.count { it.status == "FILTERED" }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = statusFilter == "OPEN",
                        onClick = { statusFilter = "OPEN" },
                        label = { Text("Open ($openCount)") }
                    )
                    FilterChip(
                        selected = statusFilter == "CLOSED",
                        onClick = { statusFilter = "CLOSED" },
                        label = { Text("Closed ($closedCount)") }
                    )
                    FilterChip(
                        selected = statusFilter == "FILTERED",
                        onClick = { statusFilter = "FILTERED" },
                        label = { Text("Filtered ($filteredCount)") }
                    )
                    FilterChip(
                        selected = statusFilter == "ALL",
                        onClick = { statusFilter = "ALL" },
                        label = { Text("All (${state.activeResults.size})") }
                    )
                }
            }

            if (visibleResults.isEmpty()) {
                item {
                    CyberCard {
                        Text(
                            text = "No ports matched filter \"$statusFilter\". Switch to All or Closed/Filtered to inspect probe responses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                items(visibleResults, key = { "${it.deviceIp}_${it.port}" }) { result ->
                    CyberCard(
                        accentColor = if (result.status == "OPEN") riskColorFor(result.riskLevel) else TextMuted.copy(alpha = 0.4f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${result.port}/${result.protocol} • ${result.serviceName}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = result.deviceIp,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    label = result.status,
                                    active = result.status == "OPEN",
                                    activeColor = NeonGreen,
                                    inactiveColor = if (result.status == "FILTERED") AmberWarning else TextMuted
                                )
                                if (result.status == "OPEN") {
                                    RiskBadge(level = result.riskLevel)
                                }
                            }
                        }
                        if (result.banner.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Banner: ${result.banner}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue
                            )
                        }
                        if (result.status == "OPEN" && (result.riskLevel == "HIGH" || result.riskLevel == "CRITICAL")) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Exposed service warning: audit encryption & firewall rules.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonAlert
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
