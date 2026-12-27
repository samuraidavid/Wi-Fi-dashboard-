package com.example.network

/**
 * Offline, zero-network IEEE OUI lookup + RFC locally-administered (randomized) MAC detector.
 * Only inspects genuine MAC addresses provided by the user or DHCP import; never invents values.
 */
object OuiVendorLookup {

    data class VendorLookupResult(
        val macNormalized: String?,
        val vendorName: String?,
        val isLocallyAdministered: Boolean,
        val explanation: String
    )

    // Curated real IEEE OUI prefixes (first 6 hex chars, uppercase, no separators).
    private val OUI_MAP: Map<String, String> = mapOf(
        // TP-Link
        "000AEB" to "TP-Link", "001D0F" to "TP-Link", "0023CD" to "TP-Link",
        "14CC20" to "TP-Link", "18D6C7" to "TP-Link", "30B5C2" to "TP-Link",
        "50C7BF" to "TP-Link", "54AF97" to "TP-Link", "60E327" to "TP-Link",
        "647002" to "TP-Link", "74DA38" to "TP-Link", "8416F9" to "TP-Link",
        "98DAC4" to "TP-Link", "A42BB0" to "TP-Link", "B04E26" to "TP-Link",
        "C025E9" to "TP-Link", "C4E984" to "TP-Link", "D80D17" to "TP-Link",
        "E894F6" to "TP-Link", "F4F26D" to "TP-Link", "EC086B" to "TP-Link",
        // OPPO / Realme / OnePlus (BBK)
        "002719" to "OPPO", "083A5C" to "OPPO", "1C48CE" to "OPPO",
        "28E31F" to "OPPO", "3C5AB4" to "OPPO", "485073" to "OPPO",
        "68C44D" to "OPPO", "7C1DD9" to "OPPO", "8C0EE3" to "OPPO",
        "94652D" to "OnePlus", "A45046" to "OPPO", "C0EEFB" to "OnePlus",
        "DC16B2" to "OPPO", "E8BBA8" to "OPPO", "F0A225" to "OPPO",
        // Apple
        "000393" to "Apple", "001CB3" to "Apple", "040CCE" to "Apple",
        "10DDB1" to "Apple", "28CFE9" to "Apple", "3C0754" to "Apple",
        "40A6D9" to "Apple", "58B035" to "Apple", "70DE E2".replace(" ", "") to "Apple",
        "84FCFE" to "Apple", "A4D18C" to "Apple", "B8098A" to "Apple",
        "D0A637" to "Apple", "F01898" to "Apple",
        // Samsung
        "001247" to "Samsung", "001599" to "Samsung", "001D25" to "Samsung",
        "002454" to "Samsung", "1449E0" to "Samsung", "28395E" to "Samsung",
        "380195" to "Samsung", "5001BB" to "Samsung", "647791" to "Samsung",
        "78471D" to "Samsung", "8C71F8" to "Samsung", "A0821F" to "Samsung",
        "BC4486" to "Samsung", "D022BE" to "Samsung", "E458B8" to "Samsung",
        // Xiaomi
        "009EC8" to "Xiaomi", "0C1DAF" to "Xiaomi", "14F65A" to "Xiaomi",
        "286C07" to "Xiaomi", "34CE00" to "Xiaomi", "50642B" to "Xiaomi",
        "640980" to "Xiaomi", "7C1C68" to "Xiaomi", "8CBEBE" to "Xiaomi",
        "9C99A0" to "Xiaomi", "C46AB7" to "Xiaomi", "F0B429" to "Xiaomi",
        // Huawei / Honor
        "001E10" to "Huawei", "00259E" to "Huawei", "04B0E7" to "Huawei",
        "10C61F" to "Huawei", "283152" to "Huawei", "4846FB" to "Huawei",
        "60DE44" to "Huawei", "8853D4" to "Huawei", "AC853D" to "Huawei",
        // Google
        "001A11" to "Google", "3C5A37" to "Google", "546009" to "Google",
        "94EB2C" to "Google", "A47733" to "Google", "F4F5D8" to "Google",
        // Intel / PC / Chipsets
        "0002B3" to "Intel", "001B21" to "Intel", "001E64" to "Intel",
        "1866DA" to "Intel", "3413E8" to "Intel", "4C3488" to "Intel",
        "64D4DA" to "Intel", "84A6C8" to "Intel", "A44CC8" to "Intel",
        "D8FC93" to "Intel", "F81654" to "Intel",
        // Espressif / IoT / Raspberry Pi
        "240AC4" to "Espressif (IoT)", "246F28" to "Espressif (IoT)",
        "30AEA4" to "Espressif (IoT)", "3C71BF" to "Espressif (IoT)",
        "84CCA8" to "Espressif (IoT)", "A4CF12" to "Espressif (IoT)",
        "B827EB" to "Raspberry Pi", "DCA632" to "Raspberry Pi", "E45F01" to "Raspberry Pi",
        // Sony / LG / ASUS / Netgear / Realtek
        "000D3B" to "Sony", "0013A9" to "Sony", "001E75" to "LG",
        "10683F" to "LG", "001731" to "ASUS", "04D9F5" to "ASUS",
        "00146C" to "Netgear", "001B2F" to "Netgear", "00E04C" to "Realtek",
        "B42E99" to "Gigabyte", "D850E6" to "ASUS"
    )

