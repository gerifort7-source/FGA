package io.github.fate_grand_automata.football

import kotlin.math.sqrt

data class NormalizedPoint(val x: Double, val y: Double) {
    init {
        require(x in 0.0..1.0 && y in 0.0..1.0)
    }
}

data class CornerKickTarget(
    val point: NormalizedPoint,
    val confidence: Double,
    val reason: String
) {
    init {
        require(confidence in 0.0..1.0)
    }
}

/**
 * Selects a teammate already inside the calibrated attacking penalty area.
 * The point is the detected player center, suitable for a direct screen tap.
 */
class CornerKickTargetSelector(
    private val minimumPlayerConfidence: Double = 0.65
) {
    init {
        require(minimumPlayerConfidence in 0.0..1.0)
    }

    fun select(
        entities: List<TrackedEntity>,
        penaltyArea: PitchBounds,
        goalCenter: NormalizedPoint
    ): CornerKickTarget? {
        val candidates = entities.filter { player ->
            player.type == TrackedEntityType.TEAMMATE &&
                player.confidence >= minimumPlayerConfidence &&
                player.x in penaltyArea.left..penaltyArea.right &&
                player.y in penaltyArea.top..penaltyArea.bottom
        }
        if (candidates.isEmpty()) return null

        val selected = candidates.maxByOrNull { player ->
            val distance = sqrt(
                (player.x - goalCenter.x) * (player.x - goalCenter.x) +
                    (player.y - goalCenter.y) * (player.y - goalCenter.y)
            )
            // Favor a reliable teammate close to the goal, but keep confidence dominant.
            player.confidence * 0.7 + (1.0 - (distance / 0.5).coerceIn(0.0, 1.0)) * 0.3
        } ?: return null

        return CornerKickTarget(
            point = NormalizedPoint(selected.x, selected.y),
            confidence = selected.confidence,
            reason = "Highest-confidence teammate detected inside the calibrated penalty area"
        )
    }
}
