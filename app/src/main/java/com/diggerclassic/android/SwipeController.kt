package com.diggerclassic.android

import kotlin.math.abs

/**
 * Pure fullscreen mobile controller for Classic Digger:
 * - Swipe anywhere (Up / Down / Left / Right) to steer Digger continuously.
 *   Keep dragging and bend your swipe to turn corners seamlessly without lifting.
 * - Press / tap anywhere (single tap, press-and-hold, or second finger while swiping)
 *   to fire — or start/resume from the Title / Paused screens.
 */
class SwipeController(
    private val thresholdPx: Float,
    private val reanchorPx: Float = thresholdPx * 1.15f,
    private val onDirectionChanged: (Int) -> Unit,
    private val onFirePress: () -> Unit
) {
    var activeDirection: Int = DiggerNative.DIR_NONE
        private set

    private var pointerActive = false
    private var anchorX = 0f
    private var anchorY = 0f
    private var movedPastThreshold = false
    private var firedDuringPress = false

    fun onTouchDown(x: Float, y: Float) {
        pointerActive = true
        anchorX = x
        anchorY = y
        movedPastThreshold = false
        firedDuringPress = false
    }

    fun onTouchMove(x: Float, y: Float) {
        if (!pointerActive) {
            onTouchDown(x, y)
            return
        }

        val dx = x - anchorX
        val dy = y - anchorY
        val absDx = abs(dx)
        val absDy = abs(dy)
        val maxDelta = maxOf(absDx, absDy)

        if (maxDelta < thresholdPx) {
            return
        }

        movedPastThreshold = true
        val newDir = if (absDx >= absDy) {
            if (dx > 0f) DiggerNative.DIR_RIGHT else DiggerNative.DIR_LEFT
        } else {
            if (dy > 0f) DiggerNative.DIR_DOWN else DiggerNative.DIR_UP
        }

        if (newDir != activeDirection) {
            setDirection(newDir)
            anchorX = x
            anchorY = y
        } else if (maxDelta >= reanchorPx) {
            // Slide anchor forward so reversing or turning 90 degrees responds immediately
            anchorX = x
            anchorY = y
        }
    }

    /**
     * Triggered if the user holds a finger stationary briefly without swiping:
     * fires immediately on press without waiting for finger lift.
     */
    fun onStationaryHold() {
        if (pointerActive && !movedPastThreshold && !firedDuringPress) {
            firedDuringPress = true
            onFirePress()
        }
    }

    /**
     * Triggered when a second finger touches anywhere on screen (e.g., pressing
     * to fire with one thumb while swiping to move with the other).
     */
    fun onSecondaryPointerDown() {
        onFirePress()
    }

    fun onTouchUp(x: Float, y: Float) {
        if (!pointerActive) return
        // Final check in case a fast flick crossed threshold right on ACTION_UP
        onTouchMove(x, y)
        val shouldFireOnLift = !movedPastThreshold && !firedDuringPress
        pointerActive = false
        firedDuringPress = false

        if (shouldFireOnLift) {
            onFirePress()
        }
    }

    fun onTouchCancel() {
        pointerActive = false
        firedDuringPress = false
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
}
