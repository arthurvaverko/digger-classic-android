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
            thresholdPx = 36f,
            onDirectionChanged = { emitted.add(it) },
            onSwipeFeedback = { dir, _, _ -> feedback.add(dir) },
            onFirePress = { _, _ -> fires++ }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(145f, 104f)
        ctrl.onTouchUp(145f, 104f)
        assertEquals(DiggerNative.DIR_RIGHT, ctrl.activeDirection)

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(104f, 55f)
        ctrl.onTouchUp(104f, 55f)
        assertEquals(DiggerNative.DIR_UP, ctrl.activeDirection)

        ctrl.onTouchDown(200f, 100f)
        ctrl.onTouchMove(155f, 104f)
        ctrl.onTouchUp(155f, 104f)
        assertEquals(DiggerNative.DIR_LEFT, ctrl.activeDirection)

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(96f, 145f)
        ctrl.onTouchUp(96f, 145f)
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
    fun curvedLeftThumbArcDoesNotMisclassifyAsUp() {
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 36f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { _, _ -> }
        )

        // Realistic 18-degree curved thumb swipe LEFT across 200px (with 65px upward arc)
        ctrl.onTouchDown(500f, 300f)
        ctrl.onTouchMove(460f, 288f)
        ctrl.onTouchMove(420f, 275f)
        ctrl.onTouchMove(380f, 262f)
        ctrl.onTouchMove(340f, 249f)
        ctrl.onTouchMove(300f, 235f)
        // Plus slight upward thumb peel-off jump on ACTION_UP
        ctrl.onTouchUp(295f, 190f)

        assertEquals(listOf(DiggerNative.DIR_LEFT), emitted)
        assertEquals(DiggerNative.DIR_LEFT, ctrl.activeDirection)
    }

    @Test
    fun curvedUpThumbArcDoesNotMisclassifyAsLeft() {
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 36f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { _, _ -> }
        )

        // Realistic 18-degree curved thumb swipe UP across 200px (with 65px leftward arc)
        ctrl.onTouchDown(400f, 500f)
        ctrl.onTouchMove(388f, 460f)
        ctrl.onTouchMove(375f, 420f)
        ctrl.onTouchMove(362f, 380f)
        ctrl.onTouchMove(349f, 340f)
        ctrl.onTouchMove(335f, 300f)
        // Plus slight leftward thumb peel-off jump on ACTION_UP
        ctrl.onTouchUp(290f, 295f)

        assertEquals(listOf(DiggerNative.DIR_UP), emitted)
        assertEquals(DiggerNative.DIR_UP, ctrl.activeDirection)
    }

    @Test
    fun genuineContinuousReversalAndCornerTurnStillTriggerCleanly() {
        val emitted = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 36f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { _, _ -> }
        )

        // Drag far right to x=350, then reverse left cleanly, then bend up cleanly
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(145f, 100f) // RIGHT
        ctrl.onTouchMove(250f, 100f) // continue RIGHT (anchor slides to 250, 100)
        ctrl.onTouchMove(350f, 100f) // continue RIGHT (anchor slides to 350, 100)
        ctrl.onTouchMove(320f, 100f) // start reversing left (30px < 48.6px turn threshold)
        ctrl.onTouchMove(295f, 100f) // 55px left from turnaround -> LEFT!
        ctrl.onTouchMove(295f, 40f)  // 60px up -> UP!
        ctrl.onTouchUp(295f, 40f)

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
            thresholdPx = 36f,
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
            thresholdPx = 36f,
            onDirectionChanged = { emitted.add(it) },
            onFirePress = { _, _ -> fires++ }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(145f, 100f) // Swiping RIGHT
        ctrl.onSecondaryPointerDown(600f, 200f) // Second finger presses to fire mid-swipe!
        ctrl.onTouchUp(145f, 100f)

        assertEquals(listOf(DiggerNative.DIR_RIGHT), emitted)
        assertEquals(1, fires)
    }

    @Test
    fun reaffirmingSameDirectionStillEmitsSwipeFeedback() {
        val dirChanges = mutableListOf<Int>()
        val feedbacks = mutableListOf<Int>()
        val ctrl = SwipeController(
            thresholdPx = 36f,
            onDirectionChanged = { dirChanges.add(it) },
            onSwipeFeedback = { d, _, _ -> feedbacks.add(d) },
            onFirePress = { _, _ -> }
        )

        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(145f, 100f)
        ctrl.onTouchUp(145f, 100f)

        // Swipe RIGHT again
        ctrl.onTouchDown(100f, 100f)
        ctrl.onTouchMove(145f, 100f)
        ctrl.onTouchUp(145f, 100f)

        assertEquals(listOf(DiggerNative.DIR_RIGHT), dirChanges)
        assertEquals(listOf(DiggerNative.DIR_RIGHT, DiggerNative.DIR_RIGHT), feedbacks)
    }
}
