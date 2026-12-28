package com.diggerclassic.android

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeControllerTest {

    @Test
    fun swipeAllFourDirectionsSteersWithoutFiring() {
        val emitted = mutableListOf<Int>()
        var fires = 0
        val ctrl = SwipeController(
            thresholdPx = 40f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { fires++ }
        )

        // Swipe right -> latches RIGHT even after finger lift
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(160f, 105f)
        ctrl.onTouchUp(160f, 105f)
        assertEquals(DiggerNative.DIR_RIGHT, ctrl.activeDirection)
        assertEquals(0, fires)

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

        assertEquals(0, fires)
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
        var fires = 0
        val ctrl = SwipeController(
            thresholdPx = 30f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { fires++ }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(140f, 100f) // RIGHT
        ctrl.onTouchMove(190f, 100f) // continue RIGHT (re-anchors)
        ctrl.onTouchMove(190f, 140f) // turn DOWN immediately
        ctrl.onTouchMove(150f, 140f) // turn LEFT immediately
        ctrl.onTouchMove(150f, 95f)  // turn UP immediately
        ctrl.onTouchUp(150f, 95f)

        assertEquals(0, fires)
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
    fun pressTapAndStationaryHoldFireWithoutDoubleFiring() {
        var fires = 0
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 40f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { fires++ }
        )

        // Quick tap fires once on lift
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(108f, 106f)
        ctrl.onTouchUp(110f, 105f)
        assertEquals(1, fires)

        // Stationary press-hold fires immediately and does not double-fire on lift
        ctrl.onTouchDown(200f, 200f)
        ctrl.onStationaryHold()
        assertEquals(2, fires)
        ctrl.onTouchUp(200f, 200f)
        assertEquals(2, fires)

        assertEquals(emptyList<Int>(), emitted)
    }

    @Test
    fun secondaryFingerPressFiresImmediatelyWhileSwiping() {
        var fires = 0
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 30f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { fires++ }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(150f, 100f) // Swiping RIGHT
        ctrl.onSecondaryPointerDown() // Second finger presses to fire mid-swipe!
        ctrl.onTouchUp(150f, 100f)

        assertEquals(listOf(DiggerNative.DIR_RIGHT), emitted)
        assertEquals(1, fires)
    }
}
