package com.example.network

import com.example.data.local.DeviceAlertEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.ScanSessionEntity
import com.example.data.model.AlertStatus
import com.example.data.model.NetworkSnapshot
import com.example.data.model.ScanRunStatus
import com.example.data.model.ScanTriggerType
import java.security.MessageDigest

/**
 * Computes a transparent, deterministic local Network Posture Score (0-100),
 * cryptographic SHA-256 trusted-baseline fingerprint, and configuration drift report.
 * Zero AI guesswork — every point deduction is itemized from real local state.
 */
object SecurityAuditEngine {

    data class ScoreDeduction(
        val title: String,
        val points: Int,
        val reason: String
    )

    data class PostureReport(
        val score: Int,
        val ratingLabel: String,
        val deductions: List<ScoreDeduction>,
        val positiveChecks: List<String>
    )

    data class BaselineDrift(
        val hasBaseline: Boolean,
        val baselineHash: String?,
        val currentHash: String,
        val matchesBaseline: Boolean,
        val addedTrustedIps: List<String>,
        val removedTrustedIps: List<String>,
        val modifiedTrustedIps: List<String>,
        val macChangeAlerts: List<String>,
        val unapprovedUnknownCount: Int
    )

    /**
     * Generates a canonical SHA-256 fingerprint of the current trusted device records.
     */
    fun computeTrustedBaselineHash(devices: List<DeviceEntity>): String {
        val canonical = devices
            .filter { it.isTrusted }
            .sortedBy { it.ipAddress }
            .joinToString(separator = "|") { d ->
                "${d.ipAddress}#${d.displayName.trim()}#${d.macAddress ?: "UNKNOWN"}"
            }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Serializes the trusted device snapshot into a compact deterministic string stored locally.
     */
    fun serializeBaselineSnapshot(devices: List<DeviceEntity>): String {
        return devices
            .filter { it.isTrusted }
            .sortedBy { it.ipAddress }
            .joinToString("\n") { d ->
                listOf(
                    d.ipAddress,
                    d.displayName.replace("\t", " ").replace("\n", " "),
                    d.macAddress ?: ""
                ).joinToString("\t")
            }
    }

    fun evaluateDrift(
        savedSnapshot: String?,
        savedHash: String?,
        currentDevices: List<DeviceEntity>
    ): BaselineDrift {
        val currentHash = computeTrustedBaselineHash(currentDevices)
        val unknownCount = currentDevices.count { !it.isTrusted }

        if (savedSnapshot.isNullOrBlank() || savedHash.isNullOrBlank()) {
            return BaselineDrift(
                hasBaseline = false,
                baselineHash = null,
                currentHash = currentHash,
                matchesBaseline = false,
                addedTrustedIps = emptyList(),
                removedTrustedIps = emptyList(),
                modifiedTrustedIps = emptyList(),
                macChangeAlerts = emptyList(),
                unapprovedUnknownCount = unknownCount
            )
        }

        val baselineMap = savedSnapshot.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split("\t")
                if (parts.size >= 2) {
                    val ip = parts[0]
                    val name = parts[1]
                    val mac = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
                    ip to (name to mac)
                } else null
            }
            .toMap()

        val currentTrustedMap = currentDevices
            .filter { it.isTrusted }
            .associate { it.ipAddress to (it.displayName.trim() to it.macAddress) }

        val added = currentTrustedMap.keys.filter { it !in baselineMap }.sorted()
        val removed = baselineMap.keys.filter { it !in currentTrustedMap }.sorted()
        val modified = mutableListOf<String>()
        val macAlerts = mutableListOf<String>()

        currentTrustedMap.forEach { (ip, pair) ->
            val old = baselineMap[ip]
            if (old != null && old != pair) {
                modified.add(ip)
                if (old.second != null && pair.second != null && old.second != pair.second) {
                    macAlerts.add("$ip changed MAC (${old.second} → ${pair.second}) — possible IP reuse or spoofing indicator.")
                }
            }
        }

        // Also check if an unknown device now holds a previously trusted IP with a different MAC
        currentDevices.filter { !it.isTrusted }.forEach { dev ->
            val old = baselineMap[dev.ipAddress]
            if (old != null && old.second != null && dev.macAddress != null && old.second != dev.macAddress) {
                macAlerts.add("${dev.ipAddress} now seen as unknown with different MAC (${dev.macAddress}).")
            }
        }

        return BaselineDrift(
            hasBaseline = true,
            baselineHash = savedHash,
            currentHash = currentHash,
            matchesBaseline = (currentHash == savedHash) && macAlerts.isEmpty(),
            addedTrustedIps = added,
            removedTrustedIps = removed,
            modifiedTrustedIps = modified,
            macChangeAlerts = macAlerts,
            unapprovedUnknownCount = unknownCount
        )
    }

