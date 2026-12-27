package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface

data class TelemetrySample(
    val timestampMs: Long,
    val rssiDbm: Int?,
    val gatewayLatencyMs: Long?,
    val linkSpeedMbps: Int?
)

data class AdvancedNetworkTelemetry(
    val wifiStandardLabel: String,
    val bandLabel: String,
    val frequencyMhz: Int?,
    val rssiDbm: Int?,
    val linkSpeedMbps: Int?,
    val rxLinkSpeedMbps: Int?,
    val txLinkSpeedMbps: Int?,
    val dnsServers: List<String>,
    val hasIpv6Address: Boolean,
    val ipv6Preview: String?,
    val interfaceName: String?,
    val mtu: Int?,
    val lastGatewayLatencyMs: Long?,
    val samples: List<TelemetrySample>
)

/**
 * Collects genuine real-time Wi-Fi radio & link diagnostics and gateway round-trip timing.
 * IMPORTANT: RSSI is radio link quality only — NEVER distance or physical position.
 */
class WifiTelemetryTracker(private val context: Context) {

    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)

    suspend fun sampleOnce(
        gatewayIp: String?,
        previousSamples: List<TelemetrySample>,
        maxSamples: Int = 24
    ): AdvancedNetworkTelemetry = withContext(Dispatchers.IO) {
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        val wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (caps?.transportInfo as? WifiInfo) ?: runCatching {
                @Suppress("DEPRECATION")
                wifiManager?.connectionInfo
            }.getOrNull()
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                wifiManager?.connectionInfo
            }.getOrNull()
        }

        val freq = wifiInfo?.frequency?.takeIf { it > 0 }
        val rssi = wifiInfo?.rssi?.takeIf { it in -120..-1 }
        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 }
        val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wifiInfo?.rxLinkSpeedMbps?.takeIf { it > 0 }
        } else null
        val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wifiInfo?.txLinkSpeedMbps?.takeIf { it > 0 }
        } else null

        val standardLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifiInfo != null) {
            when (wifiInfo.wifiStandard) {
                ScanResult.WIFI_STANDARD_LEGACY -> "Wi-Fi 1–3 (802.11a/b/g)"
                ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6/6E (802.11ax)"
                ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
                else -> "Unknown Standard"
            }
        } else {
            "API 30+ required"
        }

        val bandLabel = when {
            freq == null -> "Unavailable"
            freq in 2400..2500 -> "2.4 GHz"
            freq in 4900..5900 -> "5 GHz"
            freq in 5925..7125 -> "6 GHz"
            else -> "$freq MHz"
        }

        val dns = linkProps?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?: emptyList()

        val ipv6Addr = linkProps?.linkAddresses
            ?.mapNotNull { it.address as? Inet6Address }
            ?.firstOrNull()
            ?.hostAddress?.substringBefore('%')

        val mtuVal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProps?.mtu?.takeIf { it > 0 }
        } else null

        val ifaceName = linkProps?.interfaceName ?: findActiveWlanName()

        val gwLatency = if (!gatewayIp.isNullOrBlank() &&
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        ) {
            measureGatewayReachableMs(gatewayIp)
        } else null

        val newSample = TelemetrySample(
            timestampMs = System.currentTimeMillis(),
            rssiDbm = rssi,
            gatewayLatencyMs = gwLatency,
            linkSpeedMbps = linkSpeed
        )
        val updatedSamples = (previousSamples + newSample).takeLast(maxSamples)

        AdvancedNetworkTelemetry(
            wifiStandardLabel = standardLabel,
            bandLabel = bandLabel,
            frequencyMhz = freq,
            rssiDbm = rssi,
            linkSpeedMbps = linkSpeed,
            rxLinkSpeedMbps = rxSpeed,
            txLinkSpeedMbps = txSpeed,
            dnsServers = dns,
            hasIpv6Address = ipv6Addr != null,
            ipv6Preview = ipv6Addr,
            interfaceName = ifaceName,
            mtu = mtuVal,
            lastGatewayLatencyMs = gwLatency,
            samples = updatedSamples
        )
    }

    private fun measureGatewayReachableMs(gatewayIp: String): Long? {
        return runCatching {
            val start = System.currentTimeMillis()
            val ok = InetAddress.getByName(gatewayIp).isReachable(400)
            if (ok) (System.currentTimeMillis() - start).coerceAtLeast(1L) else null
        }.getOrNull()
    }

    private fun findActiveWlanName(): String? {
        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.firstOrNull { iface ->
                    iface.isUp && !iface.isLoopback &&
                        iface.inetAddresses.toList().any { it is Inet4Address && it.isSiteLocalAddress }
                }?.name
        }.getOrNull()
    }
}
