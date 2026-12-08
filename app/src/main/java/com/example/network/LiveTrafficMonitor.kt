package com.example.network

import android.net.TrafficStats
import com.example.data.local.TrafficSampleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

class LiveTrafficMonitor {
    private var lastRxBytes: Long = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
    private var lastTxBytes: Long = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
    private var lastSampleTimeMs: Long = System.currentTimeMillis()

    private val recentProbeHistory = ArrayDeque<Boolean>(20)

    data class SocketSnapshot(
        val tcpCount: Int,
        val udpCount: Int,
        val procReadable: Boolean
    )

    suspend fun captureSample(
        gatewayIp: String,
        recentDnsCount: Int
    ): Pair<TrafficSampleEntity, Boolean> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val currentRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        val currentTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        val elapsedSec = ((now - lastSampleTimeMs).coerceAtLeast(250L)) / 1000.0

        val rxDelta = (currentRx - lastRxBytes).coerceAtLeast(0L)
        val txDelta = (currentTx - lastTxBytes).coerceAtLeast(0L)

        val rxPerSec = (rxDelta / elapsedSec).toLong()
        val txPerSec = (txDelta / elapsedSec).toLong()

        lastRxBytes = currentRx
        lastTxBytes = currentTx
        lastSampleTimeMs = now

        val latencyMs = measureGatewayLatency(gatewayIp)
        val succeeded = latencyMs >= 0L
        if (recentProbeHistory.size >= 20) recentProbeHistory.removeFirst()
        recentProbeHistory.addLast(succeeded)

        val failedCount = recentProbeHistory.count { !it }
        val lossPct = if (recentProbeHistory.isEmpty()) 0f else (failedCount * 100f) / recentProbeHistory.size

        val sockets = readSocketCountsSafe()

        val sample = TrafficSampleEntity(
            timestamp = now,
            rxBytesPerSec = rxPerSec,
            txBytesPerSec = txPerSec,
            gatewayLatencyMs = latencyMs.coerceAtLeast(0L),
            packetLossPercent = lossPct,
            tcpCount = sockets.tcpCount,
            udpCount = sockets.udpCount,
            dnsQueryCount = recentDnsCount
        )
        sample to sockets.procReadable
    }

    private fun measureGatewayLatency(gatewayIp: String): Long {
        if (gatewayIp.isBlank() || gatewayIp == "-") return -1L
        val start = System.currentTimeMillis()
        val icmpOk = runCatching {
            InetAddress.getByName(gatewayIp).isReachable(900)
        }.getOrDefault(false)
        if (icmpOk) {
            return (System.currentTimeMillis() - start).coerceAtLeast(1L)
        }
        // Fallback TCP RTT probe to standard router ports (53/80/443)
        for (port in listOf(53, 80, 443)) {
            val t0 = System.currentTimeMillis()
            val sock = Socket()
            try {
                sock.connect(InetSocketAddress(gatewayIp, port), 700)
                sock.close()
                return (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            } catch (_: java.net.ConnectException) {
                runCatching { sock.close() }
                return (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            } catch (_: Exception) {
                runCatching { sock.close() }
            }
        }
        return -1L
    }

    private fun readSocketCountsSafe(): SocketSnapshot {
        var tcp = 0
        var udp = 0
        var readable = false
        runCatching {
            val tcpFile = File("/proc/net/tcp")
            if (tcpFile.exists() && tcpFile.canRead()) {
                readable = true
                tcp = (tcpFile.readLines().size - 1).coerceAtLeast(0)
            }
            val tcp6File = File("/proc/net/tcp6")
            if (tcp6File.exists() && tcp6File.canRead()) {
                readable = true
                tcp += (tcp6File.readLines().size - 1).coerceAtLeast(0)
            }
            val udpFile = File("/proc/net/udp")
            if (udpFile.exists() && udpFile.canRead()) {
                readable = true
                udp = (udpFile.readLines().size - 1).coerceAtLeast(0)
            }
        }
        return SocketSnapshot(tcpCount = tcp, udpCount = udp, procReadable = readable)
    }
}
