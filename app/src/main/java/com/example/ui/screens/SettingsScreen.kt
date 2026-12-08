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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.preferences.MonitorSettings
import com.example.network.LocalNetworkSnapshot
import com.example.ui.components.CyberCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: MonitorSettings,
    snapshot: LocalNetworkSnapshot,
    onUpdateSettings: ((MonitorSettings) -> MonitorSettings) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Monitor Configuration", style = MaterialTheme.typography.headlineSmall)
            Text("Rootless Engine Preferences & OS Transparency", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
        }

        item {
            CyberCard(accentColor = NeonGreen) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = NeonGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("Strict Rootless Architecture", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "NetPulse operates 100% without root, Magisk, or superuser access. Discovery uses standard ICMP/TCP/mDNS probes; traffic telemetry uses TrafficStats; DNS visibility uses Android VpnService split-routing.\n\nOS Limitations on Unrooted Android 10+:\n• Remote device MAC addresses via /proc/net/arp are restricted by SELinux.\n• Other apps' raw TCP payloads and encrypted HTTPS/TLS contents are never decrypted.\n• Full promiscuous Wi-Fi monitor mode requires external hardware/router SPAN ports.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        item {
            CyberCard {
                Text("Permissions & Telemetry Access", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("MAC Access Status: ${snapshot.macAccessNote}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRequestLocationPermission,
                        modifier = Modifier.weight(1f).testTag("settings_location_perm")
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Wi-Fi SSID")
                    }
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.weight(1f).testTag("settings_notif_perm")
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Alerts")
                    }
                }
            }
        }

        item {
            CyberCard {
                Text("Alert Triggers", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                SettingSwitch("System Notifications", settings.notificationsEnabled) { checked ->
                    onUpdateSettings { it.copy(notificationsEnabled = checked) }
                }
                SettingSwitch("New Device Joined Subnet", settings.notifyNewDevice) { checked ->
                    onUpdateSettings { it.copy(notifyNewDevice = checked) }
                }
                SettingSwitch("Known Device Unavailable", settings.notifyDeviceOffline) { checked ->
                    onUpdateSettings { it.copy(notifyDeviceOffline = checked) }
                }
                SettingSwitch("High-Risk Open Port Alert", settings.notifyNewOpenPort) { checked ->
                    onUpdateSettings { it.copy(notifyNewOpenPort = checked) }
                }
                SettingSwitch("Suspicious DNS Pattern Alert", settings.notifySuspiciousDns) { checked ->
                    onUpdateSettings { it.copy(notifySuspiciousDns = checked) }
                }
                SettingSwitch("Auto-Poll Live Traffic", settings.autoMonitorTraffic) { checked ->
                    onUpdateSettings { it.copy(autoMonitorTraffic = checked) }
                }
            }
        }

        item {
            CyberCard {
                Text("Scanner Timeouts & Latency Threshold", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))

                Text("TCP Port Timeout: ${settings.portTimeoutMs} ms", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                Slider(
                    value = settings.portTimeoutMs.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(portTimeoutMs = v.toInt()) } },
                    valueRange = 200f..1500f
                )

                Text("Host Probe Timeout: ${settings.hostProbeTimeoutMs} ms", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                Slider(
                    value = settings.hostProbeTimeoutMs.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(hostProbeTimeoutMs = v.toInt()) } },
                    valueRange = 150f..1000f
                )

                Text("High Latency Alert Threshold: ${settings.highLatencyThresholdMs} ms", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                Slider(
                    value = settings.highLatencyThresholdMs.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(highLatencyThresholdMs = v.toInt()) } },
                    valueRange = 50f..500f
                )
            }
        }

        item {
            CyberCard(accentColor = CrimsonAlert) {
                Text("Local Room Storage", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Purge all locally saved scan sessions, device inventories, traffic history, and DNS logs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onClearHistory,
                    modifier = Modifier.fillMaxWidth().testTag("settings_clear_history"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert)
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Local Scan & Traffic History")
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
