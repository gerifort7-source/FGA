package io.github.fate_grand_automata.imaging

import kotlin.math.hypot

/**
 * Promotes a generic detector person to CONTROLLED_PLAYER only when a user-calibrated
 * in-game selection marker is close to exactly one person detection.
 *
 * A COCO "person" alone is never treated as the user's player. Ambiguous or distant
 * matches remain NEURAL_PLAYER and are ignored by tactical possession estimation.
 */
internal object SelectedPlayerAssociator {
    const val DEFAULT_MAX_DISTANCE = 0.12
    const val AMBIGUITY_MARGIN = 0.02

    fun associate(
        detections: List<FootballObjectDetection>,
        maxDistance: Double = DEFAULT_MAX_DISTANCE
    ): List<FootballObjectDetection> {
        require(maxDistance > 0.0 && maxDistance <= 0.5)
        val result = detections.toMutableList()
        val usedPlayers = mutableSetOf<Int>()
        val indicators = result.indices
            .filter { result[it].kind == FootballObjectKind.PLAYER_INDICATOR }
            .sortedByDescending { result[it].confidence }

        for (indicatorIndex in indicators) {
            val indicator = result[indicatorIndex]
            val candidates = result.indices
                .filter { result[it].kind == FootballObjectKind.NEURAL_PLAYER && it !in usedPlayers }
                .map { index -> index to distance(indicator, result[index]) }
                .sortedBy { it.second }

            val nearest = candidates.firstOrNull() ?: continue
            if (nearest.second > maxDistance) continue
            val secondDistance = candidates.getOrNull(1)?.second
            if (secondDistance != null && secondDistance - nearest.second < AMBIGUITY_MARGIN) {
                continue
            }

            val playerIndex = nearest.first
            val player = result[playerIndex]
            result[playerIndex] = player.copy(
                kind = FootballObjectKind.CONTROLLED_PLAYER,
                confidence = minOf(player.confidence, indicator.confidence)
            )
            usedPlayers += playerIndex
        }
        return result
    }

    private fun distance(a: FootballObjectDetection, b: FootballObjectDetection): Double =
        hypot(a.centerX - b.centerX, a.centerY - b.centerY)
}
