package com.example.vr180.vrui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DwellTrackerTest {

    @Test fun buttonTriggersAfterDwellMsAndRespectsCleanCooldown() {
        val t = DwellTracker()
        // First frame targeting cell 1 starts timer
        val r0 = t.tick(nowMs = 1000L, enabled = true, dwellMs = 1000L, cell = 1, kind = DwellTargetKind.BUTTON)
        assertFalse(r0.triggered)
        assertEquals(0f, r0.progress, 1e-4f)

        // Halfway
        val r1 = t.tick(nowMs = 1500L, enabled = true, dwellMs = 1000L, cell = 1, kind = DwellTargetKind.BUTTON)
        assertFalse(r1.triggered)
        assertEquals(0.5f, r1.progress, 1e-4f)

        // Complete
        val r2 = t.tick(nowMs = 2000L, enabled = true, dwellMs = 1000L, cell = 1, kind = DwellTargetKind.BUTTON)
        assertTrue(r2.triggered)
        assertEquals(0f, r2.progress, 1e-4f)

        // During cooldown (500ms), progress stays 0 and does not jump when cooldown ends
        val r3 = t.tick(nowMs = 2400L, enabled = true, dwellMs = 1000L, cell = 1, kind = DwellTargetKind.BUTTON)
        assertFalse(r3.triggered)
        assertEquals(0f, r3.progress, 1e-4f)

        val r4 = t.tick(nowMs = 2500L, enabled = true, dwellMs = 1000L, cell = 1, kind = DwellTargetKind.BUTTON)
        assertFalse(r4.triggered)
        assertEquals(0f, r4.progress, 1e-4f)
    }

    @Test fun stepperSupportsMinusAndPlusZonesIndependentlyAndRepeats() {
        val t = DwellTracker()
        // Aim at minus zone of stepper cell 3
        t.tick(nowMs = 0L, enabled = true, dwellMs = 800L, cell = 3, kind = DwellTargetKind.STEPPER_DEC)
        val mid = t.tick(nowMs = 400L, enabled = true, dwellMs = 800L, cell = 3, kind = DwellTargetKind.STEPPER_DEC)
        assertEquals(0.5f, mid.progress, 1e-4f)

        // Switching directly to plus zone on SAME cell resets timer cleanly
        val switched = t.tick(nowMs = 600L, enabled = true, dwellMs = 800L, cell = 3, kind = DwellTargetKind.STEPPER_INC)
        assertFalse(switched.triggered)
        assertEquals(0f, switched.progress, 1e-4f)

        // Hold on plus zone -> triggers first step
        val inc1 = t.tick(nowMs = 1400L, enabled = true, dwellMs = 800L, cell = 3, kind = DwellTargetKind.STEPPER_INC)
        assertTrue(inc1.triggered)

        // Keep holding on plus zone -> repeats after stepper cooldown (350ms) + dwellMs (800ms)
        val duringCooldown = t.tick(nowMs = 1600L, enabled = true, dwellMs = 800L, cell = 3, kind = DwellTargetKind.STEPPER_INC)
        assertFalse(duringCooldown.triggered)
        assertEquals(0f, duringCooldown.progress, 1e-4f)

        val inc2 = t.tick(nowMs = 1400L + DwellTracker.STEPPER_COOLDOWN_MS + 800L, enabled = true, dwellMs = 800L, cell = 3, kind = DwellTargetKind.STEPPER_INC)
        assertTrue(inc2.triggered)
    }

    @Test fun seekResetsWhileMovingTriggersWhenSteadyAndLocksUntilMoved() {
        val t = DwellTracker()
        // Enter seek bar at 0.30
        t.tick(nowMs = 0L, enabled = true, dwellMs = 1000L, cell = 0, kind = DwellTargetKind.SEEK, seekFraction = 0.30f)
        // Gaze still moving along bar to 0.40 -> resets timer
        val moved = t.tick(nowMs = 600L, enabled = true, dwellMs = 1000L, cell = 0, kind = DwellTargetKind.SEEK, seekFraction = 0.40f)
        assertFalse(moved.triggered)
        assertEquals(0f, moved.progress, 1e-4f)

        // Small jitter (0.40 -> 0.41) keeps progressing
        val steady = t.tick(nowMs = 1100L, enabled = true, dwellMs = 1000L, cell = 0, kind = DwellTargetKind.SEEK, seekFraction = 0.41f)
        assertFalse(steady.triggered)
        assertEquals(0.5f, steady.progress, 1e-4f)

        // Holds until dwellMs -> triggers seekTo(0.41f)
        val fired = t.tick(nowMs = 1600L, enabled = true, dwellMs = 1000L, cell = 0, kind = DwellTargetKind.SEEK, seekFraction = 0.41f)
        assertTrue(fired.triggered)
        assertEquals(0.41f, fired.triggerSeekFraction, 1e-4f)

        // Staying at same spot after seek does NOT re-trigger repeatedly
        val locked = t.tick(nowMs = 4000L, enabled = true, dwellMs = 1000L, cell = 0, kind = DwellTargetKind.SEEK, seekFraction = 0.41f)
        assertFalse(locked.triggered)
        assertEquals(0f, locked.progress, 1e-4f)

        // Moving gaze to 0.70 unlocks and starts a new dwell
        val rearmed = t.tick(nowMs = 4100L, enabled = true, dwellMs = 1000L, cell = 0, kind = DwellTargetKind.SEEK, seekFraction = 0.70f)
        assertFalse(rearmed.triggered)
        val fired2 = t.tick(nowMs = 5100L, enabled = true, dwellMs = 1000L, cell = 0, kind = DwellTargetKind.SEEK, seekFraction = 0.70f)
        assertTrue(fired2.triggered)
        assertEquals(0.70f, fired2.triggerSeekFraction, 1e-4f)
    }

    @Test fun disabledResetsProgressImmediately() {
        val t = DwellTracker()
        t.tick(nowMs = 0L, enabled = true, dwellMs = 1000L, cell = 2, kind = DwellTargetKind.BUTTON)
        assertEquals(0.5f, t.tick(nowMs = 500L, enabled = true, dwellMs = 1000L, cell = 2, kind = DwellTargetKind.BUTTON).progress, 1e-4f)
        val off = t.tick(nowMs = 600L, enabled = false, dwellMs = 1000L, cell = 2, kind = DwellTargetKind.BUTTON)
        assertFalse(off.triggered)
        assertEquals(0f, off.progress, 1e-4f)
    }
}
