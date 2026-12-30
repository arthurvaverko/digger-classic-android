package com.diggerclassic.android

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Accurate, low-latency fullscreen mobile swipe controller for Classic Digger:
 * - Swipe anywhere (Up / Down / Left / Right) to steer Digger.
 * - While continuing along a committed direction, both anchor axes slide together
 *   with the finger so natural curved thumb arcs NEVER accumulate perpendicular
 *   drift into false 90° turns.
 * - A cardinal dominance ratio prevents diagonal thumb roll-on jitter from
 *   misclassifying Left as Up (or Up as Left).
 * - End-of-swipe finger lift (ACTION_UP) ignores pad peel-off jitter once a
 *   direction has already been committed in that gesture.
 * - Press / tap anywhere (quick tap, brief hold, or second finger while swiping)
 *   to fire — or start/resume from the Title / Paused screens.
 */
class SwipeController(
    private val thresholdPx: Float,
    private val turnThresholdPx: Float = thresholdPx * 1.35f,
    private val onDirectionChanged: (dirMask: Int) -> Unit,
    private val onSwipeFeedback: (dirMask: Int, x: Float, y: Float) -> Unit = { _, _, _ -> },
    private val onFirePress: (x: Float, y: Float) -> Unit
) {
    var activeDirection: Int = DiggerNative.DIR_NONE
        private set

    private var pointerActive = false
    private var anchorX = 0f
    private var anchorY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var movedPastThreshold = false
    private var firedDuringPress = false
    private var gestureCommittedDir = DiggerNative.DIR_NONE

    fun onTouchDown(x: Float, y: Float) {
        pointerActive = true
        anchorX = x
        anchorY = y
        lastX = x
        lastY = y
        movedPastThreshold = false
        firedDuringPress = false
        gestureCommittedDir = DiggerNative.DIR_NONE
    }

    fun onTouchMove(x: Float, y: Float) {
        if (!pointerActive) {
            onTouchDown(x, y)
            return
        }

        val stepDx = x - lastX
        val stepDy = y - lastY
        lastX = x
        lastY = y

        // If a direction is already committed in this drag and the finger's instantaneous
        // motion is still predominantly along that same direction, slide BOTH anchor axes
        // forward together. This prevents natural curved thumb arcs from accumulating
        // perpendicular drift (e.g. a leftward arc falsely triggering UP).
        if (gestureCommittedDir != DiggerNative.DIR_NONE && isContinuingInCommittedDir(stepDx, stepDy)) {
            anchorX = x
            anchorY = y
            return
        }

        val dx = x - anchorX
        val dy = y - anchorY
        val absDx = abs(dx)
        val absDy = abs(dy)
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()

        val requiredDist = if (gestureCommittedDir == DiggerNative.DIR_NONE) {
            thresholdPx
        } else {
            turnThresholdPx
        }
        if (dist < requiredDist) {
            return
        }

        // Require the dominant axis to clearly beat the minor axis so diagonal
        // roll-on noise doesn't snap to the wrong direction. If the user drags well
        // beyond the threshold (1.75x), fall back to the stronger axis so input never stalls.
        val requiredRatio = if (gestureCommittedDir == DiggerNative.DIR_NONE) {
            INITIAL_AXIS_RATIO
        } else {
            TURN_AXIS_RATIO
        }
        val major = maxOf(absDx, absDy)
        val minor = minOf(absDx, absDy)
        if (minor > 0f && major < minor * requiredRatio && dist < requiredDist * 1.75f) {
            return
        }

        movedPastThreshold = true
        val newDir = if (absDx >= absDy) {
            if (dx > 0f) DiggerNative.DIR_RIGHT else DiggerNative.DIR_LEFT
        } else {
            if (dy > 0f) DiggerNative.DIR_DOWN else DiggerNative.DIR_UP
        }

        if (newDir != gestureCommittedDir) {
            gestureCommittedDir = newDir
            anchorX = x
            anchorY = y
            setDirection(newDir)
            onSwipeFeedback(newDir, x, y)
        } else {
            anchorX = x
            anchorY = y
        }
    }

    private fun isContinuingInCommittedDir(stepDx: Float, stepDy: Float): Boolean {
        val absStepX = abs(stepDx)
        val absStepY = abs(stepDy)
        if (absStepX < 0.5f && absStepY < 0.5f) {
            return false
        }
        return when (gestureCommittedDir) {
            DiggerNative.DIR_RIGHT -> stepDx > 0f && absStepX >= absStepY
            DiggerNative.DIR_LEFT -> stepDx < 0f && absStepX >= absStepY
            DiggerNative.DIR_DOWN -> stepDy > 0f && absStepY >= absStepX
            DiggerNative.DIR_UP -> stepDy < 0f && absStepY >= absStepX
            else -> false
        }
    }

    /**
     * Triggered if the user holds a finger stationary briefly without swiping:
     * fires immediately on press without waiting for finger lift.
     */
    fun onStationaryHold() {
        if (pointerActive && !movedPastThreshold && !firedDuringPress) {
            firedDuringPress = true
            onFirePress(lastX, lastY)
        }
    }

    /**
     * Triggered when a second finger touches anywhere on screen (e.g., pressing
     * to fire with one thumb while swiping to move with the other).
     */
    fun onSecondaryPointerDown(x: Float, y: Float) {
        onFirePress(x, y)
    }

    fun onTouchUp(x: Float, y: Float) {
        if (!pointerActive) return
        // Only evaluate the final ACTION_UP point if no swipe has committed yet
        // (catches ultra-fast 1-sample flicks while ignoring finger peel-off jitter
        // at the end of an already-committed swipe).
        if (!movedPastThreshold) {
            onTouchMove(x, y)
        }
        val shouldFireOnLift = !movedPastThreshold && !firedDuringPress
        pointerActive = false
        firedDuringPress = false
        gestureCommittedDir = DiggerNative.DIR_NONE

        if (shouldFireOnLift) {
            onFirePress(x, y)
        }
    }

    fun onTouchCancel() {
        pointerActive = false
        firedDuringPress = false
        gestureCommittedDir = DiggerNative.DIR_NONE
    }

    fun stopMovement() {
        setDirection(DiggerNative.DIR_NONE)
    }

    fun forceDirection(dirMask: Int) {
        setDirection(dirMask)
    }

    private fun setDirection(dirMask: Int) {
        if (activeDirection != dirMask) {
            activeDirection = dirMask
            onDirectionChanged(dirMask)
        }
    }

    companion object {
        private const val INITIAL_AXIS_RATIO = 1.35f
        private const val TURN_AXIS_RATIO = 1.45f
    }
}
