package io.github.fate_grand_automata.imaging

import io.github.lib_automata.Pattern

enum class FootballObjectKind {
    BALL,
    CONTROLLED_PLAYER,
    TEAMMATE,
    OPPONENT,
    PLAYER_INDICATOR,
    NEURAL_PLAYER
}

data class FootballObjectTemplate(
    val kind: FootballObjectKind,
    val pattern: Pattern,
    val minimumSimilarity: Double
) {
    init {
        require(minimumSimilarity in 0.0..1.0)
    }
}

data class FootballObjectDetection(
    val kind: FootballObjectKind,
    val centerX: Double,
    val centerY: Double,
    val width: Double,
    val height: Double,
    val confidence: Double
)

/**
 * Template-based object locator for user-calibrated ball, player and indicator crops.
 * This is intentionally a locator, not a trained object detector: animated or scaled
 * sprites may require several templates for different camera and zoom states.
 */
class FootballObjectTemplateDetector(
    private val maximumDetectionsPerTemplate: Int = 16,
    private val overlapThreshold: Double = 0.35
) {
    init {
        require(maximumDetectionsPerTemplate > 0)
        require(overlapThreshold in 0.0..1.0)
    }

    fun detect(frame: Pattern, templates: List<FootballObjectTemplate>): List<FootballObjectDetection> {
        require(frame.width > 0 && frame.height > 0) { "Screenshot frame is empty" }

        return templates.flatMap { template ->
            val matches = if (frame is DroidCvPattern) {
                frame.findMatches(template.pattern, template.minimumSimilarity, maximumDetectionsPerTemplate).toList()
            } else {
                frame.findMatches(template.pattern, template.minimumSimilarity)
                    .toList()
                    .take(maximumDetectionsPerTemplate)
            }
            matches.sortedByDescending { it.score }
                .map { match ->
                    val region = match.region
                    FootballObjectDetection(
                        kind = template.kind,
                        centerX = region.center.x.toDouble() / frame.width,
                        centerY = region.center.y.toDouble() / frame.height,
                        width = region.width.toDouble() / frame.width,
                        height = region.height.toDouble() / frame.height,
                        confidence = match.score
                    )
                }
        }.groupBy { it.kind }.values.flatMap { detections ->
            suppressOverlaps(detections)
        }
    }

    private fun suppressOverlaps(detections: List<FootballObjectDetection>): List<FootballObjectDetection> {
        val accepted = mutableListOf<FootballObjectDetection>()
        for (candidate in detections.sortedByDescending { it.confidence }) {
            if (accepted.none { intersectionOverUnion(it, candidate) > overlapThreshold }) {
                accepted += candidate
            }
        }
        return accepted
    }

    private fun intersectionOverUnion(a: FootballObjectDetection, b: FootballObjectDetection): Double {
        val aRegion = normalizedRegion(a)
        val bRegion = normalizedRegion(b)
        val left = maxOf(aRegion.left, bRegion.left)
        val top = maxOf(aRegion.top, bRegion.top)
        val right = minOf(aRegion.right, bRegion.right)
        val bottom = minOf(aRegion.bottom, bRegion.bottom)
        val intersection = maxOf(0.0, right - left) * maxOf(0.0, bottom - top)
        val union = aRegion.area + bRegion.area - intersection
        return if (union <= 0.0) 0.0 else intersection / union
    }

    private data class NormalizedRect(
        val left: Double,
        val top: Double,
        val right: Double,
        val bottom: Double
    ) {
        val area get() = (right - left) * (bottom - top)
    }

    private fun normalizedRegion(detection: FootballObjectDetection) = NormalizedRect(
        left = detection.centerX - detection.width / 2.0,
        top = detection.centerY - detection.height / 2.0,
        right = detection.centerX + detection.width / 2.0,
        bottom = detection.centerY + detection.height / 2.0
    )
}
