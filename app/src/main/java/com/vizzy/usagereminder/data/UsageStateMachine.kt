package com.vizzy.usagereminder.data

import kotlin.math.abs

data class WindowReduction(
    val state: WindowState,
    val event: ResetEvent?,
)

/**
 * Pure state machine that tracks each usage window across syncs and detects when a
 * limit window has rolled over. Kept free of Android dependencies so it can be unit tested.
 */
object UsageStateMachine {
    /** Reset timestamps that drift by less than this are treated as the same window. */
    const val TOLERANCE_MS = 60_000L

    fun reduce(
        kind: WindowKind,
        prev: WindowState?,
        observation: WindowObservation,
        nowMs: Long,
    ): WindowReduction {
        val base = prev ?: WindowState(kind = kind)
        val prevReset = base.resetAtMs
        val obsReset = observation.resetAtMs

        val alreadyNotified = prevReset != null && base.notifiedResetAtMs == prevReset
        val sameCycle = prevReset != null && obsReset != null && abs(obsReset - prevReset) <= TOLERANCE_MS
        val explicitReset = prevReset != null && !alreadyNotified && (!sameCycle || prevReset <= nowMs)
        val fallbackReset = prevReset == null && base.hitLimit && observation.usedPercent != null && observation.usedPercent < 100

        if (explicitReset || fallbackReset) {
            val resetAt = if (explicitReset) prevReset else nowMs
            val event = ResetEvent(
                kind = kind,
                resetAtMs = resetAt,
                usedPercentBefore = base.usedPercent,
                hitLimitBefore = base.hitLimit,
            )
            val next = WindowState(
                kind = kind,
                usedPercent = observation.usedPercent ?: base.usedPercent,
                resetAtMs = obsReset,
                notifiedResetAtMs = resetAt,
                hitLimit = (observation.usedPercent ?: 0) >= 100,
            )
            return WindowReduction(next, event)
        }

        val newCycle = alreadyNotified && (obsReset == null || abs(obsReset - prevReset) > TOLERANCE_MS)
        val hitLimit = if (newCycle) {
            (observation.usedPercent ?: 0) >= 100
        } else {
            base.hitLimit || (observation.usedPercent ?: -1) >= 100
        }
        val next = base.copy(
            usedPercent = observation.usedPercent ?: base.usedPercent,
            resetAtMs = obsReset ?: base.resetAtMs,
            hitLimit = hitLimit,
        )
        return WindowReduction(next, null)
    }

    fun shouldScheduleResetAlarm(state: WindowState, nowMs: Long): Boolean {
        val resetAt = state.resetAtMs ?: return false
        return resetAt > nowMs && state.notifiedResetAtMs != resetAt
    }

    fun shouldNotify(event: ResetEvent, onlyWhenLimitHit: Boolean): Boolean {
        if (!onlyWhenLimitHit) return true
        return event.hitLimitBefore || (event.usedPercentBefore ?: 0) >= 100
    }
}
