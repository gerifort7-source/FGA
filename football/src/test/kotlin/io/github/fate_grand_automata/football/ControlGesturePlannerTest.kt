package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals

class ControlGesturePlannerTest {
    private val planner = ControlGesturePlanner()

    @Test
    fun arrowMarkerAloneDoesNotTriggerSwipe() {
        val control = DetectedControl(
            target = ControlTarget.SKILL_BUTTON,
            centerX = 0.8,
            centerY = 0.7,
            width = 0.1,
            height = 0.1,
            directionalHint = DirectionalHint(SwipeDirection.UP_RIGHT, 0.92)
        )

        assertEquals(GestureType.TAP, planner.plan(control).gesture)
    }

    @Test
    fun explicitDirectionalIntentProducesSwipe() {
        val control = DetectedControl(
            target = ControlTarget.PASS_BUTTON,
            centerX = 0.7,
            centerY = 0.8,
            width = 0.1,
            height = 0.1,
            directionalHint = DirectionalHint(SwipeDirection.LEFT, 0.4),
            directionalHints = mapOf(SwipeDirection.UP to 0.92)
        )

        val command = planner.plan(control, requestedDirection = SwipeDirection.UP)
        assertEquals(GestureType.SWIPE, command.gesture)
        assertEquals(SwipeDirection.UP, command.direction)
    }
    @Test
    fun explicitDirectionWorksOnShootControlWithoutArrowTemplates() {
        val control = DetectedControl(
            target = ControlTarget.CLEAR_BALL_BUTTON,
            centerX = 0.88,
            centerY = 0.6,
            width = 0.08,
            height = 0.16
        )

        val command = planner.plan(control, requestedDirection = SwipeDirection.RIGHT)

        assertEquals(GestureType.SWIPE, command.gesture)
        assertEquals(SwipeDirection.RIGHT, command.direction)
    }

    @Test
    fun requestedDirectionWithoutMatchingArrowFailsSafe() {
        val control = DetectedControl(
            target = ControlTarget.PASS_BUTTON,
            centerX = 0.7,
            centerY = 0.8,
            width = 0.1,
            height = 0.1,
            directionalHints = mapOf(SwipeDirection.LEFT to 0.92)
        )

        assertEquals(
            GestureType.NO_OP,
            planner.plan(control, requestedDirection = SwipeDirection.UP).gesture
        )
    }

    @Test
    fun weakArrowHintFallsBackToTap() {
        val control = DetectedControl(
            target = ControlTarget.PASS_BUTTON,
            centerX = 0.7,
            centerY = 0.8,
            width = 0.1,
            height = 0.1,
            directionalHint = DirectionalHint(SwipeDirection.LEFT, 0.4)
        )

        assertEquals(GestureType.TAP, planner.plan(control).gesture)
    }

    @Test
    fun joystickUsesContinuousMoveCommand() {
        val control = DetectedControl(
            target = ControlTarget.VIRTUAL_JOYSTICK,
            centerX = 0.15,
            centerY = 0.75,
            width = 0.25,
            height = 0.3
        )

        val command = planner.plan(control, joystickDirection = SwipeDirection.UP_RIGHT)

        assertEquals(GestureType.JOYSTICK_MOVE, command.gesture)
        assertEquals(SwipeDirection.UP_RIGHT, command.direction)
    }

    @Test
    fun joystickArrowRemainsJoystickMovement() {
        val control = DetectedControl(
            target = ControlTarget.VIRTUAL_JOYSTICK,
            centerX = 0.15,
            centerY = 0.75,
            width = 0.25,
            height = 0.3,
            directionalHint = DirectionalHint(SwipeDirection.LEFT, 0.9)
        )

        val command = planner.plan(control)

        assertEquals(GestureType.JOYSTICK_MOVE, command.gesture)
        assertEquals(SwipeDirection.LEFT, command.direction)
    }

    @Test
    fun joystickWithoutDirectionFailsSafe() {
        val control = DetectedControl(
            target = ControlTarget.VIRTUAL_JOYSTICK,
            centerX = 0.15,
            centerY = 0.75,
            width = 0.25,
            height = 0.3
        )

        assertEquals(GestureType.NO_OP, planner.plan(control).gesture)
    }

    @Test
    fun invalidHoldDurationFailsSafe() {
        val control = DetectedControl(
            target = ControlTarget.SPRINT_BUTTON,
            centerX = 0.9,
            centerY = 0.8,
            width = 0.1,
            height = 0.1
        )

        assertEquals(GestureType.NO_OP, planner.plan(control, requestedHoldMs = 0).gesture)
        assertEquals(GestureType.NO_OP, planner.plan(control, requestedHoldMs = 60_001).gesture)
    }

    @Test
    fun requestedHoldProducesHoldCommand() {
        val control = DetectedControl(
            target = ControlTarget.SPRINT_BUTTON,
            centerX = 0.9,
            centerY = 0.8,
            width = 0.1,
            height = 0.1
        )

        val command = planner.plan(control, requestedHoldMs = 450)

        assertEquals(GestureType.HOLD, command.gesture)
        assertEquals(450L, command.holdDurationMs)
    }
}
