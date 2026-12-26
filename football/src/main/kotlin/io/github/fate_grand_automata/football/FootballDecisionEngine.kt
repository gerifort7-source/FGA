package io.github.fate_grand_automata.football

/**
 * Game modes supported by the FC Mobile decision layer.
 * The selected mode is explicit; the engine never guesses a mode from a screenshot.
 */
enum class FootballMode {
    HEAD_TO_HEAD,
    VS_ATTACK,
    MANAGER
}

enum class MatchPhase {
    UNKNOWN,
    MENU,
    KICKOFF,
    CORNER_KICK,
    FREE_KICK,
    PENALTY,
    THROW_IN,
    GOAL_KICK,
    IN_PLAY,
    PAUSED,
    REPLAY,
    RESULT
}

enum class Possession {
    PLAYER,
    OPPONENT,
    LOOSE,
    UNKNOWN
}

enum class GameAction {
    WAIT,
    CARRY_BALL,
    PASS,
    PASS_AND_GO,
    LOB_PASS,
    DRIVEN_PASS,
    DRIVEN_LOB_PASS,
    THROUGH_BALL,
    THROUGH_LOB,
    TRIGGER_RUN,
    LOW_CROSS,
    GROUND_CROSS,
    SHOOT,
    FINESSE_SHOT,
    CHIP_SHOT,
    POWER_SHOT,
    FAKE_SHOT,
    SPRINT,
    CHASE_BALL,
    SWITCH_PLAYER,
    CONTAIN,
    PRESS,
    TACKLE,
    CLEAR_BALL,
    SLIDE_TACKLE,
    SECOND_DEFENDER,
    GK_RUSH
}

/**
 * Signals are deliberately semantic. A later OpenCV layer will produce these from
 * screen regions/templates; the decision layer remains independent of Android and pixels.
 */
data class ScreenSignals(
    val resultPanel: Boolean = false,
    val pausePanel: Boolean = false,
    val replayIndicator: Boolean = false,
    val kickoffOverlay: Boolean = false,
    val cornerKickOverlay: Boolean = false,
    val freeKickOverlay: Boolean = false,
    val penaltyOverlay: Boolean = false,
    val throwInOverlay: Boolean = false,
    val goalKickOverlay: Boolean = false,
    val matchClock: Boolean = false,
    val scoreboard: Boolean = false,
    val gameplayHud: Boolean = false
)

class ScreenPhaseClassifier {
    fun classify(signals: ScreenSignals): MatchPhase = when {
        signals.resultPanel -> MatchPhase.RESULT
        signals.pausePanel -> MatchPhase.PAUSED
        signals.replayIndicator -> MatchPhase.REPLAY
        signals.cornerKickOverlay -> MatchPhase.CORNER_KICK
        signals.freeKickOverlay -> MatchPhase.FREE_KICK
        signals.penaltyOverlay -> MatchPhase.PENALTY
        signals.throwInOverlay -> MatchPhase.THROW_IN
        signals.goalKickOverlay -> MatchPhase.GOAL_KICK
        signals.kickoffOverlay -> MatchPhase.KICKOFF
        signals.gameplayHud -> MatchPhase.IN_PLAY
        else -> MatchPhase.UNKNOWN
    }
}

/**
 * Normalized observations supplied by the vision layer.
 * Values must be in [0, 1]; invalid values are rejected instead of silently clamped.
 */
data class MatchObservation(
    val phase: MatchPhase,
    val possession: Possession,
    val attackProgress: Double = 0.0,
    val pressure: Double = 0.0,
    val opponentThreat: Double = 0.0,
    val forwardLaneOpen: Boolean = false,
    val teammateAvailable: Boolean = false,
    val playerStamina: Double = 1.0,
    val nearOwnGoal: Boolean = false
) {
    init {
        require(attackProgress in 0.0..1.0) { "attackProgress must be in [0, 1]" }
        require(pressure in 0.0..1.0) { "pressure must be in [0, 1]" }
        require(opponentThreat in 0.0..1.0) { "opponentThreat must be in [0, 1]" }
        require(playerStamina in 0.0..1.0) { "playerStamina must be in [0, 1]" }
    }
}

data class ActionIntent(
    val action: GameAction,
    val confidence: Double,
    val reason: String
)

