package com.vizzy.usagereminder

import com.vizzy.usagereminder.data.ResetEvent
import com.vizzy.usagereminder.data.UsageStateMachine
import com.vizzy.usagereminder.data.WindowKind
import com.vizzy.usagereminder.data.WindowObservation
import com.vizzy.usagereminder.data.WindowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageStateMachineTest {
    private val now = 1_000_000L

    @Test
    fun firstObservationCreatesStateWithoutEvent() {
        val result = UsageStateMachine.reduce(
            kind = WindowKind.FIVE_HOUR,
            prev = null,
            observation = WindowObservation(usedPercent = 42, resetAtMs = 1_500_000L),
            nowMs = now,
        )
        assertNull(result.event)
        assertEquals(42, result.state.usedPercent)
        assertEquals(1_500_000L, result.state.resetAtMs)
        assertNull(result.state.notifiedResetAtMs)
        assertFalse(result.state.hitLimit)
        assertTrue(UsageStateMachine.shouldScheduleResetAlarm(result.state, now))
    }

    @Test
    fun sameCycleUpdatesUsageAndFlagsLimitHit() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 99,
            resetAtMs = 1_500_000L,
            hitLimit = false,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = 100, resetAtMs = 1_500_000L),
            now,
        )
        assertNull(result.event)
        assertEquals(100, result.state.usedPercent)
        assertTrue(result.state.hitLimit)
    }

    @Test
    fun resetCompletedWhenNewResetAppearsAfterPreviousResetPassed() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 100,
            resetAtMs = 1_000_000L,
            hitLimit = true,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = 3, resetAtMs = 2_000_000L),
            nowMs = 1_000_005L,
        )
        val event = result.event
        assertNotNull(event)
        assertEquals(WindowKind.FIVE_HOUR, event!!.kind)
        assertEquals(1_000_000L, event.resetAtMs)
        assertEquals(100, event.usedPercentBefore)
        assertTrue(event.hitLimitBefore)

        assertEquals(3, result.state.usedPercent)
        assertEquals(2_000_000L, result.state.resetAtMs)
        assertEquals(1_000_000L, result.state.notifiedResetAtMs)
        assertFalse(result.state.hitLimit)
        assertTrue(UsageStateMachine.shouldScheduleResetAlarm(result.state, 1_000_005L))
    }

    @Test
    fun sameResetTimestampInPastCountsAsCompleted() {
        val prev = WindowState(
            kind = WindowKind.WEEKLY,
            usedPercent = 60,
            resetAtMs = 1_000_000L,
            hitLimit = false,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.WEEKLY,
            prev,
            WindowObservation(usedPercent = 10, resetAtMs = 1_000_000L),
            nowMs = 1_000_010L,
        )
        assertEquals(1_000_000L, result.event?.resetAtMs)
        assertEquals(1_000_000L, result.state.notifiedResetAtMs)
        assertFalse(UsageStateMachine.shouldScheduleResetAlarm(result.state, 1_000_010L))
    }

    @Test
    fun noDuplicateEventWhenAlreadyNotified() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 3,
            resetAtMs = 1_000_000L,
            notifiedResetAtMs = 1_000_000L,
            hitLimit = false,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = 3, resetAtMs = 1_000_000L),
            nowMs = 1_000_010L,
        )
        assertNull(result.event)
        assertEquals(1_000_000L, result.state.resetAtMs)
        assertEquals(1_000_000L, result.state.notifiedResetAtMs)
        assertFalse(UsageStateMachine.shouldScheduleResetAlarm(result.state, 1_000_010L))
    }

    @Test
    fun newCycleAfterNotificationReplacesResetTime() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 3,
            resetAtMs = 1_000_000L,
            notifiedResetAtMs = 1_000_000L,
            hitLimit = true,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = 1, resetAtMs = 2_000_000L),
            nowMs = 1_000_010L,
        )
        assertNull(result.event)
        assertEquals(2_000_000L, result.state.resetAtMs)
        assertEquals(1_000_000L, result.state.notifiedResetAtMs)
        assertFalse(result.state.hitLimit)
        assertTrue(UsageStateMachine.shouldScheduleResetAlarm(result.state, 1_000_010L))
    }

    @Test
    fun resetCompletedWhenObservationHasNoResetTime() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 80,
            resetAtMs = 1_000_000L,
            hitLimit = false,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = null, resetAtMs = null),
            nowMs = 1_000_010L,
        )
        assertEquals(1_000_000L, result.event?.resetAtMs)
        assertEquals(80, result.event?.usedPercentBefore)
        assertNull(result.state.resetAtMs)
        assertEquals(1_000_000L, result.state.notifiedResetAtMs)
    }

    @Test
    fun fallbackResetWhenHitLimitClearsWithoutResetTime() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 100,
            resetAtMs = null,
            hitLimit = true,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = 20, resetAtMs = null),
            nowMs = now,
        )
        val event = result.event
        assertNotNull(event)
        assertEquals(now, event!!.resetAtMs)
        assertEquals(100, event.usedPercentBefore)
        assertTrue(event.hitLimitBefore)
        assertEquals(now, result.state.notifiedResetAtMs)
        assertFalse(result.state.hitLimit)
    }

    @Test
    fun fallbackResetNotTriggeredWhileStillAtLimit() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 100,
            resetAtMs = null,
            hitLimit = true,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = 100, resetAtMs = null),
            nowMs = now,
        )
        assertNull(result.event)
        assertTrue(result.state.hitLimit)
    }

    @Test
    fun resetTimestampWithinToleranceIsSameCycle() {
        val prev = WindowState(
            kind = WindowKind.FIVE_HOUR,
            usedPercent = 50,
            resetAtMs = 1_500_000L,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.FIVE_HOUR,
            prev,
            WindowObservation(usedPercent = 55, resetAtMs = 1_500_000L + UsageStateMachine.TOLERANCE_MS),
            nowMs = now,
        )
        assertNull(result.event)
        assertEquals(1_560_000L, result.state.resetAtMs)
        assertEquals(55, result.state.usedPercent)
    }

    @Test
    fun resetTimestampBeyondToleranceIsTreatedAsCompletedWindow() {
        val prev = WindowState(
            kind = WindowKind.WEEKLY,
            usedPercent = 50,
            resetAtMs = 1_500_000L,
        )
        val result = UsageStateMachine.reduce(
            WindowKind.WEEKLY,
            prev,
            WindowObservation(usedPercent = 5, resetAtMs = 1_500_000L + UsageStateMachine.TOLERANCE_MS + 1),
            nowMs = now,
        )
        assertNotNull(result.event)
        assertEquals(1_500_000L, result.event?.resetAtMs)
        assertEquals(5, result.state.usedPercent)
        assertEquals(1_560_001L, result.state.resetAtMs)
        assertEquals(1_500_000L, result.state.notifiedResetAtMs)
    }

    @Test
    fun shouldNotifyRespectsOnlyWhenLimitHit() {
        val notHit = ResetEvent(WindowKind.FIVE_HOUR, 1L, usedPercentBefore = 42, hitLimitBefore = false)
        val hit = ResetEvent(WindowKind.FIVE_HOUR, 1L, usedPercentBefore = 42, hitLimitBefore = true)
        val full = ResetEvent(WindowKind.WEEKLY, 1L, usedPercentBefore = 100, hitLimitBefore = false)
        val unknown = ResetEvent(WindowKind.WEEKLY, 1L, usedPercentBefore = null, hitLimitBefore = false)

        assertTrue(UsageStateMachine.shouldNotify(notHit, onlyWhenLimitHit = false))
        assertFalse(UsageStateMachine.shouldNotify(notHit, onlyWhenLimitHit = true))
        assertTrue(UsageStateMachine.shouldNotify(hit, onlyWhenLimitHit = true))
        assertTrue(UsageStateMachine.shouldNotify(full, onlyWhenLimitHit = true))
        assertFalse(UsageStateMachine.shouldNotify(unknown, onlyWhenLimitHit = true))
    }

    @Test
    fun shouldScheduleResetAlarmRules() {
        val base = WindowState(kind = WindowKind.FIVE_HOUR, resetAtMs = 2_000_000L)
        assertTrue(UsageStateMachine.shouldScheduleResetAlarm(base, now))
        assertFalse(UsageStateMachine.shouldScheduleResetAlarm(base.copy(resetAtMs = now), now))
        assertFalse(UsageStateMachine.shouldScheduleResetAlarm(base.copy(resetAtMs = now - 1), now))
        assertFalse(UsageStateMachine.shouldScheduleResetAlarm(base.copy(resetAtMs = null), now))
        assertFalse(
            UsageStateMachine.shouldScheduleResetAlarm(base.copy(notifiedResetAtMs = 2_000_000L), now),
        )
        assertTrue(
            UsageStateMachine.shouldScheduleResetAlarm(base.copy(notifiedResetAtMs = 1_000_000L), now),
        )
    }
}
