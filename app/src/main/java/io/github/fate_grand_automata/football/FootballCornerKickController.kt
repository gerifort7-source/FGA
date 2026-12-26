package io.github.fate_grand_automata.football

/**
 * Joins team/player observations, corner target ranking and a single pitch tap.
 * The caller must only invoke this after confirming the corner-selection screen.
 */
class FootballCornerKickController(
    private val candidateBuilder: CornerKickCandidateBuilder = CornerKickCandidateBuilder(),
    private val planner: CornerKickPlanner = CornerKickPlanner(),
    private val gestureExecutor: FootballGestureExecutor
) {
    fun selectAndTap(
        entities: List<TrackedEntity>,
        penaltyArea: NormalizedBounds,
        preferredGoalZone: NormalizedBounds? = null
    ): CornerKickTapResult {
        val candidates = candidateBuilder.build(entities, penaltyArea)
        val selection = planner.select(candidates, penaltyArea, preferredGoalZone)
            ?: return CornerKickTapResult(null, false, "No unambiguous corner target")

        val tapped = gestureExecutor.tapAt(selection.target, selection.confidence)
        return CornerKickTapResult(
            selection = selection,
            tapped = tapped,
            reason = if (tapped) selection.reason else "Target confidence below tap threshold"
        )
    }
}

data class CornerKickTapResult(
    val selection: CornerTargetSelection?,
    val tapped: Boolean,
    val reason: String
)
