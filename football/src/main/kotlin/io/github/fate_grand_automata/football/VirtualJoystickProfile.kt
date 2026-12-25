package io.github.fate_grand_automata.football

/**
 * Configuration for FC Mobile's left-side virtual stick.
 *
 * The supplied OnePlus profile uses FIXED mode: the game stick is assumed to be anchored
 * at the calibrated lower-left point. Floating mode uses the same touch-drag primitive,
 * but the base follows the initial touch point. Neither mode requires a settings toggle
 * to exist; the actual anchor is calibrated from the game screen.
 */
enum class VirtualJoystickMode {
    FLOATING,
    FIXED
}

data class VirtualJoystickProfile(
    val mode: VirtualJoystickMode = VirtualJoystickMode.FIXED,
    val anchorX: Double = 0.15,
    val anchorY: Double = 0.76,
    val radiusX: Double = 0.04,
    val radiusY: Double = 0.08,
    val moveDurationMs: Long = 600L
) {
    init {
        require(anchorX in 0.03..0.35) { "Virtual joystick anchor must be in the left control zone" }
        require(anchorY in 0.50..0.98) { "Virtual joystick anchor must be in the lower gameplay area" }
        require(radiusX in 0.015..0.08 && radiusY in 0.03..0.16) {
            "Joystick travel radius is outside the calibrated range"
        }
        require(moveDurationMs in 250L..1_500L) { "Joystick drag duration is outside safe limits" }
    }
}
