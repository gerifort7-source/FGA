package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.DetectedControl
import io.github.fate_grand_automata.football.ScreenSignals
import io.github.fate_grand_automata.football.VirtualJoystickMode
import io.github.fate_grand_automata.football.VirtualJoystickProfile
import io.github.fate_grand_automata.football.TrackedEntity
import io.github.fate_grand_automata.football.TrackedEntityType
import io.github.lib_automata.ScreenshotService
import io.github.lib_automata.Size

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
    private val signalTemplates: List<FootballScreenSignalTemplate> = emptyList(),
    private val virtualJoystick: VirtualJoystickProfile? = null
) {
    fun scan(): FootballHudScan {
        val capturedFrame = screenshots.takeScreenshot()
        var normalizedFrame: io.github.lib_automata.Pattern? = null
        try {
            val compatible = FcMobileLandscapeProfile.isCompatibleLandscape(
                capturedFrame.width,
                capturedFrame.height
            )
            if (!compatible) {
                // Template coordinates are calibrated for this landscape aspect ratio.
                // Unknown aspect ratios fail closed rather than sending misaligned touches.
                return FootballHudScan(
                    frameWidth = capturedFrame.width,
                    frameHeight = capturedFrame.height,
                    controls = emptyList()
                )
            }

            val analysisFrame = if (
                capturedFrame.width == FcMobileLandscapeProfile.REFERENCE_WIDTH &&
                capturedFrame.height == FcMobileLandscapeProfile.REFERENCE_HEIGHT
            ) {
                capturedFrame
            } else {
                capturedFrame.resize(
                    Size(
                        FcMobileLandscapeProfile.REFERENCE_WIDTH,
                        FcMobileLandscapeProfile.REFERENCE_HEIGHT
                    )
                ).also { normalizedFrame = it }
            }

            val detectedControls = detector.detect(analysisFrame, templates)
            // The profile explicitly supplies the left stick's touch anchor. This works
            // both when the game exposes a fixed stick and when it creates a floating
            // stick on first touch; neither requires a permanent joystick graphic.
            val virtualStick = virtualJoystick?.let {
                    DetectedControl(
                        target = io.github.fate_grand_automata.football.ControlTarget.VIRTUAL_JOYSTICK,
                        centerX = it.anchorX,
                        centerY = it.anchorY,
                        width = it.radiusX * 2.0,
                        height = it.radiusY * 2.0
                    )
                }
            val controls = detectedControls + listOfNotNull(virtualStick)
            val detectedSignals = signalDetector?.detect(analysisFrame, signalTemplates) ?: ScreenSignals()
            val activeControlCount = controls.count {
                it.target in setOf(
                    io.github.fate_grand_automata.football.ControlTarget.PASS_BUTTON,
                    io.github.fate_grand_automata.football.ControlTarget.THROUGH_BALL_BUTTON,
                    io.github.fate_grand_automata.football.ControlTarget.SPRINT_BUTTON,
                    io.github.fate_grand_automata.football.ControlTarget.CLEAR_BALL_BUTTON
                )
            }
            return FootballHudScan(
                frameWidth = capturedFrame.width,
                frameHeight = capturedFrame.height,
                controls = controls,
                objects = objectDetector?.detect(analysisFrame, objectTemplates).orEmpty(),
                screenSignals = detectedSignals.copy(
                    gameplayHud = detectedSignals.gameplayHud || activeControlCount >= 3
                )
            )
        } finally {
            normalizedFrame?.close()
            capturedFrame.close()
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
