package com.example.network

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.example.NetPulseApplication
import com.example.data.local.AlertEventEntity
import com.example.data.local.DnsLogEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import kotlin.math.ln

class NetPulseVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var readerJob: Job? = null

    private val recentDomainTimestamps = ArrayDeque<Long>(64)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        if (vpnInterface != null) return

        val app = application as? NetPulseApplication ?: return
        val snapshot = NetworkInfoProvider(this).getSnapshot()
        val upstreamDns = snapshot.dnsServers.firstOrNull { it != VIRTUAL_DNS_IP } ?: "1.1.1.1"

        val builder = Builder()
            .setSession("NetPulse DNS Inspector")
            .setMtu(1500)
            .addAddress(VIRTUAL_VPN_IP, 32)
            .addDnsServer(VIRTUAL_DNS_IP)
            // Route ONLY the virtual DNS server into the TUN so all regular HTTPS/TCP traffic
            // continues at native speed without needing a full userspace TCP stack.
            .addRoute(VIRTUAL_DNS_IP, 32)

        runCatching { builder.addDisallowedApplication(packageName) }

        vpnInterface = runCatching { builder.establish() }.getOrNull()
        if (vpnInterface == null) {
            _isRunning.value = false
            stopSelf()
            return
        }

        _isRunning.value = true
        val fd = vpnInterface!!.fileDescriptor
        readerJob = serviceScope.launch {
            val input = FileInputStream(fd)
            val output = FileOutputStream(fd)
            val buffer = ByteArray(32767)

            while (isActive && vpnInterface != null) {
                val length = runCatching { input.read(buffer) }.getOrElse { -1 }
                if (length <= 0) continue

                val packet = buffer.copyOf(length)
                handleIpPacket(packet, output, upstreamDns, app)
            }
        }
    }

    private fun handleIpPacket(
        packet: ByteArray,
        output: FileOutputStream,
        upstreamDns: String,
        app: NetPulseApplication
    ) {
        if (packet.size < 28) return
        val version = (packet[0].toInt() ushr 4) and 0xF
        if (version != 4) return

        val ihl = (packet[0].toInt() and 0xF) * 4
        if (ihl < 20 || packet.size < ihl + 8) return

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return // UDP only

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val udpPayloadOffset = ihl + 8
        val dnsQuery = packet.copyOfRange(udpPayloadOffset, packet.size)
        if (dnsQuery.size < 12) return

        val parsedQuery = parseDnsQuestion(dnsQuery)

        // Forward DNS query over a protected UDP socket so it bypasses the TUN
        serviceScope.launch {
            val t0 = System.currentTimeMillis()
            val responseBytes = forwardDnsQuery(dnsQuery, upstreamDns)
            val rtt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)

            if (responseBytes != null) {
                val replyPacket = buildIpv4UdpReply(
                    srcIp = dstIp,
                    dstIp = srcIp,
                    srcPort = dstPort,
                    dstPort = srcPort,
                    payload = responseBytes
                )
                synchronized(output) {
                    runCatching { output.write(replyPacket) }
                }
            }

            if (parsedQuery != null) {
                val rcode = if (responseBytes != null && responseBytes.size >= 4) {
                    decodeRcode(responseBytes[3].toInt() and 0x0F)
                } else {
                    "TIMEOUT"
                }
                val (suspicious, reason) = evaluateDnsPattern(parsedQuery.domain, rcode)
                app.repository.recordDnsLog(
                    DnsLogEntity(
                        timestamp = System.currentTimeMillis(),
                        domain = parsedQuery.domain,
                        queryType = parsedQuery.qType,
                        upstreamServer = upstreamDns,
                        responseCode = rcode,
                        latencyMs = rtt,
                        isSuspicious = suspicious,
                        reason = reason
                    )
                )
                if (suspicious) {
                    app.repository.addAlert(
                        AlertEventEntity(
                            timestamp = System.currentTimeMillis(),
                            type = "SUSPICIOUS_DNS",
                            severity = "MEDIUM",
                            title = "Unusual DNS Pattern Observed",
                            message = "${parsedQuery.domain}: $reason",
                            deviceIp = null
                        )
                    )
                }
            }
        }
    }

    private fun forwardDnsQuery(query: ByteArray, upstreamDns: String): ByteArray? {
        val socket = DatagramSocket()
        return try {
            if (!protect(socket)) return null
            socket.soTimeout = 2500
            val address = InetAddress.getByName(upstreamDns)
            socket.send(DatagramPacket(query, query.size, address, 53))
            val respBuf = ByteArray(4096)
            val respPacket = DatagramPacket(respBuf, respBuf.size)
            socket.receive(respPacket)
            respBuf.copyOf(respPacket.length)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { socket.close() }
        }
    }

    private data class DnsQuestion(val domain: String, val qType: String)

    private fun parseDnsQuestion(dns: ByteArray): DnsQuestion? {
        return runCatching {
            var idx = 12
            val labels = mutableListOf<String>()
            while (idx < dns.size) {
                val len = dns[idx].toInt() and 0xFF
                idx++
                if (len == 0) break
                if (len and 0xC0 == 0xC0 || idx + len > dns.size) return null
                labels.add(String(dns, idx, len, Charsets.US_ASCII))
                idx += len
            }
            if (labels.isEmpty() || idx + 4 > dns.size) return null
            val qTypeInt = ((dns[idx].toInt() and 0xFF) shl 8) or (dns[idx + 1].toInt() and 0xFF)
            val qType = when (qTypeInt) {
                1 -> "A"
                28 -> "AAAA"
                5 -> "CNAME"
                12 -> "PTR"
                15 -> "MX"
                16 -> "TXT"
                33 -> "SRV"
                65 -> "HTTPS"
                else -> "TYPE-$qTypeInt"
            }
            DnsQuestion(labels.joinToString("."), qType)
        }.getOrNull()
    }

    private fun decodeRcode(code: Int): String = when (code) {
        0 -> "NOERROR"
        1 -> "FORMERR"
        2 -> "SERVFAIL"
        3 -> "NXDOMAIN"
        5 -> "REFUSED"
        else -> "RCODE-$code"
    }

    private fun evaluateDnsPattern(domain: String, rcode: String): Pair<Boolean, String> {
        val now = System.currentTimeMillis()
        synchronized(recentDomainTimestamps) {
            recentDomainTimestamps.addLast(now)
            while (recentDomainTimestamps.size > 50) recentDomainTimestamps.removeFirst()
        }
        val lower = domain.lowercase()
        val firstLabel = lower.substringBefore(".")
        val entropy = shannonEntropy(firstLabel)

        return when {
            firstLabel.length >= 42 -> true to "Long DNS subdomain label (${firstLabel.length} chars) — possible tunneling/CDN token"
            entropy >= 4.1 && firstLabel.length >= 16 -> true to "High-entropy label (${String.format("%.2f", entropy)} bits) — unusual hostname pattern"
            lower.endsWith(".onion") || lower.endsWith(".bit") -> true to "Non-standard / anonymized resolution TLD queried"
            rcode == "NXDOMAIN" && firstLabel.length >= 14 && entropy >= 3.6 -> true to "NXDOMAIN on high-entropy domain"
            else -> false to "Standard DNS lookup"
        }
    }

    private fun shannonEntropy(input: String): Double {
        if (input.isEmpty()) return 0.0
        val counts = mutableMapOf<Char, Int>()
        for (c in input) counts[c] = (counts[c] ?: 0) + 1
        var entropy = 0.0
        val len = input.length.toDouble()
        for (count in counts.values) {
            val p = count / len
            entropy -= p * (ln(p) / ln(2.0))
        }
        return entropy
    }

    private fun buildIpv4UdpReply(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val buf = ByteBuffer.allocate(totalLen)

        // IPv4 Header
        buf.put(0x45.toByte()) // Version 4, IHL 5
        buf.put(0x00.toByte())
        buf.putShort(totalLen.toShort())
        buf.putShort(0x0001.toShort())
        buf.putShort(0x4000.toShort()) // Don't fragment
        buf.put(64.toByte()) // TTL
        buf.put(17.toByte()) // UDP
        buf.putShort(0.toShort()) // Checksum placeholder
        buf.put(srcIp)
        buf.put(dstIp)

        // UDP Header
        val udpLen = 8 + payload.size
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort(udpLen.toShort())
        buf.putShort(0.toShort()) // UDP checksum 0 allowed for IPv4, computed below for strictness
        buf.put(payload)

        val bytes = buf.array()
        // IPv4 header checksum
        val ipChecksum = computeChecksum(bytes, 0, 20)
        bytes[10] = (ipChecksum ushr 8).toByte()
        bytes[11] = (ipChecksum and 0xFF).toByte()
        return bytes
    }

    private fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length - 1) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (length % 2 == 1) {
            sum += (data[offset + length - 1].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun stopVpn() {
        readerJob?.cancel()
        readerJob = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        _isRunning.value = false
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.network.STOP_VPN"
        private const val VIRTUAL_VPN_IP = "10.10.0.1"
        private const val VIRTUAL_DNS_IP = "10.10.0.2"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}
