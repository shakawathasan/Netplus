package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DiscoveredDeviceEntity
import com.example.network.LocalNetworkSnapshot
import com.example.ui.SubnetScanUiState
import com.example.ui.components.CyberCard
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.riskColorFor
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun DevicesAndMapScreen(
    devices: List<DiscoveredDeviceEntity>,
    snapshot: LocalNetworkSnapshot,
    scanState: SubnetScanUiState,
    initialMapMode: Boolean = false,
    onStartScan: () -> Unit,
    onDeviceClick: (String) -> Unit,
    onPortScanDevice: (String) -> Unit
) {
    var showMap by remember(initialMapMode) { mutableStateOf(initialMapMode) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(devices, searchQuery, selectedFilter) {
        devices.filter { d ->
            val matchesQuery = searchQuery.isBlank() ||
                d.ipAddress.contains(searchQuery, ignoreCase = true) ||
                d.hostname.contains(searchQuery, ignoreCase = true) ||
                d.manufacturer.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "ONLINE" -> d.isOnline
                "AT_RISK" -> d.riskLevel == "HIGH" || d.riskLevel == "CRITICAL" || d.riskLevel == "MEDIUM"
                "GATEWAY" -> d.isGateway || d.isLocalDevice
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Network Inventory", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${snapshot.subnetCidr} • ${devices.size} discovered",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlue
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showMap,
                    onClick = { showMap = false },
                    label = { Text("List") },
                    leadingIcon = { Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("devices_list_tab")
                )
                FilterChip(
                    selected = showMap,
                    onClick = { showMap = true },
                    label = { Text("Map") },
                    leadingIcon = { Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("devices_map_tab")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (showMap) {
            NetworkTopologyView(
                devices = devices,
                snapshot = snapshot,
                onDeviceClick = onDeviceClick,
                onPortScanDevice = onPortScanDevice,
                onStartScan = onStartScan
            )
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter by IP, hostname, or manufacturer") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("device_search_input"),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "All (${devices.size})", "ONLINE" to "Online", "AT_RISK" to "At Risk", "GATEWAY" to "Router/Self").forEach { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                CyberCard {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Devices, contentDescription = null, tint = TextMuted, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (devices.isEmpty()) "No devices scanned yet" else "No matching devices",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (devices.isEmpty()) "Run a subnet scan to inventory connected hosts on your local network." else "Adjust your search query or filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        if (devices.isEmpty() && !scanState.isScanning) {
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = onStartScan,
                                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianBg)
                            ) {
                                Icon(Icons.Default.Radar, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Subnet Now")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(filtered, key = { "${it.scanId}_${it.ipAddress}" }) { device ->
                        CyberCard(
                            modifier = Modifier
                                .testTag("device_card_${device.ipAddress}")
                                .clickable { onDeviceClick(device.ipAddress) },
                            accentColor = if (device.isGateway) NeonGreen else if (device.isLocalDevice) ElectricBlue else CyberBorder
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ElectricBlue.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconForDeviceType(device),
                                        contentDescription = device.deviceType,
                                        tint = if (device.isGateway) NeonGreen else ElectricBlue
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = device.ipAddress,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        StatusPill(
                                            label = if (device.isOnline) "${device.latencyMs}ms" else "OFFLINE",
                                            active = device.isOnline
                                        )
                                    }
                                    Text(
                                        text = device.hostname,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${device.manufacturer} • ${device.deviceType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (device.openPortsSummary.isNotBlank()) {
                                        Text(
                                            text = "Open: ${device.openPortsSummary}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberWarning,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                RiskBadge(level = device.riskLevel)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkTopologyView(
    devices: List<DiscoveredDeviceEntity>,
    snapshot: LocalNetworkSnapshot,
    onDeviceClick: (String) -> Unit,
    onPortScanDevice: (String) -> Unit,
    onStartScan: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var selectedDevice by remember { mutableStateOf<DiscoveredDeviceEntity?>(null) }

    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val infiniteTransition = rememberInfiniteTransition(label = "topology_pulse")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_phase"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        if (devices.isEmpty()) {
            CyberCard {
                Text("Topology Map Empty", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Scan your subnet to map the router/gateway and connected local hosts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onStartScan,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianBg)
                ) {
                    Text("Discover Network")
                }
            }
            return@Column
        }

        // Legend
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot("Gateway", NeonGreen)
            LegendDot("This Device", ElectricBlue)
            LegendDot("Warning/Risk", AmberWarning)
            Text("Pinch/drag • Tap node", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }

        val gateway = devices.firstOrNull { it.isGateway } ?: devices.first()
        val satellites = devices.filter { it.ipAddress != gateway.ipAddress }

        // Store computed screen positions for tap hit-testing
        val nodePositions = remember { mutableMapOf<String, Offset>() }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF06080C))
                .border(1.dp, CyberBorder, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(0.65f, 2.5f)
                        panX += pan.x
                        panY += pan.y
                    }
                }
                .pointerInput(devices) {
                    detectTapGestures { tapOffset ->
                        val hit = devices.firstOrNull { dev ->
                            val pos = nodePositions[dev.ipAddress] ?: return@firstOrNull false
                            hypot(tapOffset.x - pos.x, tapOffset.y - pos.y) <= 44f * scale
                        }
                        selectedDevice = hit
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f + panX, size.height / 2f + panY)
                val baseRadius = (minOf(size.width, size.height) * 0.34f) * scale

                // Subtle radar rings
                listOf(0.55f, 1.0f, 1.35f).forEach { factor ->
                    drawCircle(
                        color = CyberBorder.copy(alpha = 0.28f),
                        radius = baseRadius * factor,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                }

                nodePositions.clear()
                nodePositions[gateway.ipAddress] = center

                val count = satellites.size.coerceAtLeast(1)
                satellites.forEachIndexed { index, dev ->
                    val angle = (2.0 * PI * index / count) - PI / 2.0
                    val ringRadius = if (index % 2 == 0 || count <= 6) baseRadius else baseRadius * 1.3f
                    val nx = center.x + (ringRadius * cos(angle)).toFloat()
                    val ny = center.y + (ringRadius * sin(angle)).toFloat()
                    val nodeCenter = Offset(nx, ny)
                    nodePositions[dev.ipAddress] = nodeCenter

                    val nodeColor = when {
                        !dev.isOnline -> TextMuted
                        dev.isLocalDevice -> ElectricBlue
                        dev.riskLevel == "CRITICAL" || dev.riskLevel == "HIGH" -> riskColorFor(dev.riskLevel)
                        dev.riskLevel == "MEDIUM" -> AmberWarning
                        else -> NeonGreen
                    }

                    // Link line
                    drawLine(
                        color = nodeColor.copy(alpha = if (dev.isOnline) 0.45f else 0.18f),
                        start = center,
                        end = nodeCenter,
                        strokeWidth = 2.5f,
                        pathEffect = if (!dev.isOnline) PathEffect.dashPathEffect(floatArrayOf(10f, 10f)) else null
                    )

                    // Animated pulse packet dot along active link
                    if (dev.isOnline) {
                        val t = (pulsePhase + index * 0.17f) % 1f
                        val px = center.x + (nodeCenter.x - center.x) * t
                        val py = center.y + (nodeCenter.y - center.y) * t
                        drawCircle(
                            color = nodeColor,
                            radius = 4.5f,
                            center = Offset(px, py)
                        )
                    }

                    // Node circle
                    val isSelected = selectedDevice?.ipAddress == dev.ipAddress
                    if (isSelected) {
                        drawCircle(
                            color = nodeColor.copy(alpha = 0.25f),
                            radius = 28f * scale,
                            center = nodeCenter
                        )
                    }
                    drawCircle(
                        color = CharcoalCard,
                        radius = 19f * scale,
                        center = nodeCenter
                    )
                    drawCircle(
                        color = nodeColor,
                        radius = 19f * scale,
                        center = nodeCenter,
                        style = Stroke(width = if (isSelected) 4f else 2.5f)
                    )

                    // IP label
                    val ipShort = dev.ipAddress.substringAfterLast(".")
                    val labelLayout = textMeasurer.measure(
                        text = ".$ipShort",
                        style = TextStyle(color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                    drawText(
                        textLayoutResult = labelLayout,
                        topLeft = Offset(
                            nodeCenter.x - labelLayout.size.width / 2f,
                            nodeCenter.y + 22f * scale
                        )
                    )
                }

                // Draw Gateway center hub last so it sits on top
                drawCircle(
                    color = NeonGreen.copy(alpha = 0.18f),
                    radius = 34f * scale,
                    center = center
                )
                drawCircle(
                    color = CharcoalCard,
                    radius = 24f * scale,
                    center = center
                )
                drawCircle(
                    color = NeonGreen,
                    radius = 24f * scale,
                    center = center,
                    style = Stroke(width = 3.5f)
                )
                val gwLayout = textMeasurer.measure(
                    text = "GW ${gateway.ipAddress}",
                    style = TextStyle(color = NeonGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
                drawText(
                    textLayoutResult = gwLayout,
                    topLeft = Offset(
                        center.x - gwLayout.size.width / 2f,
                        center.y + 28f * scale
                    )
                )
            }
        }

        selectedDevice?.let { dev ->
            Spacer(Modifier.height(10.dp))
            CyberCard(accentColor = ElectricBlue) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${dev.ipAddress} (${dev.deviceType})", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                        Text("${dev.hostname} • ${dev.manufacturer}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    RiskBadge(level = dev.riskLevel)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onDeviceClick(dev.ipAddress) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianBg)
                    ) {
                        Text("Inspect Profile")
                    }
                    OutlinedButton(
                        onClick = { onPortScanDevice(dev.ipAddress) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Port Scan")
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

private fun iconForDeviceType(device: DiscoveredDeviceEntity): ImageVector {
    val t = device.deviceType.lowercase()
    return when {
        device.isGateway || t.contains("router") -> Icons.Default.Router
        device.isLocalDevice || t.contains("mobile") || t.contains("android") -> Icons.Default.Smartphone
        t.contains("tv") -> Icons.Default.Tv
        t.contains("printer") -> Icons.Default.Print
        t.contains("workstation") || t.contains("server") -> Icons.Default.Computer
        else -> Icons.Default.Devices
    }
}
