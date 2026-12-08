package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.DiscoveredDeviceEntity
import com.example.data.local.DnsLogEntity
import com.example.data.local.PortScanResultEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.local.SecurityFindingEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun exportCsvToCache(
        context: Context,
        session: ScanSessionEntity?,
        devices: List<DiscoveredDeviceEntity>,
        ports: List<PortScanResultEntity>,
        findings: List<SecurityFindingEntity>,
        dnsLogs: List<DnsLogEntity>
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "netpulse_report_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()

        sb.appendLine("# NetPulse Network Security & Diagnostic Report")
        sb.appendLine("# Generated: ${dateFmt.format(Date())}")
        if (session != null) {
            sb.appendLine("# Network: ${csvEscape(session.networkName)}, Gateway: ${session.gatewayIp}, Subnet: ${session.subnetCidr}, Local IP: ${session.localIp}")
        }
        sb.appendLine()
        sb.appendLine("SECTION,IP_ADDRESS,HOSTNAME,MAC_OR_PORT,VENDOR_OR_SERVICE,STATUS_OR_SEVERITY,RISK_OR_BANNER,DETAILS")

        for (d in devices) {
            sb.appendLine(
                listOf(
                    "DEVICE",
                    d.ipAddress,
                    csvEscape(d.hostname),
                    csvEscape(d.macAddress),
                    csvEscape(d.manufacturer),
                    if (d.isOnline) "ONLINE" else "OFFLINE",
                    "${d.riskLevel} (${d.riskScore})",
                    csvEscape("${d.deviceType} | RTT ${d.latencyMs}ms | ${d.discoverySource}")
                ).joinToString(",")
            )
        }

        for (p in ports.filter { it.status == "OPEN" }) {
            sb.appendLine(
                listOf(
                    "OPEN_PORT",
                    p.deviceIp,
                    "",
                    "${p.port}/${p.protocol}",
                    csvEscape(p.serviceName),
                    p.status,
                    csvEscape(p.banner),
                    p.riskLevel
                ).joinToString(",")
            )
        }

        for (f in findings) {
            sb.appendLine(
                listOf(
                    "FINDING",
                    f.deviceIp,
                    csvEscape(f.title),
                    f.port.toString(),
                    csvEscape(f.cveReference),
                    f.severity,
                    csvEscape(f.description),
                    csvEscape(f.recommendation)
                ).joinToString(",")
            )
        }

        for (dns in dnsLogs.take(100)) {
            sb.appendLine(
                listOf(
                    "DNS_LOG",
                    dns.upstreamServer,
                    csvEscape(dns.domain),
                    dns.queryType,
                    dns.responseCode,
                    if (dns.isSuspicious) "SUSPICIOUS" else "NORMAL",
                    "${dns.latencyMs}ms",
                    csvEscape(dns.reason)
                ).joinToString(",")
            )
        }

        file.writeText(sb.toString())
        return file
    }

    fun exportPdfToCache(
        context: Context,
        session: ScanSessionEntity?,
        devices: List<DiscoveredDeviceEntity>,
        ports: List<PortScanResultEntity>,
        findings: List<SecurityFindingEntity>
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "netpulse_audit_${System.currentTimeMillis()}.pdf")

        val nativeSucceeded = runCatching {
            val doc = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val titlePaint = Paint().apply {
                color = Color.rgb(0, 150, 100)
                textSize = 18f
                isFakeBoldText = true
            }
            val headerPaint = Paint().apply {
                color = Color.rgb(20, 30, 48)
                textSize = 13f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(40, 48, 60)
                textSize = 10f
            }
            val mutedPaint = Paint().apply {
                color = Color.rgb(100, 115, 135)
                textSize = 9f
            }

            var y = 44f

            fun nextPageIfNeeded(requiredSpace: Float) {
                if (y + requiredSpace > pageHeight - 40f) {
                    doc.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    y = 44f
                }
            }

            canvas.drawText("NetPulse Rootless Network Security Report", 36f, y, titlePaint)
            y += 18f
            canvas.drawText("Generated: ${dateFmt.format(Date())} | Authorized Defensive Assessment", 36f, y, mutedPaint)
            y += 22f

            if (session != null) {
                canvas.drawText("Network Summary", 36f, y, headerPaint)
                y += 16f
                canvas.drawText("Network: ${session.networkName}  |  Interface: ${session.interfaceName}", 36f, y, bodyPaint)
                y += 14f
                canvas.drawText("Subnet: ${session.subnetCidr}  |  Gateway: ${session.gatewayIp}  |  Local IP: ${session.localIp}", 36f, y, bodyPaint)
                y += 14f
                canvas.drawText("Devices: ${devices.size}  |  Open Ports: ${ports.count { it.status == "OPEN" }}  |  Findings: ${findings.size}", 36f, y, bodyPaint)
                y += 22f
            }

            canvas.drawText("Discovered Devices (${devices.size})", 36f, y, headerPaint)
            y += 16f
            for (d in devices) {
                nextPageIfNeeded(32f)
                val status = if (d.isOnline) "ONLINE" else "OFFLINE"
                canvas.drawText(
                    "${d.ipAddress}  •  ${d.hostname.take(28)}  •  $status  •  Risk: ${d.riskLevel} (${d.riskScore})",
                    36f, y, bodyPaint
                )
                y += 13f
                canvas.drawText(
                    "   Type: ${d.deviceType} | Vendor: ${d.manufacturer.take(30)} | MAC: ${d.macAddress.take(24)}",
                    36f, y, mutedPaint
                )
                y += 15f
            }

            y += 10f
            nextPageIfNeeded(36f)
            canvas.drawText("Open Ports & Services (${ports.count { it.status == "OPEN" }})", 36f, y, headerPaint)
            y += 16f
            for (p in ports.filter { it.status == "OPEN" }) {
                nextPageIfNeeded(24f)
                canvas.drawText(
                    "${p.deviceIp}:${p.port}/${p.protocol}  (${p.serviceName})  Risk: ${p.riskLevel}",
                    36f, y, bodyPaint
                )
                y += 13f
                if (p.banner.isNotBlank()) {
                    canvas.drawText("   Banner: ${p.banner.take(80)}", 36f, y, mutedPaint)
                    y += 13f
                }
            }

            y += 10f
            nextPageIfNeeded(36f)
            canvas.drawText("Security Findings & Advisories (${findings.size})", 36f, y, headerPaint)
            y += 16f
            for (f in findings) {
                nextPageIfNeeded(44f)
                canvas.drawText(
                    "[${f.severity}] ${f.deviceIp}:${f.port} — ${f.title}",
                    36f, y, bodyPaint
                )
                y += 13f
                canvas.drawText("   Ref: ${f.cveReference}", 36f, y, mutedPaint)
                y += 12f
                canvas.drawText("   Fix: ${f.recommendation.take(88)}", 36f, y, mutedPaint)
                y += 16f
            }

            doc.finishPage(page)
            FileOutputStream(file).use { out -> doc.writeTo(out) }
            doc.close()
        }.isSuccess

        if (!nativeSucceeded || !file.exists() || file.length() == 0L) {
            writeFallbackPdf(file, session, devices, ports, findings)
        }
        return file
    }

    private fun writeFallbackPdf(
        file: File,
        session: ScanSessionEntity?,
        devices: List<DiscoveredDeviceEntity>,
        ports: List<PortScanResultEntity>,
        findings: List<SecurityFindingEntity>
    ) {
        val lines = mutableListOf(
            "NetPulse Rootless Network Security Report",
            "Generated: ${dateFmt.format(Date())}",
            "Network: ${session?.networkName ?: "Unknown"} (${session?.subnetCidr ?: "-"})",
            "Devices: ${devices.size} | Open Ports: ${ports.count { it.status == "OPEN" }} | Findings: ${findings.size}"
        )
        devices.take(25).forEach {
            lines.add("HOST ${it.ipAddress} - ${it.hostname} [${it.riskLevel}]")
        }
        findings.take(25).forEach {
            lines.add("FINDING [${it.severity}] ${it.deviceIp}:${it.port} ${it.title}")
        }
        val textOps = buildString {
            append("BT /F1 10 Tf 40 780 Td 14 TL ")
            lines.forEach { line ->
                val clean = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                append("($clean) Tj T* ")
            }
            append("ET")
        }
        val pdf = buildString {
            append("%PDF-1.4\n")
            append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
            append("2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n")
            append("3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n")
            append("4 0 obj << /Length ${textOps.length} >> stream\n$textOps\nendstream endobj\n")
            append("5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n")
            append("xref\n0 6\n0000000000 65535 f \ntrailer << /Size 6 /Root 1 0 R >>\nstartxref\n0\n%%EOF\n")
        }
        file.writeText(pdf)
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
