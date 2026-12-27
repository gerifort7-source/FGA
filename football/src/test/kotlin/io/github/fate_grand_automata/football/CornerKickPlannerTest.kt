package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CornerKickPlannerTest {
    private val planner = CornerKickPlanner()
    private val penaltyArea = NormalizedBounds(0.35, 0.15, 0.85, 0.75)

    @Test
    fun selectsClearTeammateInsidePenaltyArea() {
        val selected = planner.select(
            candidates = listOf(
                CornerTargetCandidate(
                    point = NormalizedPoint(0.72, 0.38),
                    confidence = 0.96,
                    insidePenaltyArea = true,
                    nearestOpponentDistance = 0.18
                ),
                CornerTargetCandidate(
                    point = NormalizedPoint(0.55, 0.4),
                    confidence = 0.85,
                    insidePenaltyArea = true,
                    nearestOpponentDistance = 0.06
                )
            ),
            penaltyArea = penaltyArea
        )

        assertEquals(NormalizedPoint(0.72, 0.38), selected?.target)
    }

    @Test
    fun ignoresCandidatesOutsidePenaltyAreaOrTooCloseToOpponent() {
        val selected = planner.select(
            candidates = listOf(
                CornerTargetCandidate(
                    NormalizedPoint(0.9, 0.4), 0.99, true, 0.2
                ),
                CornerTargetCandidate(
                    NormalizedPoint(0.7, 0.4), 0.99, true, 0.01
                )
            ),
            penaltyArea = penaltyArea
        )

        assertNull(selected)
    }

    @Test
    fun ambiguousCandidatesFailSafe() {
        val selected = planner.select(
            candidates = listOf(
                CornerTargetCandidate(NormalizedPoint(0.6, 0.3), 0.9, true, 0.15),
                CornerTargetCandidate(NormalizedPoint(0.7, 0.3), 0.9, true, 0.15)
            ),
            penaltyArea = penaltyArea
        )

        assertNull(selected)
    }
}
