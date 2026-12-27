package io.github.fate_grand_automata.football

/**
 * Semantic input primitives. Vision identifies the control and its direction;
 * the Android adapter later converts these commands into calibrated coordinates.
 */
enum class ControlTarget {
    VIRTUAL_JOYSTICK,
    PASS_BUTTON,
    THROUGH_BALL_BUTTON,
    SHOOT_BUTTON,
    SPRINT_BUTTON,
    SKILL_BUTTON,
    SWITCH_PLAYER_BUTTON,
    TACKLE_BUTTON,
    CONTAIN_BUTTON,
    PRESS_BUTTON,
    CLEAR_BALL_BUTTON,
    UNKNOWN
}

enum class GestureType {
    TAP,
    HOLD,
    SWIPE,
    JOYSTICK_MOVE,
    NO_OP
}

enum class SwipeDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
    UP_LEFT,
    UP_RIGHT,
    DOWN_LEFT,
    DOWN_RIGHT
}

data class DirectionalHint(
    val direction: SwipeDirection,
    val confidence: Double
) {
    init {
        require(confidence in 0.0..1.0) { "confidence must be in [0, 1]" }
    }
}

/**
 * A button with a directional arrow is not treated as a plain tap:
 * a sufficiently confident arrow hint becomes a directional swipe.
 */
data class DetectedControl(
    val target: ControlTarget,
    val centerX: Double,
    val centerY: Double,
    val width: Double,
    val height: Double,
    val directionalHint: DirectionalHint? = null,
    val directionalHints: Map<SwipeDirection, Double> = emptyMap()
) {
    init {
        require(centerX in 0.0..1.0 && centerY in 0.0..1.0) {
            "Control center must use normalized screen coordinates"
        }
        require(width in 0.0..1.0 && height in 0.0..1.0) {
            "Control size must use normalized screen dimensions"
        }
        require(directionalHints.values.all { it in 0.0..1.0 }) {
            "Directional hint confidence must be in [0, 1]"
        }
    }
}

data class TouchCommand(
    val target: ControlTarget,
    val gesture: GestureType,
    val direction: SwipeDirection? = null,
    val holdDurationMs: Long? = null,
    val confidence: Double,
    val reason: String
) {
    init {
        require(confidence in 0.0..1.0)
        require((gesture == GestureType.SWIPE || gesture == GestureType.JOYSTICK_MOVE) == (direction != null)) {
            "SWIPE and JOYSTICK_MOVE commands must have a direction"
        }
        require(holdDurationMs == null || holdDurationMs in 1L..60_000L)
        require(gesture == GestureType.HOLD || holdDurationMs == null) {
            "Hold duration is valid only for HOLD commands"
        }
    }
}

class ControlGesturePlanner(
    private val minimumArrowConfidence: Double = 0.7
) {
    init {
        require(minimumArrowConfidence in 0.0..1.0)
    }

    fun plan(
        control: DetectedControl,
        requestedHoldMs: Long? = null,
        requestedDirection: SwipeDirection? = null,
        joystickDirection: SwipeDirection? = null
    ): TouchCommand {
        if (control.target == ControlTarget.UNKNOWN) {
            return TouchCommand(
                ControlTarget.UNKNOWN, GestureType.NO_OP,
                confidence = 0.0, reason = "Unknown control; do not infer coordinates"
            )
        }

        val hint = control.directionalHint
        if (control.target != ControlTarget.VIRTUAL_JOYSTICK && requestedDirection != null) {
            val arrowConfidence = control.directionalHints[requestedDirection]
                ?: control.directionalHint
                    ?.takeIf { it.direction == requestedDirection }
                    ?.confidence
            // Some controls (notably the contextual SHOOT/CLEAR button) have fixed,
            // documented swipe semantics but no visible directional arrows. If a
            // profile supplies arrow templates, require the requested arrow; otherwise
            // trust only the explicit tactical action selected by the decision layer.
            if (control.directionalHints.isNotEmpty() &&
                (arrowConfidence == null || arrowConfidence < minimumArrowConfidence)
            ) {
                return TouchCommand(
                    control.target,
                    GestureType.NO_OP,
                    confidence = 0.0,
                    reason = "The requested swipe direction is not visible on this control"
                )
            }
            return TouchCommand(
                control.target,
                GestureType.SWIPE,
                direction = requestedDirection,
                confidence = arrowConfidence ?: 0.78,
                reason = if (arrowConfidence != null) {
                    "Requested direction is confirmed by the visible arrow"
                } else {
                    "Explicit action uses the configured directional gesture"
                }
            )
        }

        if (control.target == ControlTarget.VIRTUAL_JOYSTICK) {
            val direction = joystickDirection
                ?: hint?.takeIf { it.confidence >= minimumArrowConfidence }?.direction
            return if (direction == null) {
                TouchCommand(
                    control.target, GestureType.NO_OP,
                    confidence = 0.0, reason = "Joystick direction is not specified"
                )
            } else {
                TouchCommand(
                    control.target, GestureType.JOYSTICK_MOVE, direction = direction,
                    confidence = maxOf(0.8, hint?.confidence ?: 0.0),
                    reason = "Move within calibrated virtual joystick area"
                )
            }
        }

        if (requestedHoldMs != null) {
            return if (requestedHoldMs in 1L..60_000L) {
                TouchCommand(
                    control.target, GestureType.HOLD, holdDurationMs = requestedHoldMs,
                    confidence = 0.75, reason = "Requested hold gesture"
                )
            } else {
                TouchCommand(
                    control.target, GestureType.NO_OP,
                    confidence = 0.0, reason = "Hold duration is outside the supported range"
                )
            }
        }

        return TouchCommand(
            control.target, GestureType.TAP,
            confidence = 0.8, reason = "Standard button press"
        )
    }
}
