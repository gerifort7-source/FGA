package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals

class CornerKickPhaseTest {
    @Test
    fun cornerSignalTakesPriorityOverNormalGameplayHud() {
        val phase = ScreenPhaseClassifier().classify(
            ScreenSignals(
                cornerKickOverlay = true,
                gameplayHud = true,
                matchClock = true,
                scoreboard = true
            )
        )

        assertEquals(MatchPhase.CORNER_KICK, phase)
    }
}
