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
        joystickDirection: SwipeDirection? = null,
        autoPlayEnabled: Boolean = false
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
            // Never infer that the visible CLEAR button is also SHOOT.
            // A dedicated SHOOT_BUTTON template must be calibrated before shot gestures are sent.
            GameAction.SHOOT -> ControlTarget.SHOOT_BUTTON to null
            GameAction.FINESSE_SHOT -> ControlTarget.SHOOT_BUTTON to SwipeDirection.DOWN
            GameAction.CHIP_SHOT -> ControlTarget.SHOOT_BUTTON to SwipeDirection.UP
            GameAction.POWER_SHOT -> ControlTarget.SHOOT_BUTTON to SwipeDirection.RIGHT
            GameAction.FAKE_SHOT -> ControlTarget.SHOOT_BUTTON to SwipeDirection.LEFT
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

        if (control == null &&
            target == ControlTarget.VIRTUAL_JOYSTICK &&
            intent.action in setOf(GameAction.CARRY_BALL, GameAction.CHASE_BALL)
        ) {
            val reason = if (autoPlayEnabled) {
                "FC Mobile Auto Play is active; let the game AI move the active player"
            } else {
                "No joystick was detected; enable FC Mobile Auto Play or calibrate the joystick"
            }
            return noOp(target, reason)
        }

        control ?: return noOp(target, "Required on-screen control was not detected")

        val planned = gesturePlanner.plan(
            control = control,
            requestedHoldMs = requestedHoldMs,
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
