package com.example

import com.example.data.local.DeviceAlertEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.model.AlertStatus
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DeviceSource
import com.example.data.model.DiscoveryMethod
import com.example.data.model.NetworkSnapshot
import com.example.data.model.ScanRunStatus
import com.example.network.OuiVendorLookup
import com.example.network.SecurityAuditEngine
import com.example.network.SecurityReportExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedSecurityTest {

    private fun dev(
        id: Long,
        name: String,
        ip: String,
        mac: String? = null,
        trusted: Boolean = true,
        online: Boolean = true
    ) = DeviceEntity(
        id = id,
        displayName = name,
        ipAddress = ip,
        macAddress = mac,
        isTrusted = trusted,
        isOnline = online,
        isHistoricalSeed = false,
        firstDiscoveredAt = 1000L,
        lastSeenAt = 2000L,
        lastDiscoveryMethod = DiscoveryMethod.ICMP.name,
        confidenceLevel = ConfidenceLevel.CONFIRMED.name,
        source = DeviceSource.LIVE_SCAN.name
    )

    @Test
    fun `oui lookup identifies known vendor and flags randomized mac bit`() {
        val tplink = OuiVendorLookup.lookup("50:c7:bf:12:34:56")
        assertEquals("TP-Link", tplink.vendorName)
        assertFalse(tplink.isLocallyAdministered)

        val randomized = OuiVendorLookup.lookup("DA:A1:19:00:11:22")
        assertTrue(randomized.isLocallyAdministered)
        assertNull(randomized.vendorName)

        val missing = OuiVendorLookup.lookup(null)
        assertNull(missing.vendorName)
        assertFalse(missing.isLocallyAdministered)
    }

    @Test
    fun `sha256 baseline detects mac drift on trusted ip and matches unchanged baseline`() {
        val initial = listOf(
            dev(1L, "Router", "192.168.0.1", "50:C7:BF:AA:BB:CC", trusted = true),
            dev(2L, "OPPO-A6s-Pro", "192.168.0.101", null, trusted = true)
        )
        val hash = SecurityAuditEngine.computeTrustedBaselineHash(initial)
        val snapshot = SecurityAuditEngine.serializeBaselineSnapshot(initial)

        val cleanDrift = SecurityAuditEngine.evaluateDrift(snapshot, hash, initial)
        assertTrue(cleanDrift.hasBaseline)
        assertTrue(cleanDrift.matchesBaseline)
        assertTrue(cleanDrift.macChangeAlerts.isEmpty())

        val spoofed = listOf(
            dev(1L, "Router", "192.168.0.1", "00:11:22:33:44:55", trusted = true),
            dev(2L, "OPPO-A6s-Pro", "192.168.0.101", null, trusted = true)
        )
        val drifted = SecurityAuditEngine.evaluateDrift(snapshot, hash, spoofed)
        assertFalse(drifted.matchesBaseline)
        assertNotEquals(hash, drifted.currentHash)
        assertEquals(1, drifted.macChangeAlerts.size)
        assertTrue(drifted.macChangeAlerts.first().contains("192.168.0.1"))
    }

    @Test
    fun `posture score penalizes open alerts and rewards clean verified baseline`() {
        val net = NetworkSnapshot(
            isWifiConnected = true,
            ssid = "HomeWiFi",
            isSsidPermissionRestricted = false,
            localIpv4 = "192.168.0.101",
            gatewayIp = "192.168.0.1",
            prefixLength = 24,
            subnetCidr = "192.168.0.0/24",
            frequencyMhz = 2412,
            linkSpeedMbps = 144,
            rssiDbm = -50
        )
        val devices = listOf(dev(1L, "OPPO-A6s-Pro", "192.168.0.101", trusted = true))
        val hash = SecurityAuditEngine.computeTrustedBaselineHash(devices)
        val snap = SecurityAuditEngine.serializeBaselineSnapshot(devices)
        val drift = SecurityAuditEngine.evaluateDrift(snap, hash, devices)
        val recentScan = listOf(
            ScanSessionEntity(
                id = 1L,
                startedAt = 1_000_000L,
                completedAt = 1_005_000L,
                status = ScanRunStatus.SUCCEEDED.name
            )
        )

        val cleanScore = SecurityAuditEngine.calculatePostureScore(
            network = net,
            scanAuthorized = true,
            missingRuntimePermissions = 0,
            devices = devices,
            alerts = emptyList(),
            sessions = recentScan,
            drift = drift,
            nowEpochMs = 1_010_000L
        )
        assertEquals(100, cleanScore.score)
        assertEquals("STRONG", cleanScore.ratingLabel)

        val alertedScore = SecurityAuditEngine.calculatePostureScore(
            network = net,
            scanAuthorized = true,
            missingRuntimePermissions = 0,
            devices = devices,
            alerts = listOf(
                DeviceAlertEntity(
                    deviceId = 99L,
                    ipAddress = "192.168.0.199",
                    title = "Unknown",
                    message = "Test",
                    confidenceLevel = ConfidenceLevel.CONFIRMED.name,
                    createdAt = 1_000_000L,
                    status = AlertStatus.OPEN.name
                )
            ),
            sessions = recentScan,
            drift = drift,
            nowEpochMs = 1_010_000L
        )
        assertEquals(88, alertedScore.score)
        assertTrue(alertedScore.deductions.any { it.points == -12 })
    }

    @Test
    fun `report exporter produces valid json and escaped csv with honest unknown mac`() {
        val devices = listOf(dev(1L, "Living Room, Router", "192.168.0.1", "50:C7:BF:12:34:56"))
        val csv = SecurityReportExporter.buildCsvReport(devices)
        assertTrue(csv.contains("\"Living Room, Router\""))
        assertTrue(csv.contains("TP-Link"))

        val net = NetworkSnapshot(true, "HomeWiFi", false, "192.168.0.101", "192.168.0.1", 24, "192.168.0.0/24", 2412, 144, -50)
        val drift = SecurityAuditEngine.evaluateDrift(null, null, devices)
        val posture = SecurityAuditEngine.calculatePostureScore(net, true, 0, devices, emptyList(), emptyList(), drift, 5000L)
        val json = SecurityReportExporter.buildJsonReport(5000L, net, posture, drift, devices, emptyList())
        assertTrue(json.contains("shield-radar-audit-v1"))
        assertTrue(json.contains("50:C7:BF:12:34:56"))
    }
}
