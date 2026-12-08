package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.data.local.DiscoveredDeviceEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

sealed class DiscoveryProgress {
    data class Scanning(
        val scannedCount: Int,
        val totalCount: Int,
        val foundCount: Int,
        val currentTarget: String
    ) : DiscoveryProgress()

    data class Completed(
        val devices: List<DiscoveredDeviceEntity>,
        val durationMs: Long
    ) : DiscoveryProgress()
}

class NetworkDiscoveryEngine(private val context: Context) {

    private val mdnsServiceTypes = listOf(
        "_http._tcp.",
        "_https._tcp.",
        "_ssh._tcp.",
        "_smb._tcp.",
        "_ipp._tcp.",
        "_googlecast._tcp.",
        "_airplay._tcp.",
        "_hap._tcp."
    )

    private val quickProbePorts = listOf(80, 443, 22, 445, 53, 8080, 554, 9100, 3389, 5000, 62078)

    fun discoverSubnet(
        scanId: Long,
        snapshot: LocalNetworkSnapshot,
        probeTimeoutMs: Int = 350
    ): Flow<DiscoveryProgress> = channelFlow {
        val startMs = System.currentTimeMillis()
        val targets = NetworkInfoProvider.enumerateSubnetHosts(
            localIp = snapshot.localIp,
            prefix = snapshot.prefixLength,
            gatewayIp = snapshot.gatewayIp
        )
        val total = targets.size
        if (total == 0) {
            send(DiscoveryProgress.Completed(emptyList(), 0L))
            return@channelFlow
        }

        val mdnsMap = ConcurrentHashMap<String, MutableList<String>>()
        val mdnsHostnames = ConcurrentHashMap<String, String>()

        // Launch best-effort NSD/mDNS discovery in parallel while sweeping subnet
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiManager?.createMulticastLock("netpulse_mdns_lock")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }

        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()
        if (nsdManager != null) {
            for (serviceType in mdnsServiceTypes) {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        runCatching {
                            @Suppress("DEPRECATION")
                            nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(resolved: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val ip = resolved.host?.hostAddress ?: return
                                    val list = mdnsMap.getOrPut(ip) { mutableListOf() }
                                    list.add("${resolved.serviceName} (${resolved.serviceType})")
                                    if (!resolved.serviceName.isNullOrBlank()) {
                                        mdnsHostnames.putIfAbsent(ip, resolved.serviceName)
                                    }
                                }
                            })
                        }
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                runCatching {
                    nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                    activeListeners.add(listener)
                }
            }
        }

        val discovered = ConcurrentHashMap<String, DiscoveredDeviceEntity>()
        val scannedCounter = AtomicInteger(0)
        val semaphore = Semaphore(40)

        try {
            // Read ARP cache best-effort (works on Android <10; returns empty gracefully on API 29+)
            val arpCache = readArpCacheSafe()

            coroutineScope {
                targets.map { ip ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val isLocal = ip == snapshot.localIp
                            val isGateway = ip == snapshot.gatewayIp
                            val probeResult = if (isLocal) {
                                HostProbeResult(reachable = true, latencyMs = 0L, respondedPort = null, source = "Local Interface")
                            } else {
                                probeHost(ip, probeTimeoutMs)
                            }

                            val doneCount = scannedCounter.incrementAndGet()
                            if (probeResult.reachable || isGateway || isLocal) {
                                val mac = arpCache[ip] ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    "Restricted (Android ${Build.VERSION.RELEASE})"
                                } else {
                                    "Unavailable"
                                }
                                val hostname = resolveHostname(ip, mdnsHostnames[ip], isLocal, isGateway)
                                val ouiVendor = if (mac.contains(":")) OuiVendorLookup.lookupVendor(mac) else null
                                val vendor = ouiVendor
                                    ?: OuiVendorLookup.inferVendorFromHostname(hostname)
                                    ?: if (isGateway) "Gateway Router" else "Unidentified Vendor"
                                val openHintPorts = listOfNotNull(probeResult.respondedPort)
                                val deviceType = OuiVendorLookup.inferDeviceType(
                                    hostname = hostname,
                                    manufacturer = vendor,
                                    openPorts = openHintPorts,
                                    isGateway = isGateway,
                                    isLocalDevice = isLocal
                                )
                                val mdnsHints = mdnsMap[ip]?.distinct()?.joinToString("; ").orEmpty()
                                val source = buildString {
                                    append(probeResult.source)
                                    if (mdnsHints.isNotBlank()) append(" + mDNS")
                                }

                                val entity = DiscoveredDeviceEntity(
                                    scanId = scanId,
                                    ipAddress = ip,
                                    hostname = hostname,
                                    macAddress = mac,
                                    manufacturer = vendor,
                                    deviceType = deviceType,
                                    isOnline = probeResult.reachable || isLocal,
                                    isGateway = isGateway,
                                    isLocalDevice = isLocal,
                                    latencyMs = probeResult.latencyMs,
                                    riskLevel = "LOW",
                                    riskScore = 0,
                                    discoverySource = source,
                                    openPortsSummary = probeResult.respondedPort?.let { "$it/TCP" } ?: "",
                                    lastSeenTimestamp = System.currentTimeMillis()
                                )
                                discovered[ip] = entity
                            }
                            if (doneCount % 8 == 0 || doneCount == total) {
                                trySend(
                                    DiscoveryProgress.Scanning(
                                        scannedCount = doneCount,
                                        totalCount = total,
                                        foundCount = discovered.size,
                                        currentTarget = ip
                                    )
                                )
                            }
                        }
                    }
                }.awaitAll()
            }

            // Give mDNS a short grace period to enrich hostnames if scan finished super fast
            delay(350)

            // Re-read ARP table after probes in case kernel populated entries (pre-Android 10)
            val postArp = readArpCacheSafe()
            val finalDevices = discovered.values.map { dev ->
                val mdnsName = mdnsHostnames[dev.ipAddress]
                val updatedHost = if (dev.hostname == dev.ipAddress && !mdnsName.isNullOrBlank()) mdnsName else dev.hostname
                val updatedMac = postArp[dev.ipAddress] ?: dev.macAddress
                val updatedVendor = if (updatedMac.contains(":")) {
                    OuiVendorLookup.lookupVendor(updatedMac) ?: dev.manufacturer
                } else {
                    OuiVendorLookup.inferVendorFromHostname(updatedHost) ?: dev.manufacturer
                }
                dev.copy(
                    hostname = updatedHost,
                    macAddress = updatedMac,
                    manufacturer = updatedVendor
                )
            }.sortedWith(
                compareByDescending<DiscoveredDeviceEntity> { it.isGateway }
                    .thenByDescending { it.isLocalDevice }
                    .thenBy { NetworkInfoProvider.ipToInt(it.ipAddress) ?: Int.MAX_VALUE }
            )

            send(
                DiscoveryProgress.Completed(
                    devices = finalDevices,
                    durationMs = System.currentTimeMillis() - startMs
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            activeListeners.forEach { listener ->
                runCatching { nsdManager?.stopServiceDiscovery(listener) }
            }
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
    }

    private data class HostProbeResult(
        val reachable: Boolean,
        val latencyMs: Long,
        val respondedPort: Int?,
        val source: String
    )

    private fun probeHost(ip: String, timeoutMs: Int): HostProbeResult {
        val start = System.currentTimeMillis()
        val reachable = runCatching {
            InetAddress.getByName(ip).isReachable(timeoutMs)
        }.getOrDefault(false)
        if (reachable) {
            return HostProbeResult(
                reachable = true,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                respondedPort = null,
                source = "ICMP/Echo"
            )
        }

        // TCP fallback probe for devices blocking ICMP echo
        for (port in quickProbePorts) {
            val portStart = System.currentTimeMillis()
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(ip, port), (timeoutMs / 2).coerceAtLeast(140))
                socket.close()
                return HostProbeResult(
                    reachable = true,
                    latencyMs = (System.currentTimeMillis() - portStart).coerceAtLeast(1L),
                    respondedPort = port,
                    source = "TCP/$port"
                )
            } catch (e: java.net.ConnectException) {
                // Connection refused (TCP RST) proves host is alive on the LAN!
                runCatching { socket.close() }
                return HostProbeResult(
                    reachable = true,
                    latencyMs = (System.currentTimeMillis() - portStart).coerceAtLeast(1L),
                    respondedPort = null,
                    source = "TCP RST"
                )
            } catch (_: Exception) {
                runCatching { socket.close() }
            }
        }
        return HostProbeResult(reachable = false, latencyMs = -1L, respondedPort = null, source = "No Response")
    }

    private suspend fun resolveHostname(
        ip: String,
        mdnsName: String?,
        isLocal: Boolean,
        isGateway: Boolean
    ): String = withContext(Dispatchers.IO) {
        if (!mdnsName.isNullOrBlank()) return@withContext mdnsName
        val reverse = runCatching {
            val addr = InetAddress.getByName(ip)
            val canonical = addr.canonicalHostName
            if (canonical != ip && canonical.isNotBlank()) canonical else null
        }.getOrNull()
        reverse ?: when {
            isLocal -> Build.MODEL ?: "Local Android"
            isGateway -> "Gateway ($ip)"
            else -> ip
        }
    }

    private fun readArpCacheSafe(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            val arpFile = File("/proc/net/arp")
            if (!arpFile.exists() || !arpFile.canRead()) return map
            arpFile.useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = cols[3].uppercase()
                        if (mac != "00:00:00:00:00:00" && mac.contains(":")) {
                            map[ip] = mac
                        }
                    }
                }
            }
        }
        return map
    }
}
