package com.example

import com.example.data.local.DeviceEntity
import com.example.data.model.AlertSensitivityMode
import com.example.data.model.ConfidenceLevel
import com.example.data.model.DeviceSource
import com.example.data.model.DiscoveredHost
import com.example.data.model.DiscoveryMethod
import com.example.network.DeviceClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceClassifierTest {

    private fun seedDevice(id: Long, name: String, ip: String, trusted: Boolean = true, online: Boolean = false) =
        DeviceEntity(
            id = id,
            displayName = name,
            ipAddress = ip,
            macAddress = null,
            isTrusted = trusted,
            isOnline = online,
            isHistoricalSeed = true,
            firstDiscoveredAt = 1000L,
            lastSeenAt = if (online) 1000L else null,
            lastDiscoveryMethod = DiscoveryMethod.SEED.name,
            confidenceLevel = ConfidenceLevel.UNVERIFIED.name,
            source = DeviceSource.SEED.name
        )

    @Test
    fun `seed device upgraded to online confirmed when responding to scan`() {
        val oppo = seedDevice(1L, "OPPO-A6s-Pro", "192.168.0.101", trusted = true, online = false)
        val arfan = seedDevice(2L, "Arfan", "192.168.0.103", trusted = true, online = false)

        val discovered = listOf(
            DiscoveredHost(
                ipAddress = "192.168.0.101",
                hostName = null,
                method = DiscoveryMethod.ICMP,
                confidenceLevel = ConfidenceLevel.CONFIRMED,
                latencyMs = 12L
            )
        )

        val result = DeviceClassifier.reconcile(listOf(oppo, arfan), discovered, 10L, 5000L)

        assertEquals(1, result.totalFound)
        assertEquals(1, result.knownOnlineCount)
        assertEquals(0, result.unknownOnlineCount)
        assertTrue(result.devicesToInsert.isEmpty())

        val updatedOppo = result.devicesToUpdate.first { it.ipAddress == "192.168.0.101" }
        assertTrue(updatedOppo.isOnline)
        assertFalse(updatedOppo.isHistoricalSeed)
        assertEquals(ConfidenceLevel.CONFIRMED.name, updatedOppo.confidenceLevel)
        assertEquals("OPPO-A6s-Pro", updatedOppo.displayName)
        assertNull(updatedOppo.macAddress) // Never invent MAC

        val updatedArfan = result.devicesToUpdate.first { it.ipAddress == "192.168.0.103" }
        assertFalse(updatedArfan.isOnline)
        assertEquals(1, updatedArfan.missedScanCount)
    }

    @Test
    fun `newly discovered device marked unknown and flagged for review`() {
        val existing = listOf(seedDevice(1L, "OPPO-A6s-Pro", "192.168.0.101"))
        val discovered = listOf(
            DiscoveredHost(
                ipAddress = "192.168.0.150",
                hostName = "SmartTV-Living",
                method = DiscoveryMethod.MDNS,
                confidenceLevel = ConfidenceLevel.CONFIRMED
            )
        )

        val result = DeviceClassifier.reconcile(existing, discovered, 1L, 2000L)
        assertEquals(1, result.devicesToInsert.size)
        val inserted = result.devicesToInsert.first().second
        assertFalse(inserted.isTrusted)
        assertTrue(inserted.isOnline)
        assertEquals("SmartTV-Living", inserted.displayName)
        assertEquals(setOf("192.168.0.150"), result.newlyDiscoveredUnknownIps)
    }

    @Test
    fun `repeated discovery of same unknown device with open alert does not duplicate alert`() {
        val unknown = seedDevice(9L, "Device 150", "192.168.0.150", trusted = false, online = true)
        assertFalse(DeviceClassifier.shouldCreateAlert(unknown, hasExistingOpenAlert = true))
        assertTrue(DeviceClassifier.shouldCreateAlert(unknown, hasExistingOpenAlert = false))
    }

    @Test
    fun `trusted device never triggers unknown alert`() {
        val trusted = seedDevice(1L, "OPPO-A6s-Pro", "192.168.0.101", trusted = true, online = true)
        assertFalse(DeviceClassifier.shouldCreateAlert(trusted, hasExistingOpenAlert = false))
    }

    @Test
    fun `alert sensitivity modes respect confirmed only, all, and badge only`() {
        assertTrue(
            DeviceClassifier.shouldSendSystemNotification(
                AlertSensitivityMode.CONFIRMED_ONLY,
                ConfidenceLevel.CONFIRMED,
                notifyUnknownEnabled = true,
                existingOpenAlertNotifiedAt = null
            )
        )
        assertFalse(
            DeviceClassifier.shouldSendSystemNotification(
                AlertSensitivityMode.CONFIRMED_ONLY,
                ConfidenceLevel.UNCERTAIN,
                notifyUnknownEnabled = true,
                existingOpenAlertNotifiedAt = null
            )
        )
        assertTrue(
            DeviceClassifier.shouldSendSystemNotification(
                AlertSensitivityMode.ALL_DISCOVERIES,
                ConfidenceLevel.UNCERTAIN,
                notifyUnknownEnabled = true,
                existingOpenAlertNotifiedAt = null
            )
        )
        assertFalse(
            DeviceClassifier.shouldSendSystemNotification(
                AlertSensitivityMode.BADGE_ONLY,
                ConfidenceLevel.CONFIRMED,
                notifyUnknownEnabled = true,
                existingOpenAlertNotifiedAt = null
            )
        )
        assertFalse(
            DeviceClassifier.shouldSendSystemNotification(
                AlertSensitivityMode.ALL_DISCOVERIES,
                ConfidenceLevel.CONFIRMED,
                notifyUnknownEnabled = true,
                existingOpenAlertNotifiedAt = 12345L
            )
        )
    }

    @Test
    fun `previously online device disappearing from scan is marked offline with honest note`() {
        val online = seedDevice(2L, "Arfan", "192.168.0.103", trusted = true, online = true)
        val result = DeviceClassifier.reconcile(listOf(online), emptyList(), 3L, 9000L)
        val updated = result.devicesToUpdate.single()
        assertFalse(updated.isOnline)
        assertEquals(1, updated.missedScanCount)
        assertEquals(1, result.discoveryEvents.size)
        assertTrue(result.discoveryEvents.first().details.contains("does not prove physical absence"))
    }
}
