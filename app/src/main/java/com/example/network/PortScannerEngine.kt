package com.example.network

import com.example.data.local.PortScanResultEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

sealed class PortScanProgress {
    data class Scanning(
        val scannedCount: Int,
        val totalCount: Int,
        val openCount: Int,
        val currentPort: Int
    ) : PortScanProgress()

    data class Completed(
        val results: List<PortScanResultEntity>,
        val durationMs: Long
    ) : PortScanProgress()
}

object PortCatalog {
    val commonPorts: List<Int> = listOf(
        21, 22, 23, 25, 53, 80, 110, 111, 135, 139, 143,
        443, 445, 515, 548, 554, 587, 631, 993, 995,
        1433, 1723, 1883, 3000, 3306, 3389, 5000, 5353,
        5432, 5900, 6379, 8000, 8008, 8080, 8443, 8883, 9000, 9100, 27017, 62078
    )

    private val serviceNames: Map<Int, String> = mapOf(
        21 to "FTP",
        22 to "SSH",
        23 to "Telnet",
        25 to "SMTP",
        53 to "DNS",
        80 to "HTTP",
        110 to "POP3",
        111 to "RPCBind",
        135 to "MSRPC",
        139 to "NetBIOS-SSN",
        143 to "IMAP",
        443 to "HTTPS",
        445 to "SMB",
        515 to "LPD/Printer",
        548 to "AFP",
        554 to "RTSP",
        587 to "SMTP-Submission",
        631 to "IPP/CUPS",
        993 to "IMAPS",
        995 to "POP3S",
        1433 to "MSSQL",
        1723 to "PPTP",
        1883 to "MQTT",
        3000 to "Web/Dev Server",
        3306 to "MySQL",
        3389 to "RDP",
        5000 to "UPnP / HTTP-Alt",
        5353 to "mDNS",
        5432 to "PostgreSQL",
        5900 to "VNC",
        6379 to "Redis",
        8000 to "HTTP-Alt",
        8008 to "HTTP-Cast",
        8080 to "HTTP-Proxy",
        8443 to "HTTPS-Alt",
        8883 to "MQTT-TLS",
        9000 to "Admin/API",
        9100 to "JetDirect Printer",
        27017 to "MongoDB",
        62078 to "Apple-Lockdownd"
    )

    fun serviceForPort(port: Int): String = serviceNames[port] ?: "TCP-$port"

    fun parsePortSpec(spec: String): List<Int> {
        val ports = LinkedHashSet<Int>()
        for (token in spec.split(",")) {
            val trimmed = token.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.contains("-")) {
                val bounds = trimmed.split("-")
                if (bounds.size == 2) {
                    val start = bounds[0].trim().toIntOrNull()
                    val end = bounds[1].trim().toIntOrNull()
                    if (start != null && end != null) {
                        val low = minOf(start, end).coerceIn(1, 65535)
                        val high = maxOf(start, end).coerceIn(1, 65535)
                        for (p in low..high) {
                            ports.add(p)
                            if (ports.size >= 4096) break
                        }
                    }
                }
            } else {
                val p = trimmed.toIntOrNull()
                if (p != null && p in 1..65535) {
                    ports.add(p)
                }
            }
            if (ports.size >= 4096) break
        }
        return ports.toList().sorted()
    }
}

class PortScannerEngine {

