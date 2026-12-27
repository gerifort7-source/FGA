package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.ControlTarget
import io.github.fate_grand_automata.football.NormalizedBounds

/**
 * Broad search windows calibrated from the supplied 2048x916 landscape screenshot.
 * These are detector ROIs, never tap coordinates. Templates are still matched inside
 * each region on every frame, so actual control centers come from the live screenshot.
 */
object FcMobileLandscapeProfile {
    const val REFERENCE_WIDTH = 2048
    const val REFERENCE_HEIGHT = 916
    const val REFERENCE_ASPECT_RATIO = REFERENCE_WIDTH.toDouble() / REFERENCE_HEIGHT

    val controlSearchRegions = mapOf(
        ControlTarget.VIRTUAL_JOYSTICK to NormalizedBounds(0.02, 0.50, 0.34, 0.98),
        ControlTarget.THROUGH_BALL_BUTTON to NormalizedBounds(0.75, 0.54, 0.85, 0.77),
        ControlTarget.CLEAR_BALL_BUTTON to NormalizedBounds(0.84, 0.50, 0.95, 0.69),
        ControlTarget.PASS_BUTTON to NormalizedBounds(0.73, 0.75, 0.83, 0.99),
        ControlTarget.SPRINT_BUTTON to NormalizedBounds(0.82, 0.70, 0.95, 0.95)
    )

    fun isCompatibleLandscape(width: Int, height: Int, tolerance: Double = 0.04): Boolean {
        if (width <= 0 || height <= 0 || tolerance !in 0.0..1.0) return false
        val ratio = width.toDouble() / height
        return kotlin.math.abs(ratio / REFERENCE_ASPECT_RATIO - 1.0) <= tolerance
    }

    fun searchRegion(target: ControlTarget): NormalizedBounds? = controlSearchRegions[target]
}
