package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.DetectedControl
import io.github.fate_grand_automata.football.ScreenSignals
import io.github.fate_grand_automata.football.VirtualJoystickProfile
import io.github.fate_grand_automata.football.TrackedEntity
import io.github.fate_grand_automata.football.TrackedEntityType
import io.github.lib_automata.ScreenshotService
import io.github.lib_automata.Size
import kotlin.math.hypot

/**
 * One-frame bridge between FGA screenshot capture, OpenCV templates and local neural vision.
 * Model output is fused into the same normalized object coordinate space as template matches.
 */
data class FootballHudScan(
    val frameWidth: Int,
    val frameHeight: Int,
    val controls: List<DetectedControl>,
    val objects: List<FootballObjectDetection> = emptyList(),
    val screenSignals: ScreenSignals = ScreenSignals(),
    val neuralDetections: List<RfDetrNanoLiteRt.Detection> = emptyList(),
    val neuralInferenceMs: Long = 0L,
    val neuralTileCount: Int = 0,
    val neuralBackend: String = "OFF",
    val neuralError: String? = null
) {
    val neuralPersonCount: Int get() =
        neuralDetections.count { it.cocoClassId == RfDetrNanoLiteRt.COCO_PERSON }

    val neuralBallCount: Int get() =
        neuralDetections.count { it.cocoClassId == RfDetrNanoLiteRt.COCO_SPORTS_BALL }
}

