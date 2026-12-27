package com.example.network

import com.example.data.local.DeviceEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.model.NetworkSnapshot
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Generates portable local-only JSON and CSV security audit reports for zero-permission SAF export.
 * Never transmits data over the network.
 */
object SecurityReportExporter {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun buildJsonReport(
        generatedAtMs: Long,
        network: NetworkSnapshot,
        posture: SecurityAuditEngine.PostureReport,
        drift: SecurityAuditEngine.BaselineDrift,
        devices: List<DeviceEntity>,
        sessions: List<ScanSessionEntity>
    ): String {
        val payload = mapOf(
            "schema" to "shield-radar-audit-v1",
            "generatedAtEpochMs" to generatedAtMs,
            "privacyNote" to "Exported locally on device. Contains no cloud telemetry or router passwords.",
            "network" to mapOf(
                "wifiConnected" to network.isWifiConnected,
                "ssid" to (network.ssid ?: "hidden_or_unavailable"),
                "localIpv4" to network.localIpv4,
                "gatewayIp" to network.gatewayIp,
                "subnetCidr" to network.subnetCidr
            ),
            "posture" to mapOf(
                "score" to posture.score,
                "rating" to posture.ratingLabel,
                "deductions" to posture.deductions.map {
                    mapOf("title" to it.title, "points" to it.points, "reason" to it.reason)
                }
            ),
            "baseline" to mapOf(
                "hasLockedBaseline" to drift.hasBaseline,
                "lockedSha256" to drift.baselineHash,
                "currentSha256" to drift.currentHash,
                "matchesBaseline" to drift.matchesBaseline,
                "macChangeAlerts" to drift.macChangeAlerts
            ),
            "devices" to devices.map { d ->
                val vendor = OuiVendorLookup.lookup(d.macAddress)
                mapOf(
                    "displayName" to d.displayName,
                    "ipAddress" to d.ipAddress,
                    "macAddress" to (d.macAddress ?: "Unknown"),
                    "vendor" to (vendor.vendorName ?: if (vendor.isLocallyAdministered) "Randomized/Private" else "Unknown"),
                    "isTrusted" to d.isTrusted,
                    "isOnline" to d.isOnline,
                    "confidence" to d.confidenceLevel,
                    "source" to d.source,
                    "method" to d.lastDiscoveryMethod,
                    "firstDiscoveredAt" to d.firstDiscoveredAt,
                    "lastSeenAt" to d.lastSeenAt,
                    "notes" to d.notes
                )
            },
            "scanSessionCount" to sessions.size
        )
        return moshi.adapter(Map::class.java).indent("  ").toJson(payload)
    }

    fun buildCsvReport(devices: List<DeviceEntity>): String {
        val header = "Name,IP,MAC,Vendor,RandomizedMAC,Trusted,Online,Confidence,Source,Method,LastSeenEpochMs,Notes"
        val rows = devices.map { d ->
            val v = OuiVendorLookup.lookup(d.macAddress)
            listOf(
                csvEscape(d.displayName),
                csvEscape(d.ipAddress),
                csvEscape(d.macAddress ?: "Unknown"),
                csvEscape(v.vendorName ?: "Unknown"),
                v.isLocallyAdministered.toString(),
                d.isTrusted.toString(),
                d.isOnline.toString(),
                csvEscape(d.confidenceLevel),
                csvEscape(d.source),
                csvEscape(d.lastDiscoveryMethod),
                (d.lastSeenAt ?: "").toString(),
                csvEscape(d.notes)
            ).joinToString(",")
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    private fun csvEscape(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n')
        return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }
}
