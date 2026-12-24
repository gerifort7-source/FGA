package io.github.fate_grand_automata.football

import kotlin.math.sqrt

data class NormalizedPoint(val x: Double, val y: Double) {
    init {
        require(x in 0.0..1.0 && y in 0.0..1.0)
    }
}

data class NormalizedBounds(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double
) {
    init {
        require(left in 0.0..1.0 && top in 0.0..1.0)
        require(right in 0.0..1.0 && bottom in 0.0..1.0)
        require(left < right && top < bottom)
    }

    fun contains(point: NormalizedPoint): Boolean =
        point.x in left..right && point.y in top..bottom
}

data class CornerTargetCandidate(
    val point: NormalizedPoint,
    val confidence: Double,
    val insidePenaltyArea: Boolean,
    val nearestOpponentDistance: Double
) {
    init {
        require(confidence in 0.0..1.0)
        require(nearestOpponentDistance >= 0.0)
    }
}

data class CornerTargetSelection(
    val target: NormalizedPoint,
    val confidence: Double,
    val reason: String
)

/**
 * Selects a visible teammate in the penalty area for the user-confirmed corner
 * routine. The box and candidate team labels must come from calibrated vision.
 * It never guesses a player when the scene is ambiguous.
 */
class CornerKickPlanner(
    private val minimumPlayerConfidence: Double = 0.72,
    private val minimumSelectionConfidence: Double = 0.68,
    private val minimumOpponentSeparation: Double = 0.035
) {
    init {
        require(minimumPlayerConfidence in 0.0..1.0)
        require(minimumSelectionConfidence in 0.0..1.0)
        require(minimumOpponentSeparation >= 0.0)
    }

    fun select(
        candidates: List<CornerTargetCandidate>,
        penaltyArea: NormalizedBounds,
        preferredGoalZone: NormalizedBounds? = null
    ): CornerTargetSelection? {
        val eligible = candidates.filter { candidate ->
            candidate.confidence >= minimumPlayerConfidence &&
                candidate.insidePenaltyArea &&
                penaltyArea.contains(candidate.point) &&
                candidate.nearestOpponentDistance >= minimumOpponentSeparation
        }
        if (eligible.isEmpty()) return null

        val ranked = eligible.map { candidate ->
            val goalZoneBonus = if (preferredGoalZone?.contains(candidate.point) == true) 0.12 else 0.0
            val separationScore = candidate.nearestOpponentDistance.coerceAtMost(0.25) / 0.25
            val score = (candidate.confidence * 0.55 + separationScore * 0.33 + goalZoneBonus)
                .coerceIn(0.0, 1.0)
            CornerTargetSelection(
                target = candidate.point,
                confidence = score,
                reason = "Teammate detected inside penalty area with available separation"
            )
        }.sortedByDescending { it.confidence }

        val best = ranked.first()
        val second = ranked.getOrNull(1)
        if (best.confidence < minimumSelectionConfidence) return null
        if (second != null && best.confidence - second.confidence < 0.04) return null
        return best
    }
}
