package io.github.fate_grand_automata.imaging

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SelectedPlayerAssociatorTest {
    private fun detection(
        kind: FootballObjectKind,
        x: Double,
        y: Double,
        confidence: Double = 0.9
    ) = FootballObjectDetection(kind, x, y, 0.04, 0.08, confidence)

    @Test
    fun selectionMarkerPromotesOnlyTheNearestPerson() {
        val result = SelectedPlayerAssociator.associate(
            listOf(
                detection(FootballObjectKind.PLAYER_INDICATOR, 0.30, 0.30, 0.95),
                detection(FootballObjectKind.NEURAL_PLAYER, 0.31, 0.34, 0.80),
                detection(FootballObjectKind.NEURAL_PLAYER, 0.70, 0.70, 0.90)
            )
        )

        assertEquals(1, result.count { it.kind == FootballObjectKind.CONTROLLED_PLAYER })
        assertEquals(1, result.count { it.kind == FootballObjectKind.NEURAL_PLAYER })
        assertTrue(result.any {
            it.kind == FootballObjectKind.CONTROLLED_PLAYER && it.confidence == 0.80
        })
    }

    @Test
    fun distantPersonIsNotPromoted() {
        val result = SelectedPlayerAssociator.associate(
            listOf(
                detection(FootballObjectKind.PLAYER_INDICATOR, 0.10, 0.10),
                detection(FootballObjectKind.NEURAL_PLAYER, 0.50, 0.50)
            )
        )
        assertEquals(0, result.count { it.kind == FootballObjectKind.CONTROLLED_PLAYER })
    }

    @Test
    fun ambiguousNearbyPeopleAreNotPromoted() {
        val result = SelectedPlayerAssociator.associate(
            listOf(
                detection(FootballObjectKind.PLAYER_INDICATOR, 0.50, 0.50),
                detection(FootballObjectKind.NEURAL_PLAYER, 0.49, 0.50),
                detection(FootballObjectKind.NEURAL_PLAYER, 0.51, 0.50)
            )
        )
        assertEquals(0, result.count { it.kind == FootballObjectKind.CONTROLLED_PLAYER })
    }

    @Test
    fun genericPersonWithoutSelectionMarkerRemainsUnclassified() {
        val result = SelectedPlayerAssociator.associate(
            listOf(detection(FootballObjectKind.NEURAL_PLAYER, 0.40, 0.40))
        )
        assertEquals(FootballObjectKind.NEURAL_PLAYER, result.single().kind)
    }
}
