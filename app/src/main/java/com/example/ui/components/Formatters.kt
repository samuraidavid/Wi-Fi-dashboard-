package com.example.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val dateTimePattern = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
    private val timeOnlyPattern = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun formatTimestamp(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "Never"
        return synchronized(dateTimePattern) {
            dateTimePattern.format(Date(epochMs))
        }
    }

    fun formatTimeOnly(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "—"
        return synchronized(timeOnlyPattern) {
            timeOnlyPattern.format(Date(epochMs))
        }
    }

    fun formatDuration(startedAt: Long, completedAt: Long?): String {
        if (completedAt == null || completedAt < startedAt) return "In progress"
        val ms = completedAt - startedAt
        return if (ms < 1000L) "${ms}ms" else String.format(Locale.US, "%.1fs", ms / 1000.0)
    }

    fun formatFrequency(freqMhz: Int?): String {
        if (freqMhz == null || freqMhz <= 0) return "Unknown"
        return when {
            freqMhz in 2400..2500 -> "2.4 GHz ($freqMhz MHz)"
            freqMhz in 4900..5900 -> "5 GHz ($freqMhz MHz)"
            freqMhz in 5925..7125 -> "6 GHz ($freqMhz MHz)"
            else -> "$freqMhz MHz"
        }
    }
}
