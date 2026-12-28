package com.diggerclassic.android

import kotlin.math.abs

/**
 * Mobile swipe & continuous drag steering controller for Classic Digger.
 *
 * Supports two modes:
 * - SWIPE_LATCH (default): swiping in any cardinal direction (Up, Down, Left, Right)
 *   latches movement in that direction so Digger glides smoothly and turns seamlessly
 *   at the next grid alignment. Dragging continuously bends direction immediately without
 *   lifting your finger; tapping stops/fires or starts from the title screen.
 * - HOLD_DRAG: Digger moves in the swiped/dragged direction only while your finger
 *   is held on screen and stops immediately upon lift.
 */
class SwipeController(
    private val thresholdPx: Float,
    private val reanchorPx: Float = thresholdPx * 1.15f,
    private val onDirectionChanged: (Int) -> Unit,
    private val onTap: () -> Unit
) {
    enum class Mode {
        SWIPE_LATCH,
        HOLD_DRAG
    }

    var mode: Mode = Mode.SWIPE_LATCH
        set(value) {
            field = value
            if (value == Mode.HOLD_DRAG && !pointerActive) {
                setDirection(DiggerNative.DIR_NONE)
            }
        }

    var activeDirection: Int = DiggerNative.DIR_NONE
        private set

    private var pointerActive = false
    private var anchorX = 0f
    private var anchorY = 0f
    private var movedPastThreshold = false

    fun onTouchDown(x: Float, y: Float) {
        pointerActive = true
        anchorX = x
        anchorY = y
        movedPastThreshold = false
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
            // Slide anchor forward along the current drag so reversing or turning 90 degrees
            // responds immediately without having to backtrack across the entire screen.
            anchorX = x
            anchorY = y
        }
    }

    fun onTouchUp(x: Float, y: Float) {
        if (!pointerActive) return
        // Final check in case a fast flick crossed threshold right on ACTION_UP
        onTouchMove(x, y)
        val wasTap = !movedPastThreshold
        pointerActive = false

        if (wasTap) {
            onTap()
        } else if (mode == Mode.HOLD_DRAG) {
            setDirection(DiggerNative.DIR_NONE)
        }
    }

    fun onTouchCancel() {
        pointerActive = false
        if (mode == Mode.HOLD_DRAG) {
            setDirection(DiggerNative.DIR_NONE)
        }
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
