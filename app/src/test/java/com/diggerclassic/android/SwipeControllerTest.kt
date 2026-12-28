package com.diggerclassic.android

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeControllerTest {

    @Test
    fun swipeAllFourDirectionsInLatchMode() {
        val emitted = mutableListOf<Int>()
        var taps = 0
        val ctrl = SwipeController(
            thresholdPx = 40f,
            onDirectionChanged = { emitted.add(it) },
            onTap = { taps++ }
        )

        // Swipe right -> latches RIGHT even after finger lift
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(160f, 105f)
        ctrl.onTouchUp(160f, 105f)
        assertEquals(DiggerNative.DIR_RIGHT, ctrl.activeDirection)
        assertEquals(0, taps)

        // Swipe up -> latches UP
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(102f, 40f)
        ctrl.onTouchUp(102f, 40f)
        assertEquals(DiggerNative.DIR_UP, ctrl.activeDirection)

        // Swipe left -> latches LEFT
        ctrl.onTouchDown(200f, 100f)
        ctrl.onTouchMove(140f, 108f)
        ctrl.onTouchUp(140f, 108f)
        assertEquals(DiggerNative.DIR_LEFT, ctrl.activeDirection)

        // Swipe down -> latches DOWN
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(95f, 165f)
        ctrl.onTouchUp(95f, 165f)
        assertEquals(DiggerNative.DIR_DOWN, ctrl.activeDirection)

        assertEquals(
            listOf(
                DiggerNative.DIR_RIGHT,
                DiggerNative.DIR_UP,
                DiggerNative.DIR_LEFT,
                DiggerNative.DIR_DOWN
            ),
            emitted
        )
    }

    @Test
    fun continuousDragTurnsWithoutLiftingFinger() {
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 30f,
            onDirectionChanged = { emitted.add(it) },
            onTap = {}
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(140f, 100f) // RIGHT
        ctrl.onTouchMove(190f, 100f) // continue RIGHT (re-anchors)
        ctrl.onTouchMove(190f, 140f) // turn DOWN immediately
        ctrl.onTouchMove(150f, 140f) // turn LEFT immediately
        ctrl.onTouchMove(150f, 95f)  // turn UP immediately
        ctrl.onTouchUp(150f, 95f)

        assertEquals(
            listOf(
                DiggerNative.DIR_RIGHT,
                DiggerNative.DIR_DOWN,
                DiggerNative.DIR_LEFT,
                DiggerNative.DIR_UP
            ),
            emitted
        )
    }

    @Test
    fun holdDragModeStopsOnFingerLift() {
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 30f,
            onDirectionChanged = { emitted.add(it) },
            onTap = {}
        )
        ctrl.mode = SwipeController.Mode.HOLD_DRAG

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(145f, 100f)
        assertEquals(DiggerNative.DIR_RIGHT, ctrl.activeDirection)
        ctrl.onTouchUp(145f, 100f)
        assertEquals(DiggerNative.DIR_NONE, ctrl.activeDirection)

        assertEquals(listOf(DiggerNative.DIR_RIGHT, DiggerNative.DIR_NONE), emitted)
    }

    @Test
    fun smallMovementRegistersAsTap() {
        var taps = 0
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 40f,
            onDirectionChanged = { emitted.add(it) },
            onTap = { taps++ }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(110f, 108f)
        ctrl.onTouchUp(112f, 106f)

        assertEquals(1, taps)
        assertEquals(emptyList<Int>(), emitted)
    }
}
