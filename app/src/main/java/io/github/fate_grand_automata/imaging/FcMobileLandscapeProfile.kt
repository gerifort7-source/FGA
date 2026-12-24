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
        ControlTarget.THROUGH_BALL_BUTTON to NormalizedBounds(0.65, 0.53, 0.78, 0.72),
        ControlTarget.CLEAR_BALL_BUTTON to NormalizedBounds(0.76, 0.43, 0.88, 0.65),
        ControlTarget.PASS_BUTTON to NormalizedBounds(0.64, 0.69, 0.76, 0.91),
        ControlTarget.SPRINT_BUTTON to NormalizedBounds(0.75, 0.66, 0.88, 0.91)
    )

    fun isCompatibleLandscape(width: Int, height: Int, tolerance: Double = 0.12): Boolean {
        if (width <= 0 || height <= 0 || tolerance !in 0.0..1.0) return false
        val ratio = width.toDouble() / height
        return kotlin.math.abs(ratio / REFERENCE_ASPECT_RATIO - 1.0) <= tolerance
    }

    fun searchRegion(target: ControlTarget): NormalizedBounds? = controlSearchRegions[target]
}
