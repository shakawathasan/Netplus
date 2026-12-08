package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.DnsLogEntity
import com.example.data.local.TrafficSampleEntity
import com.example.network.LocalNetworkSnapshot
import com.example.ui.components.CyberCard
import com.example.ui.components.Formatters
import com.example.ui.components.LatencySparkline
import com.example.ui.components.LiveThroughputChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun TrafficScreen(
    snapshot: LocalNetworkSnapshot,
    samples: List<TrafficSampleEntity>,
    dnsLogs: List<DnsLogEntity>,
    procNetReadable: Boolean,
    isVpnActive: Boolean,
    onToggleVpn: (Boolean) -> Unit
) {
    val latest = samples.firstOrNull()
    val avgLatency = if (samples.isNotEmpty()) {
        samples.map { it.gatewayLatencyMs }.average().toLong()
    } else 0L
    val totalRxWindow = samples.sumOf { it.rxBytesPerSec }
    val totalTxWindow = samples.sumOf { it.txBytesPerSec }
    val suspiciousDnsCount = dnsLogs.count { it.isSuspicious }

    val tcpCount = latest?.tcpCount ?: 0
    val udpCount = latest?.udpCount ?: 0
    val dnsCount = dnsLogs.size
    val totalProto = (tcpCount + udpCount + dnsCount).coerceAtLeast(1)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Live Traffic & Activity Analysis", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Real-time TrafficStats throughput, gateway latency, and rootless DNS telemetry",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricBlue
            )
        }

        // Live Upload/Download Card
        item {
            CyberCard(accentColor = NeonGreen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live Bandwidth", style = MaterialTheme.typography.titleMedium)
                    StatusPill(label = snapshot.transportType, active = snapshot.isConnected)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("DOWNLOAD (RX)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = latest?.let { Formatters.formatBytesPerSec(it.rxBytesPerSec) } ?: "0 B/s",
                            style = MaterialTheme.typography.headlineSmall,
                            color = NeonGreen
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("UPLOAD (TX)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            text = latest?.let { Formatters.formatBytesPerSec(it.txBytesPerSec) } ?: "0 B/s",
                            style = MaterialTheme.typography.headlineSmall,
                            color = ElectricBlue
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LiveThroughputChart(samples = samples.take(40))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Recent window aggregate: ↓ ${Formatters.formatBytesPerSec(totalRxWindow)}  |  ↑ ${Formatters.formatBytesPerSec(totalTxWindow)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        // Latency & Packet Loss Card
        item {
            CyberCard(accentColor = AmberWarning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gateway Latency & Packet Loss", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = latest?.let { "${it.gatewayLatencyMs} ms" } ?: "--",
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberWarning
                    )
                }
                Spacer(Modifier.height(8.dp))
                LatencySparkline(samples = samples.take(40))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Target: ${snapshot.gatewayIp}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("Avg RTT: ${avgLatency}ms", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(
                        text = "Loss: ${String.format("%.1f", latest?.packetLossPercent ?: 0f)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if ((latest?.packetLossPercent ?: 0f) > 5f) CrimsonAlert else NeonGreen
                    )
                }
            }
        }

        // Protocol Distribution & OS Visibility Notice
        item {
            CyberCard(accentColor = ElectricBlue) {
                Text("Protocol & Connection Metadata", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (procNetReadable || dnsCount > 0) {
                    val tcpFrac = tcpCount.toFloat() / totalProto
                    val udpFrac = udpCount.toFloat() / totalProto
                    val dnsFrac = dnsCount.toFloat() / totalProto

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ObsidianBg)
                    ) {
                        if (tcpFrac > 0f) {
                            Box(Modifier.weight(tcpFrac.coerceAtLeast(0.02f)).fillMaxHeight().background(NeonGreen))
                        }
                        if (udpFrac > 0f) {
                            Box(Modifier.weight(udpFrac.coerceAtLeast(0.02f)).fillMaxHeight().background(ElectricBlue))
                        }
                        if (dnsFrac > 0f) {
                            Box(Modifier.weight(dnsFrac.coerceAtLeast(0.02f)).fillMaxHeight().background(AmberWarning))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("TCP Sockets: $tcpCount", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                        Text("UDP Sockets: $udpCount", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                        Text("DNS Logs: $dnsCount", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                    }
                } else {
                    Text(
                        text = "Android OS Restriction: /proc/net/tcp & /proc/net/udp socket tables are blocked for unprivileged apps on Android 10+. Enable the rootless DNS Inspector below to observe visible DNS queries without root.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Rootless VPN DNS Inspector Control
        item {
            CyberCard(accentColor = if (isVpnActive) NeonGreen else ElectricBlue) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.VpnKey,
                            contentDescription = null,
                            tint = if (isVpnActive) NeonGreen else ElectricBlue
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Rootless DNS Inspector (VPN)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (isVpnActive) "Inspecting visible UDP/53 lookups" else "Off • Tap to start split-DNS VPN",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = isVpnActive,
                        onCheckedChange = onToggleVpn,
                        modifier = Modifier.testTag("vpn_dns_switch")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Transparency: Uses Android VpnService split-routing for DNS only (port 53). Encrypted TLS/HTTPS payloads and private app content are never intercepted or decrypted.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        // Visible DNS Activity Feed
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Dns, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Visible DNS Queries (${dnsLogs.size})", style = MaterialTheme.typography.titleMedium)
                }
                if (suspiciousDnsCount > 0) {
                    StatusPill(label = "$suspiciousDnsCount Flagged", active = true, activeColor = AmberWarning)
                }
            }
        }

        if (dnsLogs.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        text = "No DNS queries captured yet. Enable the Rootless DNS Inspector above to monitor visible domain lookups and detect unusual DNS patterns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(dnsLogs.take(40), key = { it.id }) { log ->
                CyberCard(accentColor = if (log.isSuspicious) AmberWarning else ObsidianBg) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = log.domain,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (log.isSuspicious) AmberWarning else ElectricBlue,
                            modifier = Modifier.weight(1f)
                        )
                        Text(Formatters.formatTime(log.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${log.queryType} • ${log.responseCode} • ${log.latencyMs}ms", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text("Via ${log.upstreamServer}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    if (log.isSuspicious) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(log.reason, style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                        }
                    }
                }
            }
        }
    }
}
