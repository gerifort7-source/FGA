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
        ControlTarget.THROUGH_BALL_BUTTON to NormalizedBounds(0.75, 0.51, 0.86, 0.70),
        ControlTarget.CLEAR_BALL_BUTTON to NormalizedBounds(0.82, 0.44, 0.94, 0.64),
        ControlTarget.PASS_BUTTON to NormalizedBounds(0.70, 0.70, 0.80, 0.91),
        ControlTarget.SPRINT_BUTTON to NormalizedBounds(0.82, 0.66, 0.94, 0.92)
    )

    fun isCompatibleLandscape(width: Int, height: Int, tolerance: Double = 0.12): Boolean {
        if (width <= 0 || height <= 0 || tolerance !in 0.0..1.0) return false
        val ratio = width.toDouble() / height
        return kotlin.math.abs(ratio / REFERENCE_ASPECT_RATIO - 1.0) <= tolerance
    }

    fun searchRegion(target: ControlTarget): NormalizedBounds? = controlSearchRegions[target]
}
