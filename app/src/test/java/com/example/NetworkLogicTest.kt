package com.example

import com.example.data.model.DashboardStatus
import com.example.data.model.NetworkSnapshot
import com.example.data.model.ScanProgress
import com.example.network.DhcpImportParser
import com.example.network.SubnetCalculator
import com.example.ui.viewmodel.ShieldRadarViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkLogicTest {

    @Test
    fun `subnet calculator validates IPv4 and normalizes MAC strictly`() {
        assertTrue(SubnetCalculator.isValidIpv4("192.168.0.101"))
        assertFalse(SubnetCalculator.isValidIpv4("999.168.0.1"))
        assertFalse(SubnetCalculator.isValidIpv4("not-an-ip"))

        assertEquals("AA:BB:CC:DD:EE:FF", SubnetCalculator.normalizeMac("aa-bb-cc-dd-ee-ff"))
        assertNull(SubnetCalculator.normalizeMac("Unknown"))
        assertNull(SubnetCalculator.normalizeMac("invalid-mac"))
    }

    @Test
    fun `subnet calculator formats CIDR and prioritizes gateway while excluding local IP`() {
        assertEquals("192.168.0.0/24", SubnetCalculator.formatCidr("192.168.0.101", 24))
        val targets = SubnetCalculator.generateTargetHosts("192.168.0.101", 24, "192.168.0.1")
        assertEquals("192.168.0.1", targets.first())
        assertFalse(targets.contains("192.168.0.101"))
        assertEquals(253, targets.size)
    }

    @Test
    fun `dhcp json parser handles valid rows, invalid MAC, and skips bad IP`() {
        val raw = """
            {"clients":[
              {"clientName":"OPPO-A6s-Pro","ipAddress":"192.168.0.101","macAddress":"aa-bb-cc-11-22-33","leaseTime":"02:00:00"},
              {"name":"BadIp","ip":"invalid"},
              {"name":"Printer","ip":"192.168.0.120","mac":"badmac"}
            ]}
        """.trimIndent()

        val result = DhcpImportParser.parseJson(raw)
        assertEquals(2, result.validEntries.size)
        assertEquals("AA:BB:CC:11:22:33", result.validEntries[0].macAddress)
        assertNull(result.validEntries[1].macAddress)
        assertEquals(2, result.warnings.size)
    }

    @Test
    fun `dhcp csv parser parses header and handles missing mac`() {
        val csv = """
            Name,IP Address,MAC Address,Lease
            Arfan,192.168.0.103,Unknown,Permanent
            Guest Phone,192.168.0.145,11:22:33:44:55:66,01:00:00
        """.trimIndent()

        val result = DhcpImportParser.parseCsv(csv)
        assertEquals(2, result.validEntries.size)
        assertNull(result.validEntries[0].macAddress)
        assertEquals("11:22:33:44:55:66", result.validEntries[1].macAddress)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `dashboard status accurately reflects disconnected, scanning, failed, permission required, and connected`() {
        val connectedNet = NetworkSnapshot(
            isWifiConnected = true,
            ssid = "HomeWiFi",
            isSsidPermissionRestricted = false,
            localIpv4 = "192.168.0.101",
            gatewayIp = "192.168.0.1",
            prefixLength = 24,
            subnetCidr = "192.168.0.0/24",
            frequencyMhz = 2412,
            linkSpeedMbps = 144,
            rssiDbm = -52
        )
        val disconnectedNet = connectedNet.copy(isWifiConnected = false, localIpv4 = null)

        assertTrue(
            ShieldRadarViewModel.deriveDashboardStatus(disconnectedNet, ScanProgress(), null, emptyList())
                is DashboardStatus.NoWifiConnection
        )
        assertTrue(
            ShieldRadarViewModel.deriveDashboardStatus(connectedNet, ScanProgress(isRunning = true, scannedHosts = 5, totalHosts = 253), null, emptyList())
                is DashboardStatus.Scanning
        )
        assertTrue(
            ShieldRadarViewModel.deriveDashboardStatus(connectedNet, ScanProgress(), "Router unreachable", emptyList())
                is DashboardStatus.ScanFailed
        )
        assertTrue(
            ShieldRadarViewModel.deriveDashboardStatus(connectedNet, ScanProgress(), null, listOf("Location"))
                is DashboardStatus.PermissionRequired
        )
        assertTrue(
            ShieldRadarViewModel.deriveDashboardStatus(connectedNet, ScanProgress(), null, emptyList())
                is DashboardStatus.Connected
        )
    }
}
