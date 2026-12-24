package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals

class CornerKickCandidateBuilderTest {
    private val builder = CornerKickCandidateBuilder()
    private val box = NormalizedBounds(0.35, 0.15, 0.85, 0.75)

    @Test
    fun createsTargetsOnlyForTeammatesAndMeasuresNearestOpponent() {
        val candidates = builder.build(
            entities = listOf(
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.7, 0.4, 0.95),
                TrackedEntity(TrackedEntityType.OPPONENT, 0.73, 0.4, 0.92),
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.5, 0.5, 0.99),
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.2, 0.4, 0.98)
            ),
            penaltyArea = box
        )

        assertEquals(2, candidates.size)
        assertEquals(true, candidates[0].insidePenaltyArea)
        assertEquals(false, candidates[1].insidePenaltyArea)
        assertEquals(0.03, candidates[0].nearestOpponentDistance, 0.000001)
    }

    @Test
    fun lowConfidencePlayersAreIgnored() {
        val candidates = builder.build(
            entities = listOf(
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.7, 0.4, 0.6)
            ),
            penaltyArea = box
        )

        assertEquals(0, candidates.size)
    }
}
