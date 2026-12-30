package com.diggerclassic.android

import kotlin.math.abs

/**
 * Low-latency fullscreen mobile controller for Classic Digger:
 * - Swipe anywhere (Up / Down / Left / Right) to steer Digger continuously.
 * - Peak-tracking anchor slides along your active drag so reversing or turning 90°
 *   triggers immediately after just [thresholdPx] with zero backtrack dead-zone.
 * - Press / tap anywhere (quick tap, brief hold, or second finger while swiping)
 *   to fire — or start/resume from the Title / Paused screens.
 */
class SwipeController(
    private val thresholdPx: Float,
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

        lastX = x
        lastY = y

        // If we already committed a direction in this drag, advance the peak anchor
        // along the active axis so reversing or turning 90° has ZERO backtrack dead-zone.
        if (gestureCommittedDir != DiggerNative.DIR_NONE) {
            when (gestureCommittedDir) {
                DiggerNative.DIR_RIGHT -> if (x > anchorX) anchorX = x
                DiggerNative.DIR_LEFT -> if (x < anchorX) anchorX = x
                DiggerNative.DIR_DOWN -> if (y > anchorY) anchorY = y
                DiggerNative.DIR_UP -> if (y < anchorY) anchorY = y
            }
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

        if (newDir != gestureCommittedDir) {
            gestureCommittedDir = newDir
            anchorX = x
            anchorY = y
            setDirection(newDir)
            onSwipeFeedback(newDir, x, y)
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
        // Final check in case a fast flick crossed threshold right on ACTION_UP
        onTouchMove(x, y)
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
}
