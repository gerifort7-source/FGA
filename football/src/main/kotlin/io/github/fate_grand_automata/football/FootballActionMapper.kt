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

        val target = when (intent.action) {
            GameAction.CARRY_BALL, GameAction.CHASE_BALL -> ControlTarget.VIRTUAL_JOYSTICK
            GameAction.PASS -> ControlTarget.PASS_BUTTON
            GameAction.THROUGH_BALL -> ControlTarget.THROUGH_BALL_BUTTON
            GameAction.SHOOT -> ControlTarget.SHOOT_BUTTON
            GameAction.SPRINT -> ControlTarget.SPRINT_BUTTON
            GameAction.SWITCH_PLAYER -> ControlTarget.SWITCH_PLAYER_BUTTON
            GameAction.CONTAIN -> ControlTarget.CONTAIN_BUTTON
            GameAction.PRESS -> ControlTarget.PRESS_BUTTON
            GameAction.TACKLE -> ControlTarget.TACKLE_BUTTON
            GameAction.CLEAR_BALL -> ControlTarget.CLEAR_BALL_BUTTON
            GameAction.WAIT -> ControlTarget.UNKNOWN
        }

        val control = detectedControls.firstOrNull { it.target == target }
            ?: return noOp(target, "Required on-screen control was not detected")

        val planned = gesturePlanner.plan(
            control = control,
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
