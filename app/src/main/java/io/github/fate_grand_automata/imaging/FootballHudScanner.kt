package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.DetectedControl
import io.github.fate_grand_automata.football.TrackedEntity
import io.github.fate_grand_automata.football.TrackedEntityType
import io.github.fate_grand_automata.football.ScreenSignals
import io.github.lib_automata.ScreenshotService

/**
 * One-frame bridge between FGA's existing screenshot capture and the FC Mobile
 * template detectors. The caller owns the capture service lifecycle and decides
 * the scan cadence.
 */
data class FootballHudScan(
    val frameWidth: Int,
    val frameHeight: Int,
    val controls: List<DetectedControl>,
    val objects: List<FootballObjectDetection> = emptyList(),
    val screenSignals: ScreenSignals = ScreenSignals()
)

class FootballHudScanner(
    private val screenshots: ScreenshotService,
    private val detector: FootballTemplateDetector,
    private val templates: List<FootballControlTemplate>,
    private val objectDetector: FootballObjectTemplateDetector? = null,
    private val objectTemplates: List<FootballObjectTemplate> = emptyList(),
    private val signalDetector: FootballScreenSignalDetector? = null,
    private val signalTemplates: List<FootballScreenSignalTemplate> = emptyList()
) {
    fun scan(): FootballHudScan {
        val frame = screenshots.takeScreenshot()
        return try {
            val controls = detector.detect(frame, templates)
            val detectedSignals = signalDetector?.detect(frame, signalTemplates) ?: ScreenSignals()
            val activeControlCount = controls.count {
                it.target in setOf(
                    io.github.fate_grand_automata.football.ControlTarget.PASS_BUTTON,
                    io.github.fate_grand_automata.football.ControlTarget.THROUGH_BALL_BUTTON,
                    io.github.fate_grand_automata.football.ControlTarget.SPRINT_BUTTON,
                    io.github.fate_grand_automata.football.ControlTarget.CLEAR_BALL_BUTTON
                )
            }
            FootballHudScan(
                frameWidth = frame.width,
                frameHeight = frame.height,
                controls = controls,
                objects = objectDetector?.detect(frame, objectTemplates).orEmpty(),
                screenSignals = detectedSignals.copy(
                    gameplayHud = detectedSignals.gameplayHud || activeControlCount >= 3
                )
            )
        } finally {
            frame.close()
        }
    }
}


/** Converts located visual objects into the platform-independent match model. */
fun FootballHudScan.toTrackedEntities(): List<TrackedEntity> = objects.mapNotNull { detection ->
    val type = when (detection.kind) {
        FootballObjectKind.BALL -> TrackedEntityType.BALL
        FootballObjectKind.CONTROLLED_PLAYER -> TrackedEntityType.CONTROLLED_PLAYER
        FootballObjectKind.TEAMMATE -> TrackedEntityType.TEAMMATE
        FootballObjectKind.OPPONENT -> TrackedEntityType.OPPONENT
        FootballObjectKind.PLAYER_INDICATOR -> null
    } ?: return@mapNotNull null

    TrackedEntity(
        type = type,
        x = detection.centerX,
        y = detection.centerY,
        confidence = detection.confidence
    )
}
