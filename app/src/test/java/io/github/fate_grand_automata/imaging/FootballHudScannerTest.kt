package io.github.fate_grand_automata.imaging

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FootballHudScannerTest {
    @Test
    fun gameplayObjectEvidenceAcceptsBallAndCalibratedPlayers() {
        assertTrue(
            hasGameplayObjectEvidence(
                listOf(
                    FootballObjectDetection(
                        FootballObjectKind.BALL,
                        centerX = 0.52,
                        centerY = 0.48,
                        width = 0.02,
                        height = 0.02,
                        confidence = 0.91
                    )
                )
            )
        )
        assertTrue(
            hasGameplayObjectEvidence(
                listOf(
                    FootballObjectDetection(
                        FootballObjectKind.TEAMMATE,
                        centerX = 0.61,
                        centerY = 0.43,
                        width = 0.04,
                        height = 0.08,
                        confidence = 0.88
                    )
                )
            )
        )
    }

    @Test
    fun genericNeuralPersonAloneDoesNotMarkMatchAsInPlay() {
        assertFalse(
            hasGameplayObjectEvidence(
                listOf(
                    FootballObjectDetection(
                        FootballObjectKind.NEURAL_PLAYER,
                        centerX = 0.5,
                        centerY = 0.5,
                        width = 0.1,
                        height = 0.2,
                        confidence = 0.75
                    )
                )
            )
        )
    }

    @Test
    fun emptyDetectionListDoesNotMarkMatchAsInPlay() {
        assertFalse(hasGameplayObjectEvidence(emptyList()))
    }
}
