package io.github.fate_grand_automata.imaging

import io.github.fate_grand_automata.football.ControlTarget
import io.github.fate_grand_automata.football.DetectedControl
import io.github.fate_grand_automata.football.DirectionalHint
import io.github.fate_grand_automata.football.SwipeDirection
import io.github.lib_automata.Pattern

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
    val arrowTemplates: Map<SwipeDirection, Pattern> = emptyMap()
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
            val match = frame.findBestMatch(template.button, buttonThreshold) ?: return@mapNotNull null
            val region = match.region

            val arrowHint = if (template.arrowTemplates.isEmpty()) {
                null
            } else {
                frame.crop(region).use { buttonCrop ->
                    template.arrowTemplates.mapNotNull { (direction, arrowPattern) ->
                        buttonCrop.findBestMatch(arrowPattern, arrowThreshold)
                            ?.let { DirectionalHint(direction, it.score) }
                    }.maxByOrNull { it.confidence }
                }
            }

            DetectedControl(
                target = template.target,
                centerX = region.center.x.toDouble() / frame.width,
                centerY = region.center.y.toDouble() / frame.height,
                width = region.width.toDouble() / frame.width,
                height = region.height.toDouble() / frame.height,
                directionalHint = arrowHint
            )
        }
    }
}
