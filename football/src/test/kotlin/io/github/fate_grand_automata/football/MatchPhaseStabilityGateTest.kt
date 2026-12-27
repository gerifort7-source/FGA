package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MatchPhaseStabilityGateTest {
    @Test
    fun phaseMustBeSeenInTwoConsecutiveFrames() {
        val gate = MatchPhaseStabilityGate(requiredConsecutiveFrames = 2)

        assertFalse(gate.confirm(MatchPhase.CORNER_KICK))
        assertTrue(gate.confirm(MatchPhase.CORNER_KICK))
    }

    @Test
    fun phaseChangeRestartsTheConfirmationCount() {
        val gate = MatchPhaseStabilityGate(requiredConsecutiveFrames = 2)

        assertFalse(gate.confirm(MatchPhase.IN_PLAY))
        assertFalse(gate.confirm(MatchPhase.CORNER_KICK))
        assertTrue(gate.confirm(MatchPhase.CORNER_KICK))
    }

    @Test
    fun unknownPhaseResetsTheGate() {
        val gate = MatchPhaseStabilityGate(requiredConsecutiveFrames = 2)

        assertFalse(gate.confirm(MatchPhase.IN_PLAY))
        assertFalse(gate.confirm(MatchPhase.UNKNOWN))
        assertFalse(gate.confirm(MatchPhase.IN_PLAY))
        assertTrue(gate.confirm(MatchPhase.IN_PLAY))
    }

    @Test
    fun canBeConfiguredForSingleFrameInDeterministicTests() {
        val gate = MatchPhaseStabilityGate(requiredConsecutiveFrames = 1)

        assertTrue(gate.confirm(MatchPhase.IN_PLAY))
    }
}
