package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ShieldRadarDatabase
import com.example.network.TpLinkWr840nV5Integration
import com.example.network.WifiRttChecker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShieldRadarRobolectricTest {

    @Test
    fun `app strings contain required honest labels`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Shield Radar", context.getString(R.string.app_name))
        assertEquals(
            "Network Topology — Not Physical Location",
            context.getString(R.string.radar_topology_label)
        )
        assertEquals(
            "Automatic router integration is not supported or has not been verified. Please import the DHCP client list.",
            context.getString(R.string.router_unsupported_notice)
        )
        assertEquals(
            "Precise Wi-Fi RTT positioning is unavailable on the current hardware.",
            context.getString(R.string.wifi_rtt_unavailable_notice)
        )
    }

    @Test
    fun `seeded historical devices are stored as trusted offline unverified records with null mac`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, ShieldRadarDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            ShieldRadarDatabase.seedInitialHistoricalDevices(db.dao())
            val devices = db.dao().observeAllDevices().first()
            assertEquals(2, devices.size)

            val oppo = devices.first { it.displayName == "OPPO-A6s-Pro" }
            assertEquals("192.168.0.101", oppo.ipAddress)
            assertTrue(oppo.isTrusted)
            assertFalse(oppo.isOnline)
            assertTrue(oppo.isHistoricalSeed)
            assertNull(oppo.macAddress)
            assertEquals("UNVERIFIED", oppo.confidenceLevel)

            val arfan = devices.first { it.displayName == "Arfan" }
            assertEquals("192.168.0.103", arfan.ipAddress)
            assertTrue(arfan.isTrusted)
            assertFalse(arfan.isOnline)
            assertTrue(arfan.isHistoricalSeed)
            assertNull(arfan.macAddress)
        } finally {
            db.close()
        }
    }

    @Test
    fun `wifi rtt checker reports unavailable when hardware feature missing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val status = WifiRttChecker(context).checkCapability()
        assertFalse(status.isPositioningAvailable)
        assertEquals(
            "Precise Wi-Fi RTT positioning is unavailable on the current hardware.",
            status.summaryMessage
        )
    }

    @Test
    fun `tp link wr840n v5 integration honestly reports automatic api unsupported`() = runTest {
        val integration = TpLinkWr840nV5Integration()
        assertFalse(integration.capability.automaticApiSupported)
        val liveAttempt = integration.fetchLiveDhcpClients()
        assertTrue(liveAttempt.isFailure)
        assertEquals(
            "Automatic router integration is not supported or has not been verified. Please import the DHCP client list.",
            liveAttempt.exceptionOrNull()?.message
        )
    }
}
