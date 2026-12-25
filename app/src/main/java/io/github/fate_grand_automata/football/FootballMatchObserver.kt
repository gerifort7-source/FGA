package io.github.fate_grand_automata.football

import io.github.fate_grand_automata.imaging.FootballHudScan
import io.github.fate_grand_automata.imaging.FootballHudScanner
import io.github.fate_grand_automata.imaging.toTrackedEntities

data class FootballFrameObservation(
    val scan: FootballHudScan,
    val phase: MatchPhase,
    val match: MatchObservation
)

/**
 * Runs one screenshot through HUD/object recognition and converts the results
 * into the platform-independent tactical observation model.
 *
 * Pitch bounds and attack direction are explicit calibration inputs. Phase is
 * classified from the scanned HUD signals unless the caller supplies an override.
 */
class FootballMatchObserver(
    private val scanner: FootballHudScanner,
    private val observationBuilder: FootballObservationBuilder,
    private val phaseClassifier: ScreenPhaseClassifier = ScreenPhaseClassifier()
) {
    fun observe(
        pitch: PitchBounds,
        attackDirection: AttackDirection
    ): FootballFrameObservation {
        val scan = scanner.scan()
        val phase = phaseClassifier.classify(scan.screenSignals)
        return buildObservation(scan, phase, pitch, attackDirection)
    }

    fun observe(
        phaseOverride: MatchPhase,
        pitch: PitchBounds,
        attackDirection: AttackDirection
    ): FootballFrameObservation {
        val scan = scanner.scan()
        return buildObservation(scan, phaseOverride, pitch, attackDirection)
    }

    private fun buildObservation(
        scan: FootballHudScan,
        phase: MatchPhase,
        pitch: PitchBounds,
        attackDirection: AttackDirection
    ): FootballFrameObservation {
        val match = observationBuilder.build(
            phase = phase,
            entities = scan.toTrackedEntities(),
            pitch = pitch,
            attackDirection = attackDirection,
            autoPlayEnabled = scan.screenSignals.autoPlayIndicator
        )
        return FootballFrameObservation(scan, phase, match)
    }
}