class FootballHudScanner(
    private val screenshots: ScreenshotService,
    private val detector: FootballTemplateDetector,
    private val templates: List<FootballControlTemplate>,
    private val objectDetector: FootballObjectTemplateDetector? = null,
    private val objectTemplates: List<FootballObjectTemplate> = emptyList(),
    private val signalDetector: FootballScreenSignalDetector? = null,
    private val signalTemplates: List<FootballScreenSignalTemplate> = emptyList(),
    private val virtualJoystick: VirtualJoystickProfile? = null,
    private val neuralDetector: RfDetrNanoLiteRt? = null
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
                return FootballHudScan(
                    frameWidth = capturedFrame.width,
                    frameHeight = capturedFrame.height,
                    controls = emptyList(),
                    neuralBackend = neuralDetector?.activeAccelerator?.name ?: "OFF",
                    neuralError = "Uncalibrated landscape aspect ratio"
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
            // The profile explicitly supplies the left stick's touch anchor.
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

            val templateObjects = objectDetector?.detect(analysisFrame, objectTemplates).orEmpty()
            var neuralDetections = emptyList<RfDetrNanoLiteRt.Detection>()
            var neuralInferenceMs = 0L
            var neuralTiles = 0
            var neuralError: String? = null
            if (neuralDetector != null && analysisFrame is DroidCvPattern) {
                val bitmap = analysisFrame.asBitmap()
                try {
                    val result = neuralDetector.detect(bitmap)
                    neuralDetections = result.detections
                    neuralInferenceMs = result.inferenceMs
                    neuralTiles = result.tileCount
                } catch (error: Throwable) {
                    neuralError = error.message ?: error.javaClass.simpleName
                } finally {
                    bitmap.recycle()
                }
            }

            val fusedObjects = fuseObjects(templateObjects, neuralDetections)
            return FootballHudScan(
                frameWidth = capturedFrame.width,
                frameHeight = capturedFrame.height,
                controls = controls,
                objects = fusedObjects,
                screenSignals = detectedSignals.copy(
                    // A single gameplay control, calibrated pitch object, neural ball, or paired
                    // clock/scoreboard is sufficient evidence of a live match. Do not stay UNKNOWN
                    // simply because buttons are occluded while the pitch is still visible.
                    gameplayHud = detectedSignals.gameplayHud ||
                        activeControlCount >= 1 ||
                        hasGameplayObjectEvidence(fusedObjects) ||
                        (detectedSignals.matchClock && detectedSignals.scoreboard)
                ),
                neuralDetections = neuralDetections,
                neuralInferenceMs = neuralInferenceMs,
                neuralTileCount = neuralTiles,
                neuralBackend = neuralDetector?.activeAccelerator?.name ?: "OFF",
                neuralError = neuralError
            )
        } finally {
            normalizedFrame?.close()
            capturedFrame.close()
        }
    }

    /**
     * RF-DETR sports-ball boxes feed the tactical observation. Person boxes refine
     * known OpenCV player labels; unknown people stay unclassified until kit calibration.
     */
    private fun fuseObjects(
        templates: List<FootballObjectDetection>,
        neural: List<RfDetrNanoLiteRt.Detection>
    ): List<FootballObjectDetection> {
        val result = templates.toMutableList()
        val neuralBalls = neural.filter { it.cocoClassId == RfDetrNanoLiteRt.COCO_SPORTS_BALL }
        for (ball in neuralBalls) {
            val candidate = ball.toObjectDetection(FootballObjectKind.BALL)
            val index = result.indices
                .filter { result[it].kind == FootballObjectKind.BALL }
                .minByOrNull { distance(result[it], candidate) }
            if (index == null || distance(result[index], candidate) > BALL_FUSION_RADIUS) {
                result += candidate
            } else if (candidate.confidence > result[index].confidence) {
                result[index] = candidate
            }
        }

        val neuralPeople = neural.filter { it.cocoClassId == RfDetrNanoLiteRt.COCO_PERSON }
        for (person in neuralPeople) {
            val candidate = person.toObjectDetection(FootballObjectKind.NEURAL_PLAYER)
            val index = result.indices
                .filter {
                    result[it].kind == FootballObjectKind.CONTROLLED_PLAYER ||
                        result[it].kind == FootballObjectKind.TEAMMATE ||
                        result[it].kind == FootballObjectKind.OPPONENT
                }
                .minByOrNull { distance(result[it], candidate) }
            if (index == null || distance(result[index], candidate) > PLAYER_FUSION_RADIUS) {
                result += candidate
            } else {
                val known = result[index]
                result[index] = known.copy(
                    centerX = candidate.centerX,
                    centerY = candidate.centerY,
                    width = candidate.width,
                    height = candidate.height,
                    confidence = maxOf(known.confidence, candidate.confidence)
                )
            }
        }
        return SelectedPlayerAssociator.associate(result)
    }

    private fun RfDetrNanoLiteRt.Detection.toObjectDetection(
        kind: FootballObjectKind
    ) = FootballObjectDetection(
        kind = kind,
        centerX = centerX,
        centerY = centerY,
        width = width,
        height = height,
        confidence = confidence.toDouble()
    )

    private fun distance(a: FootballObjectDetection, b: FootballObjectDetection): Double =
        hypot(a.centerX - b.centerX, a.centerY - b.centerY)

    companion object {
        const val BALL_FUSION_RADIUS = 0.035
        const val PLAYER_FUSION_RADIUS = 0.08
    }
}

/** Converts located visual objects into the platform-independent match model. */
fun FootballHudScan.toTrackedEntities(): List<TrackedEntity> = objects.mapNotNull { detection ->
    val type = when (detection.kind) {
        FootballObjectKind.BALL -> TrackedEntityType.BALL
        FootballObjectKind.CONTROLLED_PLAYER -> TrackedEntityType.CONTROLLED_PLAYER
        FootballObjectKind.TEAMMATE -> TrackedEntityType.TEAMMATE
        FootballObjectKind.OPPONENT -> TrackedEntityType.OPPONENT
        FootballObjectKind.PLAYER_INDICATOR,
        FootballObjectKind.NEURAL_PLAYER -> null
    } ?: return@mapNotNull null

    TrackedEntity(
        type = type,
        x = detection.centerX,
        y = detection.centerY,
        confidence = detection.confidence
    )
}


/** Calibrated pitch objects are an independent indication that the live match is visible. */
internal fun hasGameplayObjectEvidence(objects: List<FootballObjectDetection>): Boolean =
    objects.any {
        it.kind == FootballObjectKind.BALL ||
            it.kind == FootballObjectKind.CONTROLLED_PLAYER ||
            it.kind == FootballObjectKind.TEAMMATE ||
            it.kind == FootballObjectKind.OPPONENT
    }
