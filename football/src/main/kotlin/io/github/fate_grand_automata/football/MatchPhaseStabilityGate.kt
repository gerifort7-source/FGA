package io.github.fate_grand_automata.football

/**
 * Requires repeated agreement before the loop dispatches input for a detected match phase.
 * This reduces accidental taps caused by one-frame template-match false positives.
 */
class MatchPhaseStabilityGate(
    private val requiredConsecutiveFrames: Int = 2
) {
    private var candidatePhase: MatchPhase = MatchPhase.UNKNOWN
    private var consecutiveFrames = 0

    init {
        require(requiredConsecutiveFrames >= 1)
    }

    @Synchronized
    fun confirm(phase: MatchPhase): Boolean {
        if (phase == MatchPhase.UNKNOWN) {
            candidatePhase = MatchPhase.UNKNOWN
            consecutiveFrames = 0
            return false
        }

        if (phase == candidatePhase) {
            consecutiveFrames++
        } else {
            candidatePhase = phase
            consecutiveFrames = 1
        }

        return consecutiveFrames >= requiredConsecutiveFrames
    }

    @Synchronized
    fun reset() {
        candidatePhase = MatchPhase.UNKNOWN
        consecutiveFrames = 0
    }
}
