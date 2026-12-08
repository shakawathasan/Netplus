package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DiscoveredDeviceEntity
import com.example.data.local.NetPulseDatabase
import com.example.data.local.PortScanResultEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.repository.NetPulseRepository
import com.example.export.ReportExporter
import com.example.network.GatewayIntegrityChecker
import com.example.network.LocalNetworkSnapshot
import com.example.network.NetworkInfoProvider
import com.example.network.OuiVendorLookup
import com.example.network.PortCatalog
import com.example.network.SecurityAssessmentEngine
import com.example.network.TlsAuditor
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: NetPulseDatabase
    private lateinit var repo: NetPulseRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NetPulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = NetPulseRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches NetPulse`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("NetPulse", appName)
    }

    @Test
    fun `subnet enumeration and port spec parsing behave accurately`() {
        val hosts = NetworkInfoProvider.enumerateSubnetHosts("192.168.1.42", 24, "192.168.1.1")
        assertTrue(hosts.contains("192.168.1.1"))
        assertTrue(hosts.contains("192.168.1.42"))
        assertEquals(254, hosts.size)

        val ports = PortCatalog.parsePortSpec("22, 80, 443, 8080-8082")
        assertEquals(listOf(22, 80, 443, 8080, 8081, 8082), ports)
    }

    @Test
    fun `oui lookup and security assessment generate accurate advisories`() {
        assertEquals("Raspberry Pi Foundation", OuiVendorLookup.lookupVendor("B8:27:EB:11:22:33"))

        val openPorts = listOf(
            PortScanResultEntity(0, 1L, "192.168.1.10", 23, "TCP", "OPEN", "Telnet", "Welcome", "CRITICAL", 1000L),
            PortScanResultEntity(0, 1L, "192.168.1.10", 80, "TCP", "OPEN", "HTTP", "Server: Boa/0.94", "MEDIUM", 1000L)
        )
        val assessment = SecurityAssessmentEngine.assessDevice(1L, "192.168.1.10", openPorts)
        assertEquals("CRITICAL", assessment.riskLevel)
        assertEquals(2, assessment.findings.size)
        assertTrue(assessment.findings.any { it.cveReference.contains("CWE-319") })
    }

    @Test
    fun `scan comparison detects new devices and exposed ports`() = runTest {
        val s1 = repo.createScanSession(
            ScanSessionEntity(
                timestamp = 1000L,
                networkName = "LabWiFi",
                interfaceName = "wlan0",
                localIp = "192.168.1.20",
                gatewayIp = "192.168.1.1",
                subnetCidr = "192.168.1.0/24",
                dnsServers = "192.168.1.1",
                deviceCount = 1,
                openPortCount = 0,
                highRiskCount = 0,
                durationMs = 500L
            )
        )
        repo.saveDevices(
            listOf(
                DiscoveredDeviceEntity(
                    scanId = s1,
                    ipAddress = "192.168.1.1",
                    hostname = "router.local",
                    macAddress = "Restricted",
                    manufacturer = "Gateway Router",
                    deviceType = "Router / Gateway",
                    isOnline = true,
                    isGateway = true,
                    isLocalDevice = false,
                    latencyMs = 3L,
                    riskLevel = "LOW",
                    riskScore = 0,
                    discoverySource = "ICMP/Echo",
                    openPortsSummary = "",
                    lastSeenTimestamp = 1000L
                )
            )
        )

        val s2 = repo.createScanSession(
            ScanSessionEntity(
                timestamp = 2000L,
                networkName = "LabWiFi",
                interfaceName = "wlan0",
                localIp = "192.168.1.20",
                gatewayIp = "192.168.1.1",
                subnetCidr = "192.168.1.0/24",
                dnsServers = "192.168.1.1",
                deviceCount = 2,
                openPortCount = 1,
                highRiskCount = 1,
                durationMs = 550L
            )
        )
        repo.saveDevices(
            listOf(
                DiscoveredDeviceEntity(
                    scanId = s2,
                    ipAddress = "192.168.1.1",
                    hostname = "router.local",
                    macAddress = "Restricted",
                    manufacturer = "Gateway Router",
                    deviceType = "Router / Gateway",
                    isOnline = true,
                    isGateway = true,
                    isLocalDevice = false,
                    latencyMs = 3L,
                    riskLevel = "LOW",
                    riskScore = 0,
                    discoverySource = "ICMP/Echo",
                    openPortsSummary = "",
                    lastSeenTimestamp = 2000L
                ),
                DiscoveredDeviceEntity(
                    scanId = s2,
                    ipAddress = "192.168.1.55",
                    hostname = "nas-box",
                    macAddress = "00:11:32:AA:BB:CC",
                    manufacturer = "Synology Incorporated",
                    deviceType = "NAS / File Server",
                    isOnline = true,
                    isGateway = false,
                    isLocalDevice = false,
                    latencyMs = 5L,
                    riskLevel = "CRITICAL",
                    riskScore = 35,
                    discoverySource = "TCP/445",
                    openPortsSummary = "445/SMB",
                    lastSeenTimestamp = 2000L
                )
            )
        )
        repo.replaceDevicePortAndFindings(
            scanId = s2,
            deviceIp = "192.168.1.55",
            ports = listOf(PortScanResultEntity(0, s2, "192.168.1.55", 445, "TCP", "OPEN", "SMB", "", "CRITICAL", 2000L)),
            findings = emptyList(),
            riskLevel = "CRITICAL",
            riskScore = 35
        )

        val diff = repo.compareScans(s1, s2)
        assertNotNull(diff)
        assertEquals(1, diff!!.newlyDiscoveredDevices.size)
        assertEquals("192.168.1.55", diff.newlyDiscoveredDevices.first().ipAddress)
        assertEquals(1, diff.newlyExposedPorts.size)
        assertEquals(445, diff.newlyExposedPorts.first().port)
    }

    @Test
    fun `csv and pdf exporters write valid non-empty files`() {
        val session = ScanSessionEntity(
            id = 1L,
            timestamp = 1000L,
            networkName = "TestNet",
            interfaceName = "wlan0",
            localIp = "192.168.1.20",
            gatewayIp = "192.168.1.1",
            subnetCidr = "192.168.1.0/24",
            dnsServers = "192.168.1.1",
            deviceCount = 1,
            openPortCount = 1,
            highRiskCount = 0,
            durationMs = 300L
        )
        val devices = listOf(
            DiscoveredDeviceEntity(
                id = 1L,
                scanId = 1L,
                ipAddress = "192.168.1.1",
                hostname = "gateway",
                macAddress = "Restricted",
                manufacturer = "Gateway Router",
                deviceType = "Router / Gateway",
                isOnline = true,
                isGateway = true,
                isLocalDevice = false,
                latencyMs = 2L,
                riskLevel = "LOW",
                riskScore = 0,
                discoverySource = "ICMP/Echo",
                openPortsSummary = "80/HTTP",
                lastSeenTimestamp = 1000L
            )
        )
        val ports = listOf(
            PortScanResultEntity(1L, 1L, "192.168.1.1", 80, "TCP", "OPEN", "HTTP", "Server: nginx", "MEDIUM", 1000L)
        )

        val csv = ReportExporter.exportCsvToCache(context, session, devices, ports, emptyList(), emptyList())
        assertTrue(csv.exists() && csv.length() > 50)

        val pdf = ReportExporter.exportPdfToCache(context, session, devices, ports, emptyList())
        assertTrue(pdf.exists() && pdf.length() > 100)
    }

    @Test
    fun `tls auditor and gateway integrity checker flag weak protocols and drift`() = runTest {
        val tlsReport = TlsAuditor.evaluateCertificate(
            host = "192.168.1.1",
            port = 443,
            protocol = "TLSv1.0",
            cipher = "TLS_RSA_WITH_RC4_128_SHA",
            cert = null
        )
        assertEquals("HIGH", tlsReport.riskLevel)
        assertTrue(tlsReport.summary.contains("TLSv1.0"))

        val snap = LocalNetworkSnapshot(
            isConnected = true,
            transportType = "Wi-Fi",
            networkName = "LabWiFi",
            interfaceName = "wlan0",
            localIp = "192.168.1.25",
            prefixLength = 24,
            subnetCidr = "192.168.1.0/24",
            gatewayIp = "192.168.1.254",
            dnsServers = listOf("192.168.1.254"),
            linkSpeedMbps = 300,
            signalDbm = -50,
            frequencyMhz = 5180,
            hasLocationPermission = true,
            macAccessNote = "Restricted"
        )
        val sessions = listOf(
            ScanSessionEntity(2L, 2000L, "LabWiFi", "wlan0", "192.168.1.25", "192.168.1.254", "192.168.1.0/24", "192.168.1.254", 2, 1, 0, 400L),
            ScanSessionEntity(1L, 1000L, "LabWiFi", "wlan0", "192.168.1.25", "192.168.1.1", "192.168.1.0/24", "192.168.1.1", 2, 0, 0, 400L)
        )
        val gwPorts = listOf(
            PortScanResultEntity(1L, 2L, "192.168.1.254", 80, "TCP", "OPEN", "HTTP", "", "MEDIUM", 2000L)
        )
        val integrity = GatewayIntegrityChecker.evaluate(snap, sessions, gwPorts)
        assertEquals("WARNING", integrity.overallStatus)
        assertTrue(integrity.checks.any { it.title.contains("Drift") && it.status == "WARNING" })
        assertTrue(integrity.checks.any { it.title.contains("Cleartext") && it.status == "ADVISORY" })
    }
}