    fun lookup(rawMac: String?): VendorLookupResult {
        val normalized = SubnetCalculator.normalizeMac(rawMac)
            ?: return VendorLookupResult(
                macNormalized = null,
                vendorName = null,
                isLocallyAdministered = false,
                explanation = "MAC address unavailable — vendor cannot be determined."
            )

        val firstOctet = normalized.substring(0, 2).toIntOrNull(16) ?: 0
        // Bit 1 (0x02) of first octet indicates Locally Administered / typically Randomized MAC
        val isRandomized = (firstOctet and 0x02) != 0
        if (isRandomized) {
            return VendorLookupResult(
                macNormalized = normalized,
                vendorName = null,
                isLocallyAdministered = true,
                explanation = "Locally administered (likely randomized) MAC bit is set. Modern Android/iOS/Windows devices randomize MACs per Wi-Fi network for privacy."
            )
        }

        val prefix = normalized.replace(":", "").take(6)
        val vendor = OUI_MAP[prefix]
        return VendorLookupResult(
            macNormalized = normalized,
            vendorName = vendor,
            isLocallyAdministered = false,
            explanation = if (vendor != null) {
                "Matched IEEE OUI prefix $prefix locally (offline table)."
            } else {
                "Hardware OUI prefix $prefix is not in the bundled offline table."
            }
        )
    }

    /**
     * Produces transparent, evidence-backed protocol hints from real observed discovery data.
     * Never invents identities or claims human presence.
     */
    fun inferEvidenceHints(
        displayName: String,
        ipAddress: String,
        gatewayIp: String?,
        macAddress: String?,
        methodLabel: String,
        notes: String
    ): List<String> {
        val hints = mutableListOf<String>()
        if (gatewayIp != null && ipAddress == gatewayIp) {
            hints.add("Matches active gateway IP → Likely Router")
        }
        val vendor = lookup(macAddress)
        if (vendor.isLocallyAdministered) {
            hints.add("Randomized / Private MAC bit active")
        } else if (vendor.vendorName != null) {
            hints.add("OUI Vendor: ${vendor.vendorName}")
        }
        val lower = "$displayName $methodLabel $notes".lowercase()
        when {
            lower.contains("ipp") || lower.contains("printer") -> hints.add("Print service hint observed")
            lower.contains("airplay") || lower.contains("62078") -> hints.add("Apple service hint observed")
            lower.contains("googlecast") || lower.contains("cast") -> hints.add("Media cast service hint observed")
            lower.contains("mdns") -> hints.add("mDNS local service broadcast seen")
        }
        return hints
    }
}
