package com.example.network

import com.example.data.model.DhcpClientEntry
import com.example.data.model.DhcpImportResult
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Pure parser for manual JSON and CSV DHCP client list imports.
 * Validates IPv4 syntax and optional MAC format strictly; never fabricates missing fields.
 */
object DhcpImportParser {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun parseJson(rawJson: String): DhcpImportResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return DhcpImportResult(emptyList(), listOf("JSON file is empty."), "JSON Import")
        }

        val warnings = mutableListOf<String>()
        val entries = mutableListOf<DhcpClientEntry>()

        val rawList: List<Map<String, Any?>> = try {
            when {
                trimmed.startsWith("[") -> {
                    val listType = Types.newParameterizedType(
                        List::class.java,
                        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
                    )
                    val adapter = moshi.adapter<List<Map<String, Any?>>>(listType)
                    adapter.fromJson(trimmed) ?: emptyList()
                }
                trimmed.startsWith("{") -> {
                    val mapType = Types.newParameterizedType(
                        Map::class.java, String::class.java, Any::class.java
                    )
                    val adapter = moshi.adapter<Map<String, Any?>>(mapType)
                    val root = adapter.fromJson(trimmed) ?: emptyMap()
                    val nested = listOf("clients", "devices", "dhcpClients", "leases", "data")
                        .firstNotNullOfOrNull { key -> root[key] as? List<*> }
                    if (nested != null) {
                        nested.mapNotNull { item ->
                            @Suppress("UNCHECKED_CAST")
                            item as? Map<String, Any?>
                        }
                    } else {
                        listOf(root)
                    }
                }
                else -> {
                    return DhcpImportResult(
                        emptyList(),
                        listOf("Invalid JSON format. Expected an array [...] or object {...}."),
                        "JSON Import"
                    )
                }
            }
        } catch (ex: Exception) {
            return DhcpImportResult(
                emptyList(),
                listOf("Could not parse JSON: ${ex.message ?: "Syntax error"}"),
                "JSON Import"
            )
        }

        rawList.forEachIndexed { index, obj ->
            val ip = findString(obj, listOf("ip", "ipAddress", "ip_address", "assignedIp", "ipv4"))
            if (!SubnetCalculator.isValidIpv4(ip)) {
                warnings.add("Row ${index + 1}: skipped due to missing or invalid IPv4 address (${ip ?: "empty"}).")
                return@forEachIndexed
            }
            val rawName = findString(obj, listOf("name", "clientName", "client_name", "hostname", "host", "device"))
            val name = rawName?.takeIf { it.isNotBlank() } ?: "Imported ${ip!!.substringAfterLast('.')}"
            val rawMac = findString(obj, listOf("mac", "macAddress", "mac_address", "hardwareAddress"))
            val validMac = SubnetCalculator.normalizeMac(rawMac)
            if (!rawMac.isNullOrBlank() && validMac == null &&
                !rawMac.equals("unknown", ignoreCase = true)
            ) {
                warnings.add("Row ${index + 1} ($ip): MAC '$rawMac' invalid; stored as Unknown.")
            }
            val lease = findString(obj, listOf("lease", "leaseTime", "lease_time", "expires"))
            entries.add(
                DhcpClientEntry(
                    clientName = name.trim(),
                    ipAddress = ip!!.trim(),
                    macAddress = validMac,
                    leaseInfo = lease?.takeIf { it.isNotBlank() }
                )
            )
        }

        return DhcpImportResult(
            validEntries = entries.distinctBy { it.ipAddress },
            warnings = warnings,
            sourceLabel = "JSON DHCP Import"
        )
    }

    fun parseCsv(rawCsv: String): DhcpImportResult {
        val lines = rawCsv.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) {
            return DhcpImportResult(emptyList(), listOf("CSV file is empty."), "CSV Import")
        }

        val warnings = mutableListOf<String>()
        val entries = mutableListOf<DhcpClientEntry>()

        val firstCols = splitCsvLine(lines.first()).map { it.lowercase() }
        val hasHeader = firstCols.any {
            it.contains("ip") || it.contains("mac") || it.contains("name") || it.contains("client") || it.contains("host")
        }

        val nameIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("name") || it.contains("host") || it.contains("client") || it.contains("device") }
        } else 0
        val ipIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("ip") }
        } else 1
        val macIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("mac") }
        } else 2
        val leaseIdx = if (hasHeader) {
            firstCols.indexOfFirst { it.contains("lease") || it.contains("expire") }
        } else 3

        val dataLines = if (hasHeader) lines.drop(1) else lines
        dataLines.forEachIndexed { idx, line ->
            val cols = splitCsvLine(line)
            val rowNum = if (hasHeader) idx + 2 else idx + 1
            val rawIp = cols.getOrNull(ipIdx.coerceAtLeast(0))
                ?: cols.firstOrNull { SubnetCalculator.isValidIpv4(it) }
            if (!SubnetCalculator.isValidIpv4(rawIp)) {
                warnings.add("Line $rowNum: skipped — invalid IPv4 address (${rawIp ?: "missing"}).")
                return@forEachIndexed
            }
            val rawName = if (nameIdx >= 0) cols.getOrNull(nameIdx) else null
            val name = rawName?.takeIf { it.isNotBlank() && it != rawIp }
                ?: "Imported ${rawIp!!.substringAfterLast('.')}"
            val rawMac = if (macIdx >= 0) cols.getOrNull(macIdx) else null
            val validMac = SubnetCalculator.normalizeMac(rawMac)
            if (!rawMac.isNullOrBlank() && validMac == null &&
                !rawMac.equals("unknown", ignoreCase = true)
            ) {
                warnings.add("Line $rowNum ($rawIp): MAC '$rawMac' invalid; stored as Unknown.")
            }
            val lease = if (leaseIdx >= 0) cols.getOrNull(leaseIdx)?.takeIf { it.isNotBlank() } else null
            entries.add(
                DhcpClientEntry(
                    clientName = name.trim(),
                    ipAddress = rawIp!!.trim(),
                    macAddress = validMac,
                    leaseInfo = lease
                )
            )
        }

        return DhcpImportResult(
            validEntries = entries.distinctBy { it.ipAddress },
            warnings = warnings,
            sourceLabel = "CSV DHCP Import"
        )
    }

    private fun findString(map: Map<String, Any?>, candidateKeys: List<String>): String? {
        for (key in candidateKeys) {
            val match = map.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
            if (match != null) return match.toString().trim()
        }
        return null
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString().trim())
        return result
    }
}
