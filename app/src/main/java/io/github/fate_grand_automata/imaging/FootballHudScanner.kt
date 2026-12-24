package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.DetectedControl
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
    val objects: List<FootballObjectDetection> = emptyList()
)

class FootballHudScanner(
    private val screenshots: ScreenshotService,
    private val detector: FootballTemplateDetector,
    private val templates: List<FootballControlTemplate>,
    private val objectDetector: FootballObjectTemplateDetector? = null,
    private val objectTemplates: List<FootballObjectTemplate> = emptyList()
) {
    fun scan(): FootballHudScan {
        val frame = screenshots.takeScreenshot()
        return FootballHudScan(
            frameWidth = frame.width,
            frameHeight = frame.height,
            controls = detector.detect(frame, templates),
            objects = objectDetector?.detect(frame, objectTemplates).orEmpty()
        )
    }
}
