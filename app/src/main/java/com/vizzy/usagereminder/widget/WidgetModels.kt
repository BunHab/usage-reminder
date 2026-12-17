package com.vizzy.usagereminder.widget

import com.vizzy.usagereminder.data.WindowKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class WidgetWindow(val key: String) {
    FIVE_HOUR("five_hour"),
    WEEKLY("weekly"),
    BOTH("both");

    val singleKind: WindowKind?
        get() = when (this) {
            FIVE_HOUR -> WindowKind.FIVE_HOUR
            WEEKLY -> WindowKind.WEEKLY
            BOTH -> null
        }

    companion object {
        fun fromKey(key: String?): WidgetWindow = entries.firstOrNull { it.key == key } ?: FIVE_HOUR
    }
}

enum class CompactRingCenter(val key: String) {
    RESET_TIME("reset_time"),
    PERCENT("percent");

    companion object {
        fun fromKey(key: String?): CompactRingCenter = entries.firstOrNull { it.key == key } ?: RESET_TIME
    }
}

data class WidgetConfig(
    val window: WidgetWindow = WidgetWindow.FIVE_HOUR,
    val ringCenter: CompactRingCenter = CompactRingCenter.RESET_TIME,
)

enum class WidgetLayoutKind {
    LANDSCAPE_SINGLE,
    LANDSCAPE_BOTH,
    SQUARE_SINGLE_SMALL,
    SQUARE_SINGLE,
    SQUARE_SINGLE_LARGE,
    SQUARE_BOTH_SMALL,
    SQUARE_BOTH,
}

/**
 * Picks a widget layout from its configured content and its current bounds (in dp as reported
 * by the launcher). Wide bounds use the horizontal card; compact bounds use the ring.
 */
fun selectWidgetLayout(config: WidgetConfig, widthDp: Int, heightDp: Int): WidgetLayoutKind {
    val width = widthDp.coerceAtLeast(1)
    val height = heightDp.coerceAtLeast(1)
    val wide = width >= LANDSCAPE_MIN_WIDTH_DP && width >= height * LANDSCAPE_MIN_ASPECT_RATIO
    if (wide) {
        return if (config.window == WidgetWindow.BOTH) {
            WidgetLayoutKind.LANDSCAPE_BOTH
        } else {
            WidgetLayoutKind.LANDSCAPE_SINGLE
        }
    }
    val minDim = minOf(width, height)
    if (config.window == WidgetWindow.BOTH) {
        return if (minDim >= SQUARE_BOTH_REGULAR_MIN_DP) {
            WidgetLayoutKind.SQUARE_BOTH
        } else {
            WidgetLayoutKind.SQUARE_BOTH_SMALL
        }
    }
    return when {
        minDim >= SQUARE_SINGLE_LARGE_MIN_DP -> WidgetLayoutKind.SQUARE_SINGLE_LARGE
        minDim >= SQUARE_SINGLE_REGULAR_MIN_DP -> WidgetLayoutKind.SQUARE_SINGLE
        else -> WidgetLayoutKind.SQUARE_SINGLE_SMALL
    }
}

private const val LANDSCAPE_MIN_WIDTH_DP = 230
private const val LANDSCAPE_MIN_ASPECT_RATIO = 1.3f
private const val SQUARE_SINGLE_REGULAR_MIN_DP = 140
private const val SQUARE_SINGLE_LARGE_MIN_DP = 200
private const val SQUARE_BOTH_REGULAR_MIN_DP = 160

/**
 * Pure-JVM formatting helpers used by the widgets. Kept free of Android imports so they can be
 * unit tested directly.
 */
object WidgetFormat {
    private const val TODAY = "today"
    private const val EM_DASH = "—"
    private const val ELLIPSIS = "…"

    fun displayPercent(usedPercent: Int?, inverseUsage: Boolean): Int? =
        usedPercent?.let { used ->
            val clamped = used.coerceIn(0, 100)
            if (inverseUsage) 100 - clamped else clamped
        }

    fun percentText(shownPercent: Int?): String = shownPercent?.let { "$it%" } ?: EM_DASH

    fun usageLabel(usedPercent: Int?, inverseUsage: Boolean): String = when {
        usedPercent == null -> "no data"
        inverseUsage -> "free"
        else -> "used"
    }

    fun usageLine(usedPercent: Int?, inverseUsage: Boolean): String {
        val shown = displayPercent(usedPercent, inverseUsage) ?: return "No usage data"
        return "$shown% ${if (inverseUsage) "free" else "used"}"
    }

    fun statusLabel(usedPercent: Int?): String = when {
        usedPercent == null -> "No data"
        usedPercent >= 100 -> "Limit reached"
        usedPercent >= 80 -> "Near limit"
        else -> "Available"
    }

    fun clockTime(
        epochMs: Long,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = DateTimeFormatter.ofPattern("h:mm a", locale)
        .format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /**
     * Short day hint for a reset: "today", a weekday ("Tue") when the reset is within the next
     * six days, or a month/day ("Dec 25") further out.
     */
    fun resetDaySuffix(
        epochMs: Long,
        nowMs: Long,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val target = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(today, target)
        return when {
            days <= 0L -> TODAY
            days <= 6L -> DateTimeFormatter.ofPattern("EEE", locale).format(target)
            else -> DateTimeFormatter.ofPattern("MMM d", locale).format(target)
        }
    }

    /** Secondary line under the large reset clock, e.g. "Resets today" or "Resets Tue". */
    fun resetLine(
        resetAtMs: Long?,
        nowMs: Long,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = when {
        resetAtMs == null -> "No reset time"
        resetAtMs <= nowMs -> "Resetting$ELLIPSIS"
        else -> "Resets ${resetDaySuffix(resetAtMs, nowMs, locale, zone)}"
    }

    /** Label under the reset clock when it is shown in the middle of a compact ring. */
    fun ringResetLabel(
        resetAtMs: Long,
        nowMs: Long,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val suffix = resetDaySuffix(resetAtMs, nowMs, locale, zone)
        return if (suffix == TODAY) "RESETS" else "RESETS ${suffix.uppercase(locale)}"
    }

    /** Footer line when the compact ring center is showing usage percent. */
    fun resetFooterLine(
        resetAtMs: Long?,
        nowMs: Long,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (resetAtMs == null) return "No reset time"
        if (resetAtMs <= nowMs) return "Resetting$ELLIPSIS"
        val suffix = resetDaySuffix(resetAtMs, nowMs, locale, zone)
        val clock = clockTime(resetAtMs, locale, zone)
        return if (suffix == TODAY) "Resets $clock" else "Resets $suffix $clock"
    }

    fun resetDescription(
        resetAtMs: Long?,
        nowMs: Long,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (resetAtMs == null) return "No reset time"
        if (resetAtMs <= nowMs) return "Resetting now"
        val suffix = resetDaySuffix(resetAtMs, nowMs, locale, zone)
        val clock = clockTime(resetAtMs, locale, zone)
        return if (suffix == TODAY) "Resets today at $clock" else "Resets $suffix at $clock"
    }
}
