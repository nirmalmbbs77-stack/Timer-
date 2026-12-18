package com.example.ui.timer

import java.util.Locale

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    FINISHED
}

data class TimerPreset(
    val id: String,
    val shortLabel: String,
    val durationMillis: Long
)

val DefaultTimerPresets = listOf(
    TimerPreset("1m", "1 min", 60_000L),
    TimerPreset("3m", "3 min", 3 * 60_000L),
    TimerPreset("5m", "5 min", 5 * 60_000L),
    TimerPreset("10m", "10 min", 10 * 60_000L),
    TimerPreset("15m", "15 min", 15 * 60_000L),
    TimerPreset("25m", "25 min", 25 * 60_000L),
    TimerPreset("45m", "45 min", 45 * 60_000L)
)

data class TimerUiState(
    val status: TimerStatus = TimerStatus.IDLE,
    val configuredDurationMillis: Long = 5 * 60_000L,
    val totalDurationMillis: Long = 5 * 60_000L,
    val remainingMillis: Long = 5 * 60_000L,
    val timerLabel: String = "",
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val estimatedEndTimeMillis: Long? = null,
    val isKeypadOpen: Boolean = false,
    val keypadDigits: String = "",
    val isLabelDialogOpen: Boolean = false
) {
    val progress: Float
        get() = if (totalDurationMillis <= 0L) {
            0f
        } else {
            (remainingMillis.toFloat() / totalDurationMillis.toFloat()).coerceIn(0f, 1f)
        }

    val canStart: Boolean
        get() = configuredDurationMillis > 0L
}

fun formatDurationDisplay(millis: Long): String {
    val clamped = millis.coerceAtLeast(0L)
    // Round up remaining partial seconds while running so 00:01 doesn't show 00:00 prematurely
    val totalSeconds = ((clamped + 999L) / 1000L).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatExactDuration(millis: Long): String {
    val clamped = millis.coerceAtLeast(0L)
    val totalSeconds = (clamped / 1000L).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun parseKeypadDigitsToHms(digits: String): Triple<Int, Int, Int> {
    val padded = digits.filter { it.isDigit() }.takeLast(6).padStart(6, '0')
    val hours = padded.substring(0, 2).toIntOrNull() ?: 0
    val minutes = padded.substring(2, 4).toIntOrNull() ?: 0
    val seconds = padded.substring(4, 6).toIntOrNull() ?: 0
    return Triple(hours, minutes, seconds)
}

fun keypadDigitsToMillis(digits: String): Long {
    val (h, m, s) = parseKeypadDigitsToHms(digits)
    return ((h * 3600L) + (m * 60L) + s) * 1000L
}

fun millisToKeypadDigits(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L) / 1000L).toInt()
    val h = (totalSeconds / 3600).coerceAtMost(99)
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    val raw = String.format(Locale.US, "%02d%02d%02d", h, m, s)
    return raw.trimStart('0')
}
