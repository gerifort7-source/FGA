package io.github.fate_grand_automata.football

import io.github.fate_grand_automata.imaging.FootballHudScan
import io.github.fate_grand_automata.imaging.FootballHudScanner
import io.github.fate_grand_automata.imaging.toTrackedEntities

data class FootballFrameObservation(
    val scan: FootballHudScan,
    val match: MatchObservation
)

/**
 * Runs one screenshot through HUD/object recognition and converts the results
 * into the platform-independent tactical observation model.
 *
 * Phase, pitch bounds and attack direction are explicit calibration inputs;
 * this class does not guess them from an uncalibrated frame.
 */
class FootballMatchObserver(
    private val scanner: FootballHudScanner,
    private val observationBuilder: FootballObservationBuilder
) {
    fun observe(
        phase: MatchPhase,
        pitch: PitchBounds,
        attackDirection: AttackDirection
    ): FootballFrameObservation {
        val scan = scanner.scan()
        val match = observationBuilder.build(
            phase = phase,
            entities = scan.toTrackedEntities(),
            pitch = pitch,
            attackDirection = attackDirection
        )
        return FootballFrameObservation(scan, match)
    }
}
