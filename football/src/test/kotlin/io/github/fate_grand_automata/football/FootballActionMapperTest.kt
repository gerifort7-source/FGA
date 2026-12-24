package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals

class FootballActionMapperTest {
    private val mapper = FootballActionMapper()

    @Test
    fun passActionMapsToDetectedPassButton() {
        val command = mapper.map(
            intent = ActionIntent(GameAction.PASS, 0.9, "Teammate is open"),
            detectedControls = listOf(
                DetectedControl(ControlTarget.PASS_BUTTON, 0.8, 0.8, 0.1, 0.1)
            )
        )

        assertEquals(ControlTarget.PASS_BUTTON, command.target)
        assertEquals(GestureType.TAP, command.gesture)
    }

    @Test
    fun finesseShotMapsToDownwardSwipeOnContextualButton() {
        val command = mapper.map(
            intent = ActionIntent(GameAction.FINESSE_SHOT, 0.9, "Curled shot selected"),
            detectedControls = listOf(
                DetectedControl(
                    ControlTarget.CLEAR_BALL_BUTTON, 0.85, 0.8, 0.1, 0.1,
                    directionalHints = mapOf(SwipeDirection.DOWN to 0.94)
                )
            )
        )

        assertEquals(ControlTarget.CLEAR_BALL_BUTTON, command.target)
        assertEquals(GestureType.SWIPE, command.gesture)
        assertEquals(SwipeDirection.DOWN, command.direction)
    }

    @Test
    fun lobPassMapsToUpwardSwipeOnPassButton() {
        val command = mapper.map(
            intent = ActionIntent(GameAction.LOB_PASS, 0.9, "Lob pass selected"),
            detectedControls = listOf(
                DetectedControl(
                    ControlTarget.PASS_BUTTON, 0.85, 0.8, 0.1, 0.1,
                    directionalHints = mapOf(SwipeDirection.UP to 0.92)
                )
            )
        )

        assertEquals(GestureType.SWIPE, command.gesture)
        assertEquals(SwipeDirection.UP, command.direction)
    }

    @Test
    fun missingButtonDoesNotGuessCoordinates() {
        val command = mapper.map(
            intent = ActionIntent(GameAction.SHOOT, 0.9, "Shot available"),
            detectedControls = emptyList()
        )

        assertEquals(GestureType.NO_OP, command.gesture)
        assertEquals(ControlTarget.CLEAR_BALL_BUTTON, command.target)
    }

    @Test
    fun standardShotUsesContextualButtonTap() {
        val command = mapper.map(
            ActionIntent(GameAction.SHOOT, 0.9, "Standard shot"),
            listOf(DetectedControl(ControlTarget.CLEAR_BALL_BUTTON, 0.85, 0.8, 0.1, 0.1))
        )

        assertEquals(ControlTarget.CLEAR_BALL_BUTTON, command.target)
        assertEquals(GestureType.TAP, command.gesture)
    }

    @Test
    fun chipShotUsesUpwardSwipeOnContextualButton() {
        val command = mapper.map(
            ActionIntent(GameAction.CHIP_SHOT, 0.9, "Chip shot"),
            listOf(DetectedControl(ControlTarget.CLEAR_BALL_BUTTON, 0.85, 0.8, 0.1, 0.1))
        )

        assertEquals(GestureType.SWIPE, command.gesture)
        assertEquals(SwipeDirection.UP, command.direction)
    }

    @Test
    fun powerShotUsesRightwardSwipeOnContextualButton() {
        val command = mapper.map(
            ActionIntent(GameAction.POWER_SHOT, 0.9, "Power shot"),
            listOf(DetectedControl(ControlTarget.CLEAR_BALL_BUTTON, 0.85, 0.8, 0.1, 0.1))
        )

        assertEquals(ControlTarget.CLEAR_BALL_BUTTON, command.target)
        assertEquals(GestureType.SWIPE, command.gesture)
        assertEquals(SwipeDirection.RIGHT, command.direction)
    }

    @Test
    fun fakeShotRemainsSeparateFeintAction() {
        val command = mapper.map(
            ActionIntent(GameAction.FAKE_SHOT, 0.9, "Fake shot feint"),
            listOf(DetectedControl(ControlTarget.CLEAR_BALL_BUTTON, 0.85, 0.8, 0.1, 0.1))
        )

        assertEquals(GestureType.SWIPE, command.gesture)
        assertEquals(SwipeDirection.LEFT, command.direction)
    }

    @Test
    fun defensiveClearUsesSameContextualButton() {
        val command = mapper.map(
            ActionIntent(GameAction.CLEAR_BALL, 0.9, "Clear danger"),
            listOf(DetectedControl(ControlTarget.CLEAR_BALL_BUTTON, 0.85, 0.8, 0.1, 0.1))
        )

        assertEquals(ControlTarget.CLEAR_BALL_BUTTON, command.target)
        assertEquals(GestureType.TAP, command.gesture)
    }

    @Test
    fun chaseBallRequiresJoystickDirection() {
        val joystick = DetectedControl(
            ControlTarget.VIRTUAL_JOYSTICK, 0.15, 0.8, 0.25, 0.3
        )

        val missingDirection = mapper.map(
            ActionIntent(GameAction.CHASE_BALL, 0.9, "Loose ball"),
            listOf(joystick)
        )
        val withDirection = mapper.map(
            ActionIntent(GameAction.CHASE_BALL, 0.9, "Loose ball"),
            listOf(joystick),
            joystickDirection = SwipeDirection.UP_RIGHT
        )

        assertEquals(GestureType.NO_OP, missingDirection.gesture)
        assertEquals(GestureType.JOYSTICK_MOVE, withDirection.gesture)
        assertEquals(SwipeDirection.UP_RIGHT, withDirection.direction)
    }

    @Test
    fun carryBallFallsBackToCalibratedSprintHoldWhenJoystickIsAbsent() {
        val command = mapper.map(
            ActionIntent(GameAction.CARRY_BALL, 0.9, "Move forward"),
            listOf(
                DetectedControl(ControlTarget.SPRINT_BUTTON, 0.9, 0.8, 0.1, 0.1)
            )
        )

        assertEquals(ControlTarget.SPRINT_BUTTON, command.target)
        assertEquals(GestureType.HOLD, command.gesture)
        assertEquals(400L, command.holdDurationMs)
    }

    @Test
    fun lowConfidenceActionDoesNotDispatch() {
        val command = mapper.map(
            intent = ActionIntent(GameAction.PASS, 0.4, "Uncertain"),
            detectedControls = listOf(
                DetectedControl(ControlTarget.PASS_BUTTON, 0.8, 0.8, 0.1, 0.1)
            )
        )

        assertEquals(GestureType.NO_OP, command.gesture)
    }
}
