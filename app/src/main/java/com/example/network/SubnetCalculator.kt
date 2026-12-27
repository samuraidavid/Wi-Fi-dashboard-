package com.example.network

import java.net.Inet4Address
import java.net.InetAddress

object SubnetCalculator {

    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )

    private val MAC_REGEX = Regex(
        "^([0-9A-Fa-f]{2}[:-]){5}([0-9A-Fa-f]{2})$"
    )

    fun isValidIpv4(ip: String?): Boolean {
        if (ip.isNullOrBlank()) return false
        return IPV4_REGEX.matches(ip.trim())
    }

    fun normalizeMac(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
        if (cleaned.equals("unknown", ignoreCase = true) ||
            cleaned.equals("n/a", ignoreCase = true) ||
            cleaned == "-"
        ) return null
        if (!MAC_REGEX.matches(cleaned)) return null
        return cleaned.uppercase().replace('-', ':')
    }

    fun ipv4ToInt(ip: String): Int {
        val parts = ip.trim().split(".").map { it.toInt() }
        return (parts[0] shl 24) or (parts[1] shl 16) or (parts[2] shl 8) or parts[3]
    }

    fun intToIpv4(value: Int): String {
        return "${(value ushr 24) and 0xFF}.${(value ushr 16) and 0xFF}.${(value ushr 8) and 0xFF}.${value and 0xFF}"
    }

    fun formatCidr(localIpv4: String, prefixLength: Int): String {
        val safePrefix = prefixLength.coerceIn(1, 32)
        val mask = if (safePrefix == 0) 0 else -1 shl (32 - safePrefix)
        val networkAddr = ipv4ToInt(localIpv4) and mask
        return "${intToIpv4(networkAddr)}/$safePrefix"
    }

    /**
     * Generates a bounded list of scannable IPv4 host addresses in the active subnet.
     * For networks larger than /24 (e.g. /16), safely restricts scanning to the local /24
     * window around [localIpv4] to prevent runaway probing or battery drain.
     */
    fun generateTargetHosts(
        localIpv4: String,
        prefixLength: Int,
        gatewayIp: String? = null,
        maxHosts: Int = 254
    ): List<String> {
        if (!isValidIpv4(localIpv4)) return emptyList()
        val effectivePrefix = prefixLength.coerceIn(24, 30)
        val mask = -1 shl (32 - effectivePrefix)
        val ipInt = ipv4ToInt(localIpv4)
        val network = ipInt and mask
        val broadcast = network or mask.inv()
        val targets = mutableListOf<String>()

        var addr = network + 1
        while (addr < broadcast && targets.size < maxHosts) {
            val candidate = intToIpv4(addr)
            if (candidate != localIpv4 && candidate != gatewayIp) {
                targets.add(candidate)
            }
            addr++
        }
        // Prioritize gateway first if valid and different from local device
        if (gatewayIp != null && isValidIpv4(gatewayIp) && gatewayIp != localIpv4) {
            return listOf(gatewayIp) + targets
        }
        return targets
    }

    fun formatInetAddressIpv4(address: InetAddress?): String? {
        return (address as? Inet4Address)?.hostAddress
    }

    fun intLittleEndianToIpv4(ipAddress: Int): String {
        return "${ipAddress and 0xFF}.${(ipAddress ushr 8) and 0xFF}.${(ipAddress ushr 16) and 0xFF}.${(ipAddress ushr 24) and 0xFF}"
    }
}
