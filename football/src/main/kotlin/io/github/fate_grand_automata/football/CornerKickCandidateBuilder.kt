package io.github.fate_grand_automata.football

import kotlin.math.sqrt

/**
 * Converts already-classified teammate/opponent detections into corner targets.
 * Team classification and penalty-area bounds must be calibrated by the vision layer.
 */
class CornerKickCandidateBuilder(
    private val minimumEntityConfidence: Double = 0.72
) {
    init {
        require(minimumEntityConfidence in 0.0..1.0)
    }

    fun build(
        entities: List<TrackedEntity>,
        penaltyArea: NormalizedBounds
    ): List<CornerTargetCandidate> {
        val reliable = entities.filter { it.confidence >= minimumEntityConfidence }
        val opponents = reliable.filter { it.type == TrackedEntityType.OPPONENT }

        return reliable
            .filter { it.type == TrackedEntityType.TEAMMATE }
            .map { teammate ->
                val point = NormalizedPoint(teammate.x, teammate.y)
                val nearestOpponentDistance = opponents.minOfOrNull { opponent ->
                    sqrt(
                        (teammate.x - opponent.x) * (teammate.x - opponent.x) +
                            (teammate.y - opponent.y) * (teammate.y - opponent.y)
                    )
                } ?: 1.0

                CornerTargetCandidate(
                    point = point,
                    confidence = teammate.confidence,
                    insidePenaltyArea = penaltyArea.contains(point),
                    nearestOpponentDistance = nearestOpponentDistance
                )
            }
    }
}
