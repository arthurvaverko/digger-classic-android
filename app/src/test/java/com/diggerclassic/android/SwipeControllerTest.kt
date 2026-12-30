package com.diggerclassic.android

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeControllerTest {

    @Test
    fun swipeAllFourDirectionsSteersWithoutFiring() {
        val emitted = mutableListOf<Int>()
        val feedback = mutableListOf<Int>()
        var fires = 0
        val ctrl = SwipeController(
            thresholdPx = 24f,
            onDirectionChanged = { emitted.add(it) },
            onSwipeFeedback = { dir, _, _ -> feedback.add(dir) },
            onFirePress = { _, _ -> fires++ }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(135f, 102f)
        ctrl.onTouchUp(135f, 102f)
        assertEquals(DiggerNative.DIR_RIGHT, ctrl.activeDirection)

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(102f, 65f)
        ctrl.onTouchUp(102f, 65f)
        assertEquals(DiggerNative.DIR_UP, ctrl.activeDirection)

        ctrl.onTouchDown(200f, 100f)
        ctrl.onTouchMove(165f, 104f)
        ctrl.onTouchUp(165f, 104f)
        assertEquals(DiggerNative.DIR_LEFT, ctrl.activeDirection)

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(98f, 138f)
        ctrl.onTouchUp(98f, 138f)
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
        assertEquals(emitted, feedback)
    }

    @Test
    fun peakTrackingEnablesZeroDeadzoneInstantReversal() {
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 24f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { _, _ -> }
        )

        // Drag far right to x=350, then pull back left by just 25px -> reverses immediately!
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(130f, 100f) // RIGHT
        ctrl.onTouchMove(250f, 100f) // continue RIGHT (peak anchor slides to 250)
        ctrl.onTouchMove(350f, 100f) // continue RIGHT (peak anchor slides to 350)
        ctrl.onTouchMove(325f, 100f) // pull left just 25px (>24px threshold) -> LEFT immediately!
        ctrl.onTouchMove(325f, 70f)  // bend up just 30px -> UP immediately!
        ctrl.onTouchUp(325f, 70f)

        assertEquals(
            listOf(
                DiggerNative.DIR_RIGHT,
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
            thresholdPx = 30f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { _, _ -> fires++ }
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
            thresholdPx = 24f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { _, _ -> fires++ }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(135f, 100f) // Swiping RIGHT
        ctrl.onSecondaryPointerDown(600f, 200f) // Second finger presses to fire mid-swipe!
        ctrl.onTouchUp(135f, 100f)

        assertEquals(listOf(DiggerNative.DIR_RIGHT), emitted)
        assertEquals(1, fires)
    }

    @Test
    fun reaffirmingSameDirectionStillEmitsSwipeFeedback() {
        val dirChanges = mutableListOf<Int>()
        val feedbacks = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 24f,
            onDirectionChanged = { dirChanges.add(it) },
            onSwipeFeedback = { d, _, _ -> feedbacks.add(d) },
            onFirePress = { _, _ -> }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(135f, 100f)
        ctrl.onTouchUp(135f, 100f)

        // Swipe RIGHT again
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(135f, 100f)
        ctrl.onTouchUp(135f, 100f)

        assertEquals(listOf(DiggerNative.DIR_RIGHT), dirChanges)
        assertEquals(listOf(DiggerNative.DIR_RIGHT, DiggerNative.DIR_RIGHT), feedbacks)
    }
}
