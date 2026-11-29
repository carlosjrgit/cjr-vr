package com.example.vr180.vrui

import kotlin.math.abs

/**
 * Pure JVM dwell-click state machine used by VrMenu across all interactive item types:
 * Button, IconButton, ThumbCard, Stepper (− / + zones), and Seek (video timeline).
 */
internal enum class DwellTargetKind {
    NONE,
    BUTTON,
    STEPPER_DEC,
    STEPPER_INC,
    SEEK,
}

internal data class DwellTickResult(
    val progress: Float,
    val triggered: Boolean,
    val triggerSeekFraction: Float = -1f,
)

internal class DwellTracker {
    private var lastCell: Int? = null
    private var lastKind: DwellTargetKind = DwellTargetKind.NONE
    private var stableSinceMs: Long = 0L
    private var cooldownUntilMs: Long = 0L
    private var seekAnchor: Float = -1f
    private var seekLocked: Boolean = false

    var progress: Float = 0f
        private set

    fun reset() {
        lastCell = null
        lastKind = DwellTargetKind.NONE
        seekAnchor = -1f
        seekLocked = false
        progress = 0f
    }

    fun tick(
        nowMs: Long,
        enabled: Boolean,
        dwellMs: Long,
        cell: Int?,
        kind: DwellTargetKind,
        seekFraction: Float = -1f,
    ): DwellTickResult {
        if (!enabled || cell == null || kind == DwellTargetKind.NONE) {
            reset()
            return DwellTickResult(0f, false)
        }

        if (cell != lastCell || kind != lastKind) {
            lastCell = cell
            lastKind = kind
            stableSinceMs = maxOf(nowMs, cooldownUntilMs)
            seekAnchor = if (kind == DwellTargetKind.SEEK) seekFraction else -1f
            seekLocked = false
            progress = 0f
            return DwellTickResult(0f, false)
        }

        if (kind == DwellTargetKind.SEEK) {
            if (seekFraction < 0f) {
                seekAnchor = -1f
                seekLocked = false
                progress = 0f
                return DwellTickResult(0f, false)
            }
            if (seekLocked) {
                if (abs(seekFraction - seekAnchor) >= SEEK_REARM_DELTA) {
                    seekLocked = false
                    seekAnchor = seekFraction
                    stableSinceMs = maxOf(nowMs, cooldownUntilMs)
                }
                progress = 0f
                return DwellTickResult(0f, false)
            }
            if (seekAnchor < 0f || abs(seekFraction - seekAnchor) >= SEEK_MOVE_RESET_DELTA) {
                seekAnchor = seekFraction
                stableSinceMs = maxOf(nowMs, cooldownUntilMs)
                progress = 0f
                return DwellTickResult(0f, false)
            }
        }

        if (nowMs < cooldownUntilMs) {
            progress = 0f
            return DwellTickResult(0f, false)
        }

        val dur = dwellMs.coerceAtLeast(200L).toFloat()
        val p = ((nowMs - stableSinceMs).toFloat() / dur).coerceIn(0f, 1f)
        if (p >= 1f) {
            val cooldown = if (kind == DwellTargetKind.STEPPER_DEC || kind == DwellTargetKind.STEPPER_INC) {
                STEPPER_COOLDOWN_MS
            } else {
                DEFAULT_COOLDOWN_MS
            }
            cooldownUntilMs = nowMs + cooldown
            stableSinceMs = cooldownUntilMs
            progress = 0f
            val firedSeek = if (kind == DwellTargetKind.SEEK) {
                seekLocked = true
                seekFraction
            } else {
                -1f
            }
            return DwellTickResult(0f, triggered = true, triggerSeekFraction = firedSeek)
        }

        progress = p
        return DwellTickResult(p, false)
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 500L
        const val STEPPER_COOLDOWN_MS = 350L
        const val SEEK_MOVE_RESET_DELTA = 0.025f
        const val SEEK_REARM_DELTA = 0.03f
    }
}
