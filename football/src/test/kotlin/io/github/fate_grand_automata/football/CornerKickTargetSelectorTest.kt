package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CornerKickTargetSelectorTest {
    private val selector = CornerKickTargetSelector()

    @Test
    fun selectsReliableTeammateInsidePenaltyArea() {
        val result = selector.select(
            entities = listOf(
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.82, 0.42, 0.91),
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.60, 0.50, 0.98),
                TrackedEntity(TrackedEntityType.OPPONENT, 0.91, 0.50, 0.99),
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.95, 0.50, 0.40)
            ),
            penaltyArea = PitchBounds(0.55, 0.2, 0.98, 0.8),
            goalCenter = NormalizedPoint(0.97, 0.5)
        )

        assertEquals(NormalizedPoint(0.82, 0.42), result?.point)
    }

    @Test
    fun doesNotSelectPlayerOutsidePenaltyArea() {
        val result = selector.select(
            entities = listOf(
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.4, 0.5, 0.99)
            ),
            penaltyArea = PitchBounds(0.55, 0.2, 0.98, 0.8),
            goalCenter = NormalizedPoint(0.97, 0.5)
        )

        assertNull(result)
    }

    @Test
    fun doesNotSelectOpponentAsCornerTarget() {
        val result = selector.select(
            entities = listOf(
                TrackedEntity(TrackedEntityType.OPPONENT, 0.9, 0.5, 0.99)
            ),
            penaltyArea = PitchBounds(0.55, 0.2, 0.98, 0.8),
            goalCenter = NormalizedPoint(0.97, 0.5)
        )

        assertNull(result)
    }
}
