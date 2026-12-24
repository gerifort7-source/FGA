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
    fun ambiguousPossessionFailsSafe() {
        val result = engine.decide(
            FootballMode.MANAGER,
            MatchObservation(MatchPhase.IN_PLAY, Possession.UNKNOWN)
        )
        assertEquals(GameAction.WAIT, result.action)
    }
}
