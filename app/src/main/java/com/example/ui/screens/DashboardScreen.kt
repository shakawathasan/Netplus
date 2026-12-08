package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AlertEventEntity
import com.example.data.local.DiscoveredDeviceEntity
import com.example.data.local.SecurityFindingEntity
import com.example.data.local.TrafficSampleEntity
import com.example.network.LocalNetworkSnapshot
import com.example.ui.SubnetScanUiState
import com.example.ui.components.CyberCard
import com.example.ui.components.Formatters
import com.example.ui.components.LiveThroughputChart
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
    snapshot: LocalNetworkSnapshot,
    scanState: SubnetScanUiState,
    devices: List<DiscoveredDeviceEntity>,
    findings: List<SecurityFindingEntity>,
    alerts: List<AlertEventEntity>,
    trafficSamples: List<TrafficSampleEntity>,
    isVpnActive: Boolean,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenCompare: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSecurity: () -> Unit,
    onDeviceClick: (String) -> Unit
) {
    val latestTraffic = trafficSamples.firstOrNull()
    val criticalOrHighCount = findings.count { it.severity == "CRITICAL" || it.severity == "HIGH" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Network Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CharcoalElevated)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_cyber_banner),
                    contentDescription = "Network Telemetry Banner",
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.24f),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(ObsidianBg.copy(alpha = 0.45f), ObsidianBg.copy(alpha = 0.92f))
                            )
                        )
                )
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = snapshot.networkName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${snapshot.transportType} • ${snapshot.interfaceName} • Rootless Mode",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlue
                            )
                        }
                        StatusPill(
                            label = if (snapshot.isConnected) "ONLINE" else "OFFLINE",
                            active = snapshot.isConnected
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        NetworkMetaStat("LOCAL IP", snapshot.localIp)
                        NetworkMetaStat("GATEWAY", snapshot.gatewayIp)
                        NetworkMetaStat("SUBNET", snapshot.subnetCidr)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "DNS: ${snapshot.dnsServers.joinToString(", ").ifBlank { "None" }}" +
                            (snapshot.linkSpeedMbps?.let { "  •  ${it} Mbps" } ?: "") +
                            (snapshot.signalDbm?.let { "  •  ${it} dBm" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )

                    if (snapshot.transportType == "Wi-Fi" && !snapshot.hasLocationPermission) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestLocation,
                            modifier = Modifier.testTag("grant_location_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Grant Location for Wi-Fi SSID", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    if (scanState.isScanning) {
                        val progress = if (scanState.totalHosts > 0) {
                            scanState.scannedHosts.toFloat() / scanState.totalHosts.toFloat()
                        } else 0f
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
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
                                text = "Probing ${scanState.currentTarget} (${scanState.scannedHosts}/${scanState.totalHosts}) • Found ${scanState.foundCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonGreen
                            )
                            OutlinedButton(
                                onClick = onCancelScan,
                                modifier = Modifier.testTag("cancel_subnet_scan_button"),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Cancel", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    } else {
                        Button(
                            onClick = onStartScan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("start_subnet_scan_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonGreen,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "DISCOVER SUBNET DEVICES",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    scanState.lastError?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = CrimsonAlert)
                    }
                }
            }
        }

        // KPI Summary Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    title = "HOSTS",
                    value = devices.size.toString(),
                    subtitle = "${devices.count { it.isOnline }} online",
                    accent = NeonGreen,
                    icon = Icons.Default.Devices,
                    modifier = Modifier.weight(1f).clickable { onOpenDevices() }
                )
                KpiTile(
                    title = "RISK ALERTS",
                    value = criticalOrHighCount.toString(),
                    subtitle = "${findings.size} total advisories",
                    accent = if (criticalOrHighCount > 0) CrimsonAlert else NeonGreen,
                    icon = Icons.Default.Security,
                    modifier = Modifier.weight(1f).clickable { onOpenSecurity() }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    title = "GATEWAY RTT",
                    value = latestTraffic?.let { "${it.gatewayLatencyMs} ms" } ?: "--",
                    subtitle = latestTraffic?.let { "Loss ${String.format("%.0f", it.packetLossPercent)}%" } ?: "Probing...",
                    accent = ElectricBlue,
                    icon = Icons.Default.Router,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    title = "DNS INSPECTOR",
                    value = if (isVpnActive) "ACTIVE" else "STANDBY",
                    subtitle = if (isVpnActive) "Local VPN active" else "Tap Traffic tab",
                    accent = if (isVpnActive) NeonGreen else AmberWarning,
                    icon = Icons.Default.VerifiedUser,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Module Shortcuts (Map, Compare, History)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionChip(
                    label = "Topology Map",
                    icon = Icons.Default.Hub,
                    color = ElectricBlue,
                    modifier = Modifier.weight(1f).testTag("quick_map_button"),
                    onClick = onOpenMap
                )
                QuickActionChip(
                    label = "Compare Scans",
                    icon = Icons.Default.CompareArrows,
                    color = NeonGreen,
                    modifier = Modifier.weight(1f).testTag("quick_compare_button"),
                    onClick = onOpenCompare
                )
                QuickActionChip(
                    label = "Reports",
                    icon = Icons.Default.History,
                    color = AmberWarning,
                    modifier = Modifier.weight(1f).testTag("quick_history_button"),
                    onClick = onOpenHistory
                )
            }
        }

        // Live Traffic Snapshot
        item {
            CyberCard(accentColor = ElectricBlue) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live Device Throughput", style = MaterialTheme.typography.titleMedium)
                    latestTraffic?.let {
                        Text(
                            text = "↓ ${Formatters.formatBytesPerSec(it.rxBytesPerSec)}  ↑ ${Formatters.formatBytesPerSec(it.txBytesPerSec)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonGreen
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LiveThroughputChart(samples = trafficSamples.take(30))
            }
        }

        // Discovered Devices Preview or Empty Tip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Active LAN Inventory", style = MaterialTheme.typography.titleMedium)
                if (devices.isNotEmpty()) {
                    Text(
                        text = "View All (${devices.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricBlue,
                        modifier = Modifier.clickable { onOpenDevices() }.padding(4.dp)
                    )
                }
            }
        }

        if (devices.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        text = "No subnet inventory recorded yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap \"Discover Subnet Devices\" above to sweep your authorized Wi-Fi or LAN subnet using rootless ICMP, TCP, and mDNS probes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(devices.take(4), key = { "${it.scanId}_${it.ipAddress}" }) { device ->
                CyberCard(
                    modifier = Modifier.clickable { onDeviceClick(device.ipAddress) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.ipAddress,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (device.isGateway) NeonGreen else ElectricBlue
                            )
                            Text(
                                text = "${device.hostname} • ${device.deviceType}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${device.manufacturer} • ${device.latencyMs}ms",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        RiskBadge(level = device.riskLevel)
                    }
                }
            }
        }

        // Recent Alerts
        item {
            Text("Recent Security & Network Alerts", style = MaterialTheme.typography.titleMedium)
        }
        if (alerts.isEmpty()) {
            item {
                CyberCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = TextMuted)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "No anomalies or inventory deltas recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(alerts.take(4), key = { it.id }) { alert ->
                CyberCard(
                    accentColor = if (alert.severity == "CRITICAL" || alert.severity == "HIGH") CrimsonAlert else AmberWarning
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (alert.severity == "CRITICAL" || alert.severity == "HIGH") CrimsonAlert else AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(alert.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(Formatters.formatTime(alert.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(alert.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        // Authorized use disclaimer
        item {
            Text(
                text = "Authorized Defensive Diagnostics Only • Strict Rootless Mode • Encrypted payloads are never decrypted.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun NetworkMetaStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun KpiTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    CyberCard(modifier = modifier, accentColor = accent) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium, color = accent)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    CyberCard(
        modifier = modifier.minimumInteractiveComponentSize().clickable(onClick = onClick),
        accentColor = color
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}
