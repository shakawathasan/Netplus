package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "netpulse_settings")

data class MonitorSettings(
    val authorizedOnlyAccepted: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val notifyNewDevice: Boolean = true,
    val notifyDeviceOffline: Boolean = true,
    val notifyNewOpenPort: Boolean = true,
    val notifySuspiciousDns: Boolean = true,
    val portTimeoutMs: Int = 450,
    val hostProbeTimeoutMs: Int = 350,
    val autoMonitorTraffic: Boolean = true,
    val highLatencyThresholdMs: Int = 120
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val AUTHORIZED_ACCEPTED = booleanPreferencesKey("authorized_accepted")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_NEW_DEVICE = booleanPreferencesKey("notify_new_device")
        val NOTIFY_DEVICE_OFFLINE = booleanPreferencesKey("notify_device_offline")
        val NOTIFY_NEW_OPEN_PORT = booleanPreferencesKey("notify_new_open_port")
        val NOTIFY_SUSPICIOUS_DNS = booleanPreferencesKey("notify_suspicious_dns")
        val PORT_TIMEOUT_MS = intPreferencesKey("port_timeout_ms")
        val HOST_TIMEOUT_MS = intPreferencesKey("host_timeout_ms")
        val AUTO_MONITOR_TRAFFIC = booleanPreferencesKey("auto_monitor_traffic")
        val HIGH_LATENCY_MS = intPreferencesKey("high_latency_ms")
    }

    val settingsFlow: Flow<MonitorSettings> = context.dataStore.data.map { prefs ->
        MonitorSettings(
            authorizedOnlyAccepted = prefs[Keys.AUTHORIZED_ACCEPTED] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyNewDevice = prefs[Keys.NOTIFY_NEW_DEVICE] ?: true,
            notifyDeviceOffline = prefs[Keys.NOTIFY_DEVICE_OFFLINE] ?: true,
            notifyNewOpenPort = prefs[Keys.NOTIFY_NEW_OPEN_PORT] ?: true,
            notifySuspiciousDns = prefs[Keys.NOTIFY_SUSPICIOUS_DNS] ?: true,
            portTimeoutMs = prefs[Keys.PORT_TIMEOUT_MS] ?: 450,
            hostProbeTimeoutMs = prefs[Keys.HOST_TIMEOUT_MS] ?: 350,
            autoMonitorTraffic = prefs[Keys.AUTO_MONITOR_TRAFFIC] ?: true,
            highLatencyThresholdMs = prefs[Keys.HIGH_LATENCY_MS] ?: 120
        )
    }

    suspend fun updateSettings(transform: (MonitorSettings) -> MonitorSettings) {
        context.dataStore.edit { prefs ->
            val current = MonitorSettings(
                authorizedOnlyAccepted = prefs[Keys.AUTHORIZED_ACCEPTED] ?: true,
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                notifyNewDevice = prefs[Keys.NOTIFY_NEW_DEVICE] ?: true,
                notifyDeviceOffline = prefs[Keys.NOTIFY_DEVICE_OFFLINE] ?: true,
                notifyNewOpenPort = prefs[Keys.NOTIFY_NEW_OPEN_PORT] ?: true,
                notifySuspiciousDns = prefs[Keys.NOTIFY_SUSPICIOUS_DNS] ?: true,
                portTimeoutMs = prefs[Keys.PORT_TIMEOUT_MS] ?: 450,
                hostProbeTimeoutMs = prefs[Keys.HOST_TIMEOUT_MS] ?: 350,
                autoMonitorTraffic = prefs[Keys.AUTO_MONITOR_TRAFFIC] ?: true,
                highLatencyThresholdMs = prefs[Keys.HIGH_LATENCY_MS] ?: 120
            )
            val updated = transform(current)
            prefs[Keys.AUTHORIZED_ACCEPTED] = updated.authorizedOnlyAccepted
            prefs[Keys.NOTIFICATIONS_ENABLED] = updated.notificationsEnabled
            prefs[Keys.NOTIFY_NEW_DEVICE] = updated.notifyNewDevice
            prefs[Keys.NOTIFY_DEVICE_OFFLINE] = updated.notifyDeviceOffline
            prefs[Keys.NOTIFY_NEW_OPEN_PORT] = updated.notifyNewOpenPort
            prefs[Keys.NOTIFY_SUSPICIOUS_DNS] = updated.notifySuspiciousDns
            prefs[Keys.PORT_TIMEOUT_MS] = updated.portTimeoutMs
            prefs[Keys.HOST_TIMEOUT_MS] = updated.hostProbeTimeoutMs
            prefs[Keys.AUTO_MONITOR_TRAFFIC] = updated.autoMonitorTraffic
            prefs[Keys.HIGH_LATENCY_MS] = updated.highLatencyThresholdMs
        }
    }
}
