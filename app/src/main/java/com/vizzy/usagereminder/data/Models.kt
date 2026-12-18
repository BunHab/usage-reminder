package com.vizzy.usagereminder.data

enum class WindowKind(val key: String, val title: String, val shortLabel: String) {
    FIVE_HOUR("five_hour", "5-hour limit", "5-hour"),
    WEEKLY("weekly", "Weekly limit", "Weekly");

    companion object {
        fun fromKey(key: String?): WindowKind? = entries.firstOrNull { it.key == key }
    }
}

data class WindowState(
    val kind: WindowKind,
    val usedPercent: Int? = null,
    val resetAtMs: Long? = null,
    val notifiedResetAtMs: Long? = null,
    val hitLimit: Boolean = false,
    /** True once any usage has been observed in the current window. */
    val hasUsage: Boolean = (usedPercent ?: 0) > 0,
)

data class WindowObservation(
    val usedPercent: Int?,
    val resetAtMs: Long?,
    /**
     * Raw (unrounded) usage was above zero. The API reports a rolling `reset_at` while a
     * window is still unused; `usedPercent` alone can round tiny usage down to 0.
     */
    val hasUsage: Boolean = (usedPercent ?: 0) > 0,
)

data class ResetEvent(
    val kind: WindowKind,
    val resetAtMs: Long,
    val usedPercentBefore: Int?,
    val hitLimitBefore: Boolean,
)

data class UsageSnapshot(
    val planType: String? = null,
    val email: String? = null,
    val windows: Map<WindowKind, WindowState> = emptyMap(),
    val resetCredits: Int? = null,
    val lastUpdatedAtMs: Long? = null,
    val lastError: String? = null,
)

data class AppSettings(
    val notifyFiveHour: Boolean = true,
    val notifyWeekly: Boolean = true,
    val onlyWhenLimitHit: Boolean = false,
    val inverseUsage: Boolean = false,
) {
    fun isEnabled(kind: WindowKind): Boolean = when (kind) {
        WindowKind.FIVE_HOUR -> notifyFiveHour
        WindowKind.WEEKLY -> notifyWeekly
    }
}

data class StoredCredential(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val accountId: String? = null,
    val email: String? = null,
    val planType: String? = null,
)
