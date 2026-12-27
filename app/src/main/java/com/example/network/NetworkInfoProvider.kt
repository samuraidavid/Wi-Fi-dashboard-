package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.data.model.NetworkSnapshot
import com.example.service.PermissionHelper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.net.Inet4Address
import java.net.NetworkInterface

class NetworkInfoProvider(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(ConnectivityManager::class.java)
    private val wifiManager =
        context.applicationContext.getSystemService(WifiManager::class.java)

    fun getCurrentSnapshot(): NetworkSnapshot {
        val cm = connectivityManager ?: return disconnectedSnapshot("ConnectivityManager unavailable")
        val activeNetwork = cm.activeNetwork
        val capabilities = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        if (!isWifi) {
            return disconnectedSnapshot()
        }

        val linkProps = cm.getLinkProperties(activeNetwork)
        val linkIpv4 = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
        val fallbackIpv4 = findLocalWifiIpv4Fallback()

        val localIp = linkIpv4?.address?.hostAddress ?: fallbackIpv4
        val prefixLength = linkIpv4?.prefixLength ?: if (localIp != null) 24 else null

        val routeGateway = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
            ?: linkProps?.routes
                ?.firstOrNull { it.gateway is Inet4Address && it.gateway?.isAnyLocalAddress == false }
                ?.gateway?.hostAddress

        val wifiInfo = extractWifiInfo(capabilities)

        @Suppress("DEPRECATION")
        val dhcpGateway = runCatching {
            val gw = wifiManager?.dhcpInfo?.gateway ?: 0
            if (gw != 0) SubnetCalculator.intLittleEndianToIpv4(gw) else null
        }.getOrNull()

        val gatewayIp = routeGateway ?: dhcpGateway
        val subnetCidr = if (localIp != null && prefixLength != null) {
            SubnetCalculator.formatCidr(localIp, prefixLength)
        } else null

        val hasLocation = PermissionHelper.hasFineLocation(context)
        val rawSsid = wifiInfo?.ssid?.removePrefix("\"")?.removeSuffix("\"")
        val validSsid = rawSsid?.takeIf {
            it.isNotBlank() && !it.equals("<unknown ssid>", ignoreCase = true)
        }
        val ssidRestricted = validSsid == null && !hasLocation

        return NetworkSnapshot(
            isWifiConnected = true,
            ssid = validSsid,
            isSsidPermissionRestricted = ssidRestricted,
            localIpv4 = localIp,
            gatewayIp = gatewayIp,
            prefixLength = prefixLength,
            subnetCidr = subnetCidr,
            frequencyMhz = wifiInfo?.frequency?.takeIf { it > 0 },
            linkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 },
            rssiDbm = wifiInfo?.rssi?.takeIf { it in -120..-1 }
        )
    }

    fun observeNetworkChanges(): Flow<NetworkSnapshot> = callbackFlow {
        trySend(getCurrentSnapshot())
        val cm = connectivityManager
        if (cm == null) {
            close()
            return@callbackFlow
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(getCurrentSnapshot())
            }

            override fun onLost(network: Network) {
                trySend(getCurrentSnapshot())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(getCurrentSnapshot())
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) {
                trySend(getCurrentSnapshot())
            }
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        runCatching {
            cm.registerNetworkCallback(request, callback)
        }.onFailure {
            trySend(getCurrentSnapshot())
        }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    private fun extractWifiInfo(capabilities: NetworkCapabilities): WifiInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (capabilities.transportInfo as? WifiInfo) ?: runCatching {
                @Suppress("DEPRECATION")
                wifiManager?.connectionInfo
            }.getOrNull()
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                wifiManager?.connectionInfo
            }.getOrNull()
        }
    }

    private fun findLocalWifiIpv4Fallback(): String? {
        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.sortedByDescending { it.name.startsWith("wlan") }
                ?.flatMap { it.inetAddresses.toList() }
                ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }

    private fun disconnectedSnapshot(error: String? = null) = NetworkSnapshot(
        isWifiConnected = false,
        ssid = null,
        isSsidPermissionRestricted = false,
        localIpv4 = null,
        gatewayIp = null,
        prefixLength = null,
        subnetCidr = null,
        frequencyMhz = null,
        linkSpeedMbps = null,
        rssiDbm = null,
        errorDetail = error
    )
}
