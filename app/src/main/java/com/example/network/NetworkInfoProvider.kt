package com.example.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

data class LocalNetworkSnapshot(
    val isConnected: Boolean,
    val transportType: String,
    val networkName: String,
    val interfaceName: String,
    val localIp: String,
    val prefixLength: Int,
    val subnetCidr: String,
    val gatewayIp: String,
    val dnsServers: List<String>,
    val linkSpeedMbps: Int?,
    val signalDbm: Int?,
    val frequencyMhz: Int?,
    val hasLocationPermission: Boolean,
    val macAccessNote: String
)

class NetworkInfoProvider(private val context: Context) {

    fun getSnapshot(): LocalNetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (activeNetwork == null || caps == null || linkProps == null) {
            return LocalNetworkSnapshot(
                isConnected = false,
                transportType = "Offline",
                networkName = "No Active Network",
                interfaceName = "-",
                localIp = "0.0.0.0",
                prefixLength = 24,
                subnetCidr = "Unavailable",
                gatewayIp = "-",
                dnsServers = emptyList(),
                linkSpeedMbps = null,
                signalDbm = null,
                frequencyMhz = null,
                hasLocationPermission = hasLocation,
                macAccessNote = osMacRestrictionLabel()
            )
        }

        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Other"
        }

        val ipv4Link: LinkAddress? = linkProps.linkAddresses.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        }

        val localIp = ipv4Link?.address?.hostAddress ?: findInterfaceIpv4() ?: "0.0.0.0"
        val prefixLength = ipv4Link?.prefixLength ?: 24
        val subnetCidr = computeSubnetCidr(localIp, prefixLength)

        val gatewayFromRoutes = linkProps.routes
            .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress

        val dnsServers = linkProps.dnsServers
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }

        var ssid: String? = null
        var linkSpeed: Int? = null
        var rssi: Int? = null
        var freq: Int? = null
        var wifiGateway: String? = null

        if (transport == "Wi-Fi") {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiManager != null) {
                @Suppress("DEPRECATION")
                val wifiInfo = wifiManager.connectionInfo
                if (wifiInfo != null) {
                    val rawSsid = wifiInfo.ssid?.removeSurrounding("\"")
                    if (!rawSsid.isNullOrBlank() && rawSsid != "<unknown ssid>") {
                        ssid = rawSsid
                    }
                    if (wifiInfo.linkSpeed > 0) linkSpeed = wifiInfo.linkSpeed
                    if (wifiInfo.rssi in -120..-1) rssi = wifiInfo.rssi
                    if (wifiInfo.frequency > 0) freq = wifiInfo.frequency
                }
                @Suppress("DEPRECATION")
                val dhcp = wifiManager.dhcpInfo
                if (dhcp != null && dhcp.gateway != 0) {
                    wifiGateway = intToIp(dhcp.gateway)
                }
            }
        }

        val resolvedGateway = gatewayFromRoutes
            ?: wifiGateway
            ?: inferFallbackGateway(localIp)

        val ifaceName = linkProps.interfaceName ?: "wlan0"
        val resolvedName = ssid ?: when (transport) {
            "Wi-Fi" -> if (hasLocation) "Wi-Fi ($ifaceName)" else "Wi-Fi (Location permission needed for SSID)"
            else -> "$transport ($ifaceName)"
        }

        return LocalNetworkSnapshot(
            isConnected = true,
            transportType = transport,
            networkName = resolvedName,
            interfaceName = ifaceName,
            localIp = localIp,
            prefixLength = prefixLength,
            subnetCidr = subnetCidr,
            gatewayIp = resolvedGateway,
            dnsServers = dnsServers,
            linkSpeedMbps = linkSpeed,
            signalDbm = rssi,
            frequencyMhz = freq,
            hasLocationPermission = hasLocation,
            macAccessNote = osMacRestrictionLabel()
        )
    }

    private fun osMacRestrictionLabel(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Restricted by Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) privacy policy"
        } else {
            "Accessible via ARP table when available"
        }

    private fun findInterfaceIpv4(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        fun computeSubnetCidr(ip: String, prefix: Int): String {
            val parts = ip.split(".")
            if (parts.size != 4) return "0.0.0.0/24"
            val ipInt = ipToInt(ip) ?: return "$ip/$prefix"
            val mask = if (prefix <= 0) 0 else (-1 shl (32 - prefix.coerceIn(1, 32)))
            val network = ipInt and mask
            return "${intToNetworkOrderIp(network)}/$prefix"
        }

        fun enumerateSubnetHosts(localIp: String, prefix: Int, gatewayIp: String): List<String> {
            val ipInt = ipToInt(localIp) ?: return emptyList()
            // Cap host sweep safely to at most a /24 window around localIp so large /16 networks finish quickly
            val effectivePrefix = prefix.coerceIn(24, 30)
            val mask = -1 shl (32 - effectivePrefix)
            val network = ipInt and mask
            val broadcast = network or mask.inv()
            val hosts = LinkedHashSet<String>()
            if (ipToInt(gatewayIp) != null) {
                hosts.add(gatewayIp)
            }
            hosts.add(localIp)
            for (addr in (network + 1) until broadcast) {
                hosts.add(intToNetworkOrderIp(addr))
                if (hosts.size >= 254) break
            }
            return hosts.toList()
        }

        fun ipToInt(ip: String): Int? {
            val parts = ip.split(".")
            if (parts.size != 4) return null
            var result = 0
            for (p in parts) {
                val octet = p.toIntOrNull() ?: return null
                if (octet !in 0..255) return null
                result = (result shl 8) or octet
            }
            return result
        }

        fun intToNetworkOrderIp(value: Int): String {
            return "${(value ushr 24) and 0xFF}.${(value ushr 16) and 0xFF}.${(value ushr 8) and 0xFF}.${value and 0xFF}"
        }

        private fun intToIp(littleEndianInt: Int): String {
            return "${littleEndianInt and 0xFF}.${(littleEndianInt shr 8) and 0xFF}.${(littleEndianInt shr 16) and 0xFF}.${(littleEndianInt shr 24) and 0xFF}"
        }

        private fun inferFallbackGateway(localIp: String): String {
            val parts = localIp.split(".")
            return if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}.1" else "192.168.1.1"
        }
    }
}
