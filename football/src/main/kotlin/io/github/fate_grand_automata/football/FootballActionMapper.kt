package io.github.fate_grand_automata.football

class FootballActionMapper(
    private val gesturePlanner: ControlGesturePlanner = ControlGesturePlanner(),
    private val minimumActionConfidence: Double = 0.6
) {
    init {
        require(minimumActionConfidence in 0.0..1.0)
    }

    /**
     * Maps a tactical proposal to a detected on-screen control.
     * Missing controls and missing movement directions fail safe to NO_OP.
     */
    fun map(
        intent: ActionIntent,
        detectedControls: List<DetectedControl>,
        joystickDirection: SwipeDirection? = null
    ): TouchCommand {
        if (intent.action == GameAction.WAIT || intent.confidence < minimumActionConfidence) {
            return noOp(ControlTarget.UNKNOWN, "Action is WAIT or below the dispatch confidence threshold")
        }

        val targetAndDirection = when (intent.action) {
            GameAction.CARRY_BALL, GameAction.CHASE_BALL -> ControlTarget.VIRTUAL_JOYSTICK to null
            GameAction.PASS -> ControlTarget.PASS_BUTTON to null
            GameAction.PASS_AND_GO -> ControlTarget.PASS_BUTTON to SwipeDirection.DOWN
            GameAction.LOB_PASS -> ControlTarget.PASS_BUTTON to SwipeDirection.UP
            GameAction.DRIVEN_PASS -> ControlTarget.PASS_BUTTON to SwipeDirection.RIGHT
            GameAction.DRIVEN_LOB_PASS -> ControlTarget.PASS_BUTTON to SwipeDirection.LEFT
            GameAction.THROUGH_BALL -> ControlTarget.THROUGH_BALL_BUTTON to null
            GameAction.THROUGH_LOB, GameAction.TRIGGER_RUN ->
                ControlTarget.THROUGH_BALL_BUTTON to SwipeDirection.UP
            GameAction.LOW_CROSS -> ControlTarget.PASS_BUTTON to SwipeDirection.RIGHT
            GameAction.GROUND_CROSS -> ControlTarget.PASS_BUTTON to SwipeDirection.LEFT
            // FC Mobile reuses the same right-side contextual button:
            // it is labelled CLEAR while defending and SHOOT while attacking.
            GameAction.SHOOT -> ControlTarget.CLEAR_BALL_BUTTON to null
            GameAction.FINESSE_SHOT -> ControlTarget.CLEAR_BALL_BUTTON to SwipeDirection.DOWN
            GameAction.CHIP_SHOT -> ControlTarget.CLEAR_BALL_BUTTON to SwipeDirection.UP
            GameAction.POWER_SHOT -> ControlTarget.CLEAR_BALL_BUTTON to SwipeDirection.RIGHT
            GameAction.FAKE_SHOT -> ControlTarget.CLEAR_BALL_BUTTON to SwipeDirection.LEFT
            GameAction.SPRINT -> ControlTarget.SPRINT_BUTTON to null
            GameAction.SWITCH_PLAYER -> ControlTarget.SWITCH_PLAYER_BUTTON to null
            GameAction.CONTAIN -> ControlTarget.CONTAIN_BUTTON to null
            GameAction.PRESS, GameAction.SECOND_DEFENDER -> ControlTarget.PRESS_BUTTON to null
            GameAction.TACKLE, GameAction.SLIDE_TACKLE -> ControlTarget.TACKLE_BUTTON to null
            GameAction.CLEAR_BALL -> ControlTarget.CLEAR_BALL_BUTTON to null
            GameAction.GK_RUSH, GameAction.WAIT -> ControlTarget.UNKNOWN to null
        }
        var target = targetAndDirection.first
        val requestedDirection = targetAndDirection.second
        var control = detectedControls.firstOrNull { it.target == target }

        val requestedHoldMs = when (intent.action) {
            GameAction.SPRINT -> 450L
            else -> null
        }

        // This user's captured HUD has no persistent joystick glyph. When a carry/chase
        // proposal cannot use a detected joystick, a short sprint hold is the only
        // calibrated movement primitive exposed by the visible HUD.
        if (control == null &&
            target == ControlTarget.VIRTUAL_JOYSTICK &&
            intent.action in setOf(GameAction.CARRY_BALL, GameAction.CHASE_BALL)
        ) {
            target = ControlTarget.SPRINT_BUTTON
            control = detectedControls.firstOrNull { it.target == target }
        }

        control ?: return noOp(target, "Required on-screen control was not detected")

        val planned = gesturePlanner.plan(
            control = control,
            requestedHoldMs = requestedHoldMs
                ?: if (intent.action in setOf(GameAction.CARRY_BALL, GameAction.CHASE_BALL)) 400L else null,
            requestedDirection = requestedDirection,
            joystickDirection = if (target == ControlTarget.VIRTUAL_JOYSTICK) joystickDirection else null
        )
        if (planned.gesture == GestureType.NO_OP) return planned

        return planned.copy(
            confidence = minOf(intent.confidence, planned.confidence),
            reason = "${intent.reason}; ${planned.reason}"
        )
    }

    private fun noOp(target: ControlTarget, reason: String) = TouchCommand(
        target = target,
        gesture = GestureType.NO_OP,
        confidence = 0.0,
        reason = reason
    )
}