/**
 * Conservative, deterministic first-pass policy.
 * It proposes an action only; it does not dispatch taps or bypass game protections.
 */
class FootballDecisionEngine(
    private val minimumConfidence: Double = 0.55
) {
    init {
        require(minimumConfidence in 0.0..1.0)
    }

    fun decide(mode: FootballMode, observation: MatchObservation): ActionIntent {
        if (mode == FootballMode.MANAGER) {
            return ActionIntent(
                GameAction.WAIT,
                1.0,
                "Manager Mode is an AI-simulated match; direct player controls are not used"
            )
        }

        if (observation.phase != MatchPhase.IN_PLAY) {
            return ActionIntent(GameAction.WAIT, 1.0, "Match is not in active play")
        }

        if (mode == FootballMode.VS_ATTACK && observation.possession == Possession.OPPONENT) {
            return ActionIntent(
                GameAction.WAIT,
                1.0,
                "VS Attack alternates attacking chances; do not issue H2H defensive controls"
            )
        }

        return when (observation.possession) {
            Possession.LOOSE ->
                ActionIntent(GameAction.CHASE_BALL, 0.72, "Ball possession is loose")

            Possession.OPPONENT -> defend(observation)

            Possession.PLAYER -> attack(mode, observation)

            Possession.UNKNOWN ->
                if (mode == FootballMode.HEAD_TO_HEAD) {
                    // In H2H the selected player is still controllable through the left stick
                    // even when sprite/ball recognition fails. Do not deadlock the whole
                    // autopilot on UNKNOWN: send a conservative forward movement command.
                    ActionIntent(
                        GameAction.CARRY_BALL,
                        UNKNOWN_POSSESSION_MOVEMENT_CONFIDENCE,
                        "Perception fallback: move the selected player toward the calibrated attack direction"
                    )
                } else {
                    ActionIntent(GameAction.WAIT, 0.35, "Possession is not clear in VS Attack")
                }
        }.let { intent ->
            if (intent.confidence < minimumConfidence) {
                ActionIntent(GameAction.WAIT, intent.confidence, "Below confidence threshold: ${intent.reason}")
            } else {
                intent
            }
        }
    }

    private fun defend(observation: MatchObservation): ActionIntent = when {
        observation.nearOwnGoal && observation.opponentThreat >= 0.8 ->
            ActionIntent(GameAction.CONTAIN, 0.84, "High immediate threat near own goal")

        observation.opponentThreat >= 0.65 ->
            ActionIntent(GameAction.PRESS, 0.7, "Opponent is building a dangerous attack")

        else ->
            // SWITCH_PLAYER_BUTTON is not part of the required profile. Keep the
            // controlled defender moving toward the detected ball using the joystick.
            ActionIntent(GameAction.PRESS, 0.62, "Close down the ball carrier with the joystick")
    }

    companion object {
        const val UNKNOWN_POSSESSION_MOVEMENT_CONFIDENCE = 0.62
    }

    private fun attack(mode: FootballMode, observation: MatchObservation): ActionIntent {
        if (observation.nearOwnGoal && observation.pressure >= 0.72) {
            return ActionIntent(GameAction.CLEAR_BALL, 0.8, "Clear the ball under pressure in the defensive third")
        }

        if (observation.attackProgress >= 0.82 && observation.forwardLaneOpen) {
            return ActionIntent(GameAction.SHOOT, 0.78, "Advanced attacking position with an open lane")
        }

        if (observation.pressure >= 0.78 && observation.teammateAvailable) {
            return ActionIntent(GameAction.PASS, 0.76, "High pressure; release the ball")
        }

        if (observation.forwardLaneOpen && observation.teammateAvailable && observation.attackProgress < 0.72) {
            return ActionIntent(GameAction.THROUGH_BALL, 0.68, "Forward lane and teammate are available")
        }

        if (mode == FootballMode.VS_ATTACK && observation.attackProgress >= 0.65) {
            return ActionIntent(GameAction.SHOOT, 0.6, "VSA prioritizes quick shot opportunities")
        }

        if (observation.playerStamina < 0.2) {
            return ActionIntent(GameAction.CARRY_BALL, 0.6, "Conserve stamina instead of sprinting")
        }

        return ActionIntent(GameAction.CARRY_BALL, 0.64, "No higher-priority passing or shooting option")
    }
}
