package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.ScreenSignals
import io.github.lib_automata.Pattern

enum class FootballScreenSignalKind {
    RESULT_PANEL,
    PAUSE_PANEL,
    REPLAY_INDICATOR,
    KICKOFF_OVERLAY,
    CORNER_KICK_OVERLAY,
    MATCH_CLOCK,
    SCOREBOARD,
    GAMEPLAY_HUD
}

data class FootballScreenSignalTemplate(
    val kind: FootballScreenSignalKind,
    val pattern: Pattern,
    val minimumSimilarity: Double
) {
    init {
        require(minimumSimilarity in 0.0..1.0)
    }
}

/**
 * Detects phase-related HUD elements from user-calibrated screenshot templates.
 * Missing or ambiguous signals remain false and are handled conservatively by
 * ScreenPhaseClassifier.
 */
class FootballScreenSignalDetector {
    fun detect(frame: Pattern, templates: List<FootballScreenSignalTemplate>): ScreenSignals {
        val detected = templates.mapNotNull { template ->
            frame.findBestMatch(template.pattern, template.minimumSimilarity)
                ?.let { template.kind }
        }.toSet()

        return ScreenSignals(
            resultPanel = FootballScreenSignalKind.RESULT_PANEL in detected,
            pausePanel = FootballScreenSignalKind.PAUSE_PANEL in detected,
            replayIndicator = FootballScreenSignalKind.REPLAY_INDICATOR in detected,
            kickoffOverlay = FootballScreenSignalKind.KICKOFF_OVERLAY in detected,
            cornerKickOverlay = FootballScreenSignalKind.CORNER_KICK_OVERLAY in detected,
            matchClock = FootballScreenSignalKind.MATCH_CLOCK in detected,
            scoreboard = FootballScreenSignalKind.SCOREBOARD in detected,
            gameplayHud = FootballScreenSignalKind.GAMEPLAY_HUD in detected
        )
    }
}