    fun scanPorts(
        scanId: Long,
        targetIp: String,
        ports: List<Int>,
        timeoutMs: Int = 450
    ): Flow<PortScanProgress> = channelFlow {
        val startMs = System.currentTimeMillis()
        val total = ports.size
        if (total == 0) {
            send(PortScanProgress.Completed(emptyList(), 0L))
            return@channelFlow
        }

        val results = ConcurrentLinkedQueue<PortScanResultEntity>()
        val scannedCounter = AtomicInteger(0)
        val openCounter = AtomicInteger(0)
        val semaphore = Semaphore(32)

        coroutineScope {
            ports.map { port ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val probe = scanSinglePort(targetIp, port, timeoutMs)
                        if (probe.status == "OPEN") {
                            openCounter.incrementAndGet()
                        }
                        results.add(
                            PortScanResultEntity(
                                scanId = scanId,
                                deviceIp = targetIp,
                                port = port,
                                protocol = "TCP",
                                status = probe.status,
                                serviceName = probe.serviceName,
                                banner = probe.banner,
                                riskLevel = probe.riskLevel,
                                timestamp = System.currentTimeMillis()
                            )
                        )
                        val done = scannedCounter.incrementAndGet()
                        if (done % 4 == 0 || done == total) {
                            trySend(
                                PortScanProgress.Scanning(
                                    scannedCount = done,
                                    totalCount = total,
                                    openCount = openCounter.get(),
                                    currentPort = port
                                )
                            )
                        }
                    }
                }
            }.awaitAll()
        }

        val sorted = results.toList().sortedBy { it.port }
        send(PortScanProgress.Completed(sorted, System.currentTimeMillis() - startMs))
    }

    private data class SinglePortOutcome(
        val status: String,
        val serviceName: String,
        val banner: String,
        val riskLevel: String
    )

    private fun scanSinglePort(ip: String, port: Int, timeoutMs: Int): SinglePortOutcome {
        val baseService = PortCatalog.serviceForPort(port)
        val socket = Socket()
        return try {
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            val banner = grabReadOnlyBanner(socket, ip, port)
            runCatching { socket.close() }
            val risk = SecurityAssessmentEngine.classifyPortRisk(port, banner)
            SinglePortOutcome(
                status = "OPEN",
                serviceName = baseService,
                banner = banner,
                riskLevel = risk
            )
        } catch (_: ConnectException) {
            runCatching { socket.close() }
            SinglePortOutcome(
                status = "CLOSED",
                serviceName = baseService,
                banner = "",
                riskLevel = "INFO"
            )
        } catch (_: SocketTimeoutException) {
            runCatching { socket.close() }
            SinglePortOutcome(
                status = "FILTERED",
                serviceName = baseService,
                banner = "",
                riskLevel = "INFO"
            )
        } catch (_: Exception) {
            runCatching { socket.close() }
            SinglePortOutcome(
                status = "FILTERED",
                serviceName = baseService,
                banner = "",
                riskLevel = "INFO"
            )
        }
    }

    private fun grabReadOnlyBanner(socket: Socket, ip: String, port: Int): String {
        return runCatching {
            socket.soTimeout = 450
            when (port) {
                443, 8443, 993, 995 -> {
                    val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                    val sslSocket = factory.createSocket(socket, ip, port, true) as SSLSocket
                    sslSocket.soTimeout = 500
                    sslSocket.startHandshake()
                    val session = sslSocket.session
                    val principal = session.peerPrincipal?.name?.take(80) ?: "TLS Peer"
                    val proto = session.protocol
                    runCatching { sslSocket.close() }
                    "$proto | $principal"
                }
                80, 8000, 8008, 8080, 3000, 5000, 9000 -> {
                    val out = socket.getOutputStream()
                    out.write("HEAD / HTTP/1.0\r\nHost: $ip\r\nUser-Agent: NetPulse-Audit/1.0\r\n\r\n".toByteArray())
                    out.flush()
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val lines = mutableListOf<String>()
                    repeat(6) {
                        val line = reader.readLine() ?: return@repeat
                        if (line.isBlank()) return@repeat
                        if (line.startsWith("HTTP/") || line.startsWith("Server:", ignoreCase = true)) {
                            lines.add(line.trim())
                        }
                    }
                    lines.joinToString(" | ").take(140)
                }
                21, 22, 23, 25, 110, 143, 554, 3306, 6379 -> {
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val firstLine = reader.readLine()?.trim().orEmpty()
                    firstLine.replace(Regex("[^\\x20-\\x7E]"), "").take(120)
                }
                else -> ""
            }
        }.getOrDefault("")
    }
}
