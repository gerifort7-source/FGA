package io.github.fate_grand_automata.football

/**
 * Configuration for FC Mobile's left-side virtual stick.
 *
 * The current OnePlus profile uses FLOATING mode: a touch begins inside the left
 * movement zone, then remains down while the finger is dragged along the requested
 * direction. FIXED mode is reserved for a separately calibrated joystick-base image.
 */
enum class VirtualJoystickMode {
    FLOATING,
    FIXED
}

data class VirtualJoystickProfile(
    val mode: VirtualJoystickMode = VirtualJoystickMode.FLOATING,
    val anchorX: Double = 0.15,
    val anchorY: Double = 0.76,
    val radiusX: Double = 0.04,
    val radiusY: Double = 0.08,
    val moveDurationMs: Long = 600L
) {
    init {
        require(anchorX in 0.03..0.35) { "Floating joystick must start in the left control zone" }
        require(anchorY in 0.50..0.98) { "Floating joystick must start in the lower gameplay area" }
        require(radiusX in 0.015..0.08 && radiusY in 0.03..0.16) {
            "Joystick travel radius is outside the calibrated range"
        }
        require(moveDurationMs in 250L..1_500L) { "Joystick drag duration is outside safe limits" }
    }
}