    fun calculatePostureScore(
        network: NetworkSnapshot,
        scanAuthorized: Boolean,
        missingRuntimePermissions: Int,
        devices: List<DeviceEntity>,
        alerts: List<DeviceAlertEntity>,
        sessions: List<ScanSessionEntity>,
        drift: BaselineDrift,
        nowEpochMs: Long
    ): PostureReport {
        var score = 100
        val deductions = mutableListOf<ScoreDeduction>()
        val positives = mutableListOf<String>()

        if (!network.isWifiConnected) {
            score -= 20
            deductions.add(ScoreDeduction("No Active Wi-Fi", -20, "Device is not connected to a monitored Wi-Fi network."))
        } else {
            positives.add("Connected to active Wi-Fi interface")
        }

        if (!scanAuthorized) {
            score -= 15
            deductions.add(ScoreDeduction("Scan Authorization Pending", -15, "Explicit authorization checkbox has not been confirmed."))
        } else {
            positives.add("Explicit network authorization confirmed")
        }

        val openAlerts = alerts.count { it.parsedStatus == AlertStatus.OPEN }
        if (openAlerts > 0) {
            val pen = (openAlerts * 12).coerceAtMost(36)
            score -= pen
            deductions.add(ScoreDeduction("$openAlerts Open Unknown Alert(s)", -pen, "Newly discovered unapproved devices await review."))
        } else {
            positives.add("Zero open unknown-device alerts")
        }

        val lastLiveScan = sessions
            .filter { it.parsedStatus == ScanRunStatus.SUCCEEDED && it.parsedTrigger != ScanTriggerType.MANUAL_IMPORT }
            .maxByOrNull { it.completedAt ?: it.startedAt }

        if (lastLiveScan == null) {
            score -= 12
            deductions.add(ScoreDeduction("No Live Scan Yet", -12, "Run a live subnet scan to verify seeded/imported records."))
        } else {
            val ageHours = (nowEpochMs - (lastLiveScan.completedAt ?: lastLiveScan.startedAt)) / (1000L * 60L * 60L)
            if (ageHours >= 24) {
                score -= 8
                deductions.add(ScoreDeduction("Stale Scan Data", -8, "Last successful live scan was over 24 hours ago."))
            } else {
                positives.add("Recent live scan recorded (< 24h)")
            }
        }

        if (missingRuntimePermissions > 0) {
            val pen = (missingRuntimePermissions * 4).coerceAtMost(12)
            score -= pen
            deductions.add(ScoreDeduction("Limited Permissions", -pen, "$missingRuntimePermissions runtime permission(s) not granted (SSID/RTT/alerts may be restricted)."))
        } else {
            positives.add("All recommended runtime permissions granted")
        }

        if (!drift.hasBaseline) {
            score -= 5
            deductions.add(ScoreDeduction("No Locked Baseline", -5, "Lock a SHA-256 trusted-device baseline to detect drift and MAC changes."))
        } else if (!drift.matchesBaseline) {
            val pen = if (drift.macChangeAlerts.isNotEmpty()) 20 else 8
            score -= pen
            deductions.add(
                ScoreDeduction(
                    title = if (drift.macChangeAlerts.isNotEmpty()) "MAC Drift Detected" else "Baseline Drift Detected",
                    points = -pen,
                    reason = if (drift.macChangeAlerts.isNotEmpty()) {
                        drift.macChangeAlerts.first()
                    } else {
                        "Trusted inventory differs from locked SHA-256 baseline."
                    }
                )
            )
        } else {
            positives.add("Trusted inventory matches locked SHA-256 baseline")
        }

        val randomizedCount = devices.count { OuiVendorLookup.lookup(it.macAddress).isLocallyAdministered }
        if (randomizedCount > 0) {
            positives.add("$randomizedCount device(s) use privacy-preserving randomized MACs")
        }

        val clamped = score.coerceIn(0, 100)
        val rating = when {
            clamped >= 90 -> "STRONG"
            clamped >= 70 -> "GOOD"
            clamped >= 45 -> "ATTENTION"
            else -> "ACTION NEEDED"
        }
        return PostureReport(clamped, rating, deductions, positives)
    }
}
