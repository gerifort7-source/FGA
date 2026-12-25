package io.github.fate_grand_automata.football

import io.github.fate_grand_automata.imaging.toTrackedEntities

data class FootballDecisionFrame(
    val frame: FootballFrameObservation,
    val intent: ActionIntent,
    val command: TouchCommand
)

/**
 * Coordinates one-frame perception, tactical decision and control mapping.
 * It does not own a timer or start matches; callers decide when to analyze and
 * when to submit a command.
 */
class FootballMatchController(
    private val observer: FootballMatchObserver,
    private val decisionEngine: FootballDecisionEngine = FootballDecisionEngine(),
    private val actionMapper: FootballActionMapper = FootballActionMapper(),
    private val movementResolver: FootballMovementDirectionResolver = FootballMovementDirectionResolver(),
    private val minimumDispatchConfidence: Double = 0.6,
    private val cornerKickController: FootballCornerKickController? = null,
    private val cornerPenaltyArea: NormalizedBounds? = null,
    private val cornerPreferredGoalZone: NormalizedBounds? = null
) {
    init {
        require(minimumDispatchConfidence in 0.0..1.0)
    }

    fun analyzeFrame(
        mode: FootballMode,
        pitch: PitchBounds,
        attackDirection: AttackDirection
    ): FootballDecisionFrame {
        val frame = observer.observe(pitch, attackDirection)
        val intent = decisionEngine.decide(mode, frame.match)
        val movementDirection = movementResolver.resolve(
            action = intent.action,
            entities = frame.scan.toTrackedEntities(),
            attackDirection = attackDirection
        )
        val command = actionMapper.map(
            intent = intent,
            detectedControls = frame.scan.controls,
            joystickDirection = movementDirection,
            autoPlayEnabled = frame.match.autoPlayEnabled
        )
        return FootballDecisionFrame(frame, intent, command)
    }

    /**
     * Submits one analyzed command through the existing gesture executor.
     * Returns true only when a command was submitted, not when the game accepted it.
     */
    fun dispatch(
        decision: FootballDecisionFrame,
        executor: FootballGestureExecutor
    ): Boolean {
        if (decision.frame.phase == MatchPhase.CORNER_KICK) {
            val area = cornerPenaltyArea ?: return false
            val cornerController = cornerKickController ?: return false
            return cornerController.selectAndTap(
                entities = decision.frame.scan.toTrackedEntities(),
                penaltyArea = area,
                preferredGoalZone = cornerPreferredGoalZone
            ).tapped
        }

        if (decision.frame.phase != MatchPhase.IN_PLAY) return false

        val command = decision.command
        if (command.gesture == GestureType.NO_OP ||
            command.confidence < minimumDispatchConfidence
        ) {
            return false
        }

        val control = decision.frame.scan.controls.firstOrNull { it.target == command.target }
            ?: return false

        executor.execute(command, control)
        return true
    }
}
