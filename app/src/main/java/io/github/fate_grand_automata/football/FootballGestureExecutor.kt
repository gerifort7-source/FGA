package io.github.fate_grand_automata.football

import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import kotlin.math.roundToInt

/**
 * Converts normalized vision coordinates into physical display coordinates and
 * dispatches semantic FC Mobile gestures through FGA's existing gesture service.
 *
 * The vision layer must calibrate the actual control centers and bounds first.
 * No fixed FC Mobile screen positions are embedded here.
 */
class FootballGestureExecutor(
    private val gestures: GestureService,
    private val screenWidth: Int,
    private val screenHeight: Int,
    private val joystickMoveDurationMs: Long = 650L
) {
    init {
        require(screenWidth > 0 && screenHeight > 0)
        require(joystickMoveDurationMs in 150L..2_500L)
    }

    fun execute(command: TouchCommand, control: DetectedControl) {
        require(command.target == control.target) { "Command and detected control do not match" }
        if (command.gesture == GestureType.NO_OP || command.confidence <= 0.0) return

        val center = Location(
            (control.centerX * screenWidth).roundToInt().coerceIn(0, screenWidth - 1),
            (control.centerY * screenHeight).roundToInt().coerceIn(0, screenHeight - 1)
        )

        when (command.gesture) {
            GestureType.TAP -> gestures.click(center)
            GestureType.HOLD -> gestures.hold(
                center,
                requireNotNull(command.holdDurationMs) { "HOLD requires a duration" }
            )
            GestureType.SWIPE -> {
                val direction = requireNotNull(command.direction) { "SWIPE requires a direction" }
                val distance = (maxOf(control.width * screenWidth, control.height * screenHeight) * 0.65)
                    .roundToInt().coerceAtLeast(1)
                gestures.swipe(center, endpoint(center, direction, distance))
            }
            GestureType.JOYSTICK_MOVE -> {
                val direction = requireNotNull(command.direction) { "JOYSTICK_MOVE requires a direction" }
                // The profile defines the floating-stick touch anchor and its safe travel radius.
                // Keep the finger down for the full drag so FC Mobile reads continuous movement,
                // not a short flick that may be interpreted as a skill gesture.
                val radius = (minOf(control.width * screenWidth, control.height * screenHeight) * 0.42)
                    .roundToInt().coerceAtLeast(1)
                gestures.drag(center, endpoint(center, direction, radius), joystickMoveDurationMs)
            }
            GestureType.NO_OP -> Unit
        }
    }

    /**
     * Taps a vision-selected point on the pitch (used for corner-kick target selection).
     * Returns false when confidence is insufficient; the caller must calibrate the point
     * against the same screenshot/display coordinate space before dispatch.
     */
    fun tapAt(point: NormalizedPoint, confidence: Double, minimumConfidence: Double = 0.72): Boolean {
        require(confidence in 0.0..1.0)
        require(minimumConfidence in 0.0..1.0)
        if (confidence < minimumConfidence) return false

        val location = Location(
            (point.x * screenWidth).roundToInt().coerceIn(0, screenWidth - 1),
            (point.y * screenHeight).roundToInt().coerceIn(0, screenHeight - 1)
        )
        gestures.click(location)
        return true
    }

    private fun endpoint(start: Location, direction: SwipeDirection, distance: Int): Location {
        val (dx, dy) = when (direction) {
            SwipeDirection.UP -> 0 to -1
            SwipeDirection.DOWN -> 0 to 1
            SwipeDirection.LEFT -> -1 to 0
            SwipeDirection.RIGHT -> 1 to 0
            SwipeDirection.UP_LEFT -> -1 to -1
            SwipeDirection.UP_RIGHT -> 1 to -1
            SwipeDirection.DOWN_LEFT -> -1 to 1
            SwipeDirection.DOWN_RIGHT -> 1 to 1
        }
        val scale = if (dx != 0 && dy != 0) 0.70710678118 else 1.0
        return Location(
            (start.x + dx * distance * scale).roundToInt().coerceIn(0, screenWidth - 1),
            (start.y + dy * distance * scale).roundToInt().coerceIn(0, screenHeight - 1)
        )
    }
}
