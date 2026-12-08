package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class TlsAuditReport(
    val host: String,
    val port: Int,
    val reachable: Boolean,
    val protocol: String,
    val cipherSuite: String,
    val subject: String,
    val issuer: String,
    val isSelfSigned: Boolean,
    val isExpired: Boolean,
    val daysUntilExpiry: Long,
    val sha256Fingerprint: String,
    val riskLevel: String,
    val summary: String,
    val recommendation: String,
    val error: String? = null
)

object TlsAuditor {

    suspend fun auditEndpoint(host: String, port: Int = 443, timeoutMs: Int = 2500): TlsAuditReport =
        withContext(Dispatchers.IO) {
            runCatching {
                var capturedCerts: Array<X509Certificate>? = null
                val trustAllForInspection = arrayOf<TrustManager>(
                    object : X509TrustManager {
                        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                            capturedCerts = chain
                        }
                        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                    }
                )
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, trustAllForInspection, null)

                val socket = sslContext.socketFactory.createSocket() as SSLSocket
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                socket.soTimeout = timeoutMs
                socket.startHandshake()

                val session = socket.session
                val protocol = session.protocol ?: "Unknown"
                val cipher = session.cipherSuite ?: "Unknown"
                val cert = capturedCerts?.firstOrNull()
                    ?: (session.peerCertificates.firstOrNull() as? X509Certificate)
                runCatching { socket.close() }

                evaluateCertificate(host, port, protocol, cipher, cert)
            }.getOrElse { ex ->
                TlsAuditReport(
                    host = host,
                    port = port,
                    reachable = false,
                    protocol = "-",
                    cipherSuite = "-",
                    subject = "-",
                    issuer = "-",
                    isSelfSigned = false,
                    isExpired = false,
                    daysUntilExpiry = 0L,
                    sha256Fingerprint = "-",
                    riskLevel = "INFO",
                    summary = "TLS handshake unavailable on $host:$port (${ex.javaClass.simpleName}).",
                    recommendation = "Confirm port $port serves TLS/HTTPS before auditing.",
                    error = ex.message
                )
            }
        }

    fun evaluateCertificate(
        host: String,
        port: Int,
        protocol: String,
        cipher: String,
        cert: X509Certificate?
    ): TlsAuditReport {
        val subject = cert?.subjectX500Principal?.name ?: "Unknown"
        val issuer = cert?.issuerX500Principal?.name ?: "Unknown"
        val isSelfSigned = cert != null && subject == issuer
        val now = Date()
        val isExpired = cert != null && (now.after(cert.notAfter) || now.before(cert.notBefore))
        val daysLeft = if (cert != null) {
            TimeUnit.MILLISECONDS.toDays(cert.notAfter.time - now.time)
        } else 0L

        val fingerprint = if (cert != null) {
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            digest.joinToString(":") { "%02X".format(it) }.take(47)
        } else "-"

        val deprecatedProto = protocol.equals("TLSv1", true) ||
            protocol.equals("TLSv1.1", true) ||
            protocol.equals("SSLv3", true)
        val weakCipher = cipher.contains("RC4", true) ||
            cipher.contains("3DES", true) ||
            cipher.contains("NULL", true) ||
            cipher.contains("EXPORT", true)

        val risk = when {
            isExpired || weakCipher -> "HIGH"
            deprecatedProto || isSelfSigned -> "MEDIUM"
            else -> "LOW"
        }

        val summary = buildString {
            append("$protocol • $cipher")
            if (isExpired) append(" • Certificate EXPIRED")
            else if (isSelfSigned) append(" • Self-signed certificate")
            if (deprecatedProto) append(" • Deprecated TLS version")
        }

        val recommendation = when {
            isExpired -> "Renew the X.509 certificate immediately; expired certificates weaken trust validation."
            deprecatedProto || weakCipher -> "Disable TLS 1.0/1.1 and legacy ciphers; enforce TLS 1.2/1.3 with AEAD cipher suites."
            isSelfSigned -> "Verify the SHA-256 fingerprint out-of-band or provision a trusted internal/ACME CA certificate."
            else -> "TLS configuration appears modern ($protocol). Pin or monitor the SHA-256 fingerprint for unexpected changes."
        }

        return TlsAuditReport(
            host = host,
            port = port,
            reachable = true,
            protocol = protocol,
            cipherSuite = cipher,
            subject = subject,
            issuer = issuer,
            isSelfSigned = isSelfSigned,
            isExpired = isExpired,
            daysUntilExpiry = daysLeft,
            sha256Fingerprint = fingerprint,
            riskLevel = risk,
            summary = summary,
            recommendation = recommendation
        )
    }
}
