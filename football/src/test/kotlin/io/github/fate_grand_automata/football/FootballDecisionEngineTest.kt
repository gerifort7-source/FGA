package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals

class FootballDecisionEngineTest {
    private val engine = FootballDecisionEngine()

    @Test
    fun resultScreenNeverProducesGameplayAction() {
        val result = engine.decide(
            FootballMode.HEAD_TO_HEAD,
            MatchObservation(MatchPhase.RESULT, Possession.PLAYER)
        )
        assertEquals(GameAction.WAIT, result.action)
    }

    @Test
    fun highPressureWithAvailableTeammateChoosesPass() {
        val result = engine.decide(
            FootballMode.HEAD_TO_HEAD,
            MatchObservation(
                phase = MatchPhase.IN_PLAY,
                possession = Possession.PLAYER,
                pressure = 0.9,
                teammateAvailable = true
            )
        )
        assertEquals(GameAction.PASS, result.action)
    }

    @Test
    fun dangerousOpponentAttackChoosesContainNearOwnGoal() {
        val result = engine.decide(
            FootballMode.HEAD_TO_HEAD,
            MatchObservation(
                phase = MatchPhase.IN_PLAY,
                possession = Possession.OPPONENT,
                opponentThreat = 0.9,
                nearOwnGoal = true
            )
        )
        assertEquals(GameAction.CONTAIN, result.action)
    }

    @Test
    fun clearsBallWhenPlayerHasPossessionUnderOwnGoalPressure() {
        val result = engine.decide(
            FootballMode.HEAD_TO_HEAD,
            MatchObservation(
                phase = MatchPhase.IN_PLAY,
                possession = Possession.PLAYER,
                pressure = 0.8,
                nearOwnGoal = true
            )
        )
        assertEquals(GameAction.CLEAR_BALL, result.action)
    }

    @Test
    fun managerModeNeverIssuesDirectPlayerControls() {
        val result = engine.decide(
            FootballMode.MANAGER,
            MatchObservation(MatchPhase.IN_PLAY, Possession.PLAYER, attackProgress = 0.9)
        )
        assertEquals(GameAction.WAIT, result.action)
    }

    @Test
    fun vsAttackDoesNotIssueH2hDefensiveControls() {
        val result = engine.decide(
            FootballMode.VS_ATTACK,
            MatchObservation(MatchPhase.IN_PLAY, Possession.OPPONENT, opponentThreat = 0.9)
        )
        assertEquals(GameAction.WAIT, result.action)
    }

    @Test
    fun unknownH2hPossessionStillCommandsForwardMovement() {
        val result = engine.decide(
            FootballMode.HEAD_TO_HEAD,
            MatchObservation(MatchPhase.IN_PLAY, Possession.UNKNOWN)
        )

        assertEquals(GameAction.CARRY_BALL, result.action)
        assertEquals(FootballDecisionEngine.UNKNOWN_POSSESSION_MOVEMENT_CONFIDENCE, result.confidence)
    }

    @Test
    fun unknownVsAttackPossessionWaitsForTheAttackingTurnToBeIdentified() {
        val result = engine.decide(
            FootballMode.VS_ATTACK,
            MatchObservation(MatchPhase.IN_PLAY, Possession.UNKNOWN)
        )

        assertEquals(GameAction.WAIT, result.action)
    }

    @Test
    fun defenderPressesWithJoystickWhenNoEmergencyClearanceIsNeeded() {
        val result = engine.decide(
            FootballMode.HEAD_TO_HEAD,
            MatchObservation(
                phase = MatchPhase.IN_PLAY,
                possession = Possession.OPPONENT,
                opponentThreat = 0.4,
                nearOwnGoal = false
            )
        )

        assertEquals(GameAction.PRESS, result.action)
    }

    @Test
    fun managerModeNeverIssuesMovementWhenPossessionIsUnknown() {
        val result = engine.decide(
            FootballMode.MANAGER,
            MatchObservation(MatchPhase.IN_PLAY, Possession.UNKNOWN)
        )

        assertEquals(GameAction.WAIT, result.action)
    }
}
