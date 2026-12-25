package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FootballObservationBuilderTest {
    private val builder = FootballObservationBuilder()
    private val pitch = PitchBounds(left = 0.1, top = 0.1, right = 0.9, bottom = 0.9)

    @Test
    fun ballNearControlledPlayerMeansPlayerPossession() {
        val observation = builder.build(
            phase = MatchPhase.IN_PLAY,
            entities = listOf(
                TrackedEntity(TrackedEntityType.BALL, 0.70, 0.50, 0.98),
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.72, 0.50, 0.96),
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.82, 0.54, 0.90)
            ),
            pitch = pitch,
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(Possession.PLAYER, observation.possession)
        assertTrue(observation.attackProgress in 0.74..0.76)
        assertTrue(observation.teammateAvailable)
    }

    @Test
    fun opponentPossessionNearOwnGoalRaisesThreat() {
        val observation = builder.build(
            phase = MatchPhase.IN_PLAY,
            entities = listOf(
                TrackedEntity(TrackedEntityType.BALL, 0.15, 0.50, 0.98),
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.35, 0.50, 0.95),
                TrackedEntity(TrackedEntityType.OPPONENT, 0.16, 0.50, 0.96)
            ),
            pitch = pitch,
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(Possession.OPPONENT, observation.possession)
        assertTrue(observation.nearOwnGoal)
        assertTrue(observation.opponentThreat > 0.9)
    }

    @Test
    fun missingBallFailsSafeToUnknownPossession() {
        val observation = builder.build(
            phase = MatchPhase.IN_PLAY,
            entities = listOf(
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.5, 0.5, 0.99)
            ),
            pitch = pitch,
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(Possession.UNKNOWN, observation.possession)
    }

    @Test
    fun autoPlayFlagIsPreservedInObservation() {
        val observation = builder.build(
            phase = MatchPhase.IN_PLAY,
            entities = listOf(
                TrackedEntity(TrackedEntityType.BALL, 0.70, 0.50, 0.98),
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.72, 0.50, 0.96)
            ),
            pitch = pitch,
            attackDirection = AttackDirection.LEFT_TO_RIGHT,
            autoPlayEnabled = true
        )

        assertEquals(true, observation.autoPlayEnabled)
    }

    @Test
    fun autoPlayFlagSurvivesMissingBallDetection() {
        val observation = builder.build(
            phase = MatchPhase.IN_PLAY,
            entities = listOf(
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.5, 0.5, 0.99)
            ),
            pitch = pitch,
            attackDirection = AttackDirection.LEFT_TO_RIGHT,
            autoPlayEnabled = true
        )

        assertEquals(Possession.UNKNOWN, observation.possession)
        assertEquals(true, observation.autoPlayEnabled)
    }

    @Test
    fun nonPlayingPhaseDoesNotInferPossession() {
        val observation = builder.build(
            phase = MatchPhase.PAUSED,
            entities = listOf(
                TrackedEntity(TrackedEntityType.BALL, 0.5, 0.5, 0.99),
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.5, 0.5, 0.99)
            ),
            pitch = pitch,
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(Possession.UNKNOWN, observation.possession)
        assertEquals(MatchPhase.PAUSED, observation.phase)
    }
}
