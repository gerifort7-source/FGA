package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.ControlTarget
import io.github.fate_grand_automata.football.DetectedControl
import io.github.fate_grand_automata.football.DirectionalHint
import io.github.fate_grand_automata.football.SwipeDirection
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.fate_grand_automata.football.NormalizedBounds

/**
 * Template-based first-pass HUD detector.
 *
 * Templates must be captured from the user's own FC Mobile layout and at a
 * compatible scale. It deliberately does not ship guessed coordinates or
 * assume that every player uses the same button arrangement.
 */
data class FootballControlTemplate(
    val target: ControlTarget,
    val button: Pattern,
    val arrowTemplates: Map<SwipeDirection, Pattern> = emptyMap(),
    val searchRegion: NormalizedBounds? = FcMobileLandscapeProfile.searchRegion(target),
    val minimumSimilarity: Double = 0.82
)

class FootballTemplateDetector(
    private val buttonThreshold: Double = 0.82,
    private val arrowThreshold: Double = 0.78
) {
    init {
        require(buttonThreshold in 0.0..1.0)
        require(arrowThreshold in 0.0..1.0)
    }

    fun detect(frame: Pattern, templates: List<FootballControlTemplate>): List<DetectedControl> {
        require(frame.width > 0 && frame.height > 0) { "Screenshot frame is empty" }

        return templates.mapNotNull { template ->
            require(template.minimumSimilarity in 0.0..1.0)
            val search = template.searchRegion?.takeIf {
                FcMobileLandscapeProfile.isCompatibleLandscape(frame.width, frame.height)
            }
            val matchedRegion = if (search == null) {
                frame.findBestMatch(template.button, template.minimumSimilarity)?.region
            } else {
                val x = (search.left * frame.width).toInt().coerceIn(0, frame.width - 1)
                val y = (search.top * frame.height).toInt().coerceIn(0, frame.height - 1)
                val right = (search.right * frame.width).toInt().coerceIn(x + 1, frame.width)
                val bottom = (search.bottom * frame.height).toInt().coerceIn(y + 1, frame.height)
                val searchRect = Region(x, y, right - x, bottom - y)
                frame.crop(searchRect).use { crop ->
                    val local = crop.findBestMatch(template.button, template.minimumSimilarity)?.region
                    local?.let { Region(x + it.x, y + it.y, it.width, it.height) }
                }
            } ?: return@mapNotNull null

            val arrowHint = if (template.arrowTemplates.isEmpty()) {
                emptyMap()
            } else {
                val horizontalPadding = (matchedRegion.width * 0.4).toInt()
                val verticalPadding = (matchedRegion.height * 0.4).toInt()
                val arrowLeft = (matchedRegion.x - horizontalPadding).coerceAtLeast(0)
                val arrowTop = (matchedRegion.y - verticalPadding).coerceAtLeast(0)
                val arrowRight = (matchedRegion.x + matchedRegion.width + horizontalPadding)
                    .coerceAtMost(frame.width)
                val arrowBottom = (matchedRegion.y + matchedRegion.height + verticalPadding)
                    .coerceAtMost(frame.height)
                val arrowSearchRegion = Region(
                    arrowLeft,
                    arrowTop,
                    arrowRight - arrowLeft,
                    arrowBottom - arrowTop
                )
                frame.crop(arrowSearchRegion).use { arrowCrop ->
                    template.arrowTemplates.mapNotNull { (direction, arrowPattern) ->
                        arrowCrop.findBestMatch(arrowPattern, arrowThreshold)
                            ?.let { direction to it.score }
                    }.toMap()
                }
            }

            val bestArrowHint = arrowHint.maxByOrNull { it.value }
                ?.let { (direction, confidence) -> DirectionalHint(direction, confidence) }

            DetectedControl(
                target = template.target,
                centerX = matchedRegion.center.x.toDouble() / frame.width,
                centerY = matchedRegion.center.y.toDouble() / frame.height,
                width = matchedRegion.width.toDouble() / frame.width,
                height = matchedRegion.height.toDouble() / frame.height,
                directionalHint = bestArrowHint,
                directionalHints = arrowHint
            )
        }
    }
}