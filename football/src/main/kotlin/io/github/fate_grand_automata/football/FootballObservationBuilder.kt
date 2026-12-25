package io.github.fate_grand_automata.football

import kotlin.math.sqrt

enum class TrackedEntityType {
    BALL,
    CONTROLLED_PLAYER,
    TEAMMATE,
    OPPONENT
}

enum class AttackDirection {
    LEFT_TO_RIGHT,
    RIGHT_TO_LEFT,
    TOP_TO_BOTTOM,
    BOTTOM_TO_TOP
}

data class TrackedEntity(
    val type: TrackedEntityType,
    val x: Double,
    val y: Double,
    val confidence: Double
) {
    init {
        require(x in 0.0..1.0 && y in 0.0..1.0)
        require(confidence in 0.0..1.0)
    }
}

data class PitchBounds(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double
) {
    init {
        require(left in 0.0..1.0 && right in 0.0..1.0 && left < right)
        require(top in 0.0..1.0 && bottom in 0.0..1.0 && top < bottom)
    }

    val width get() = right - left
    val height get() = bottom - top
}

class FootballObservationBuilder(
    private val minimumEntityConfidence: Double = 0.45,
    private val possessionRadius: Double = 0.055,
    private val pressureRadius: Double = 0.18,
    private val laneHalfWidth: Double = 0.045
) {
    init {
        require(minimumEntityConfidence in 0.0..1.0)
        require(possessionRadius > 0.0 && pressureRadius > 0.0 && laneHalfWidth > 0.0)
    }

    fun build(
        phase: MatchPhase,
        entities: List<TrackedEntity>,
        pitch: PitchBounds,
        attackDirection: AttackDirection,
        autoPlayEnabled: Boolean = false
    ): MatchObservation {
        if (phase != MatchPhase.IN_PLAY) {
            return MatchObservation(phase = phase, possession = Possession.UNKNOWN, autoPlayEnabled = autoPlayEnabled)
        }

        val reliable = entities.filter { it.confidence >= minimumEntityConfidence }
        val ball = reliable.filter { it.type == TrackedEntityType.BALL }.maxByOrNull { it.confidence }
            ?: return MatchObservation(phase = phase, possession = Possession.UNKNOWN, autoPlayEnabled = autoPlayEnabled)

        val controlled = reliable.filter { it.type == TrackedEntityType.CONTROLLED_PLAYER }
            .maxByOrNull { it.confidence }
        val teammates = reliable.filter { it.type == TrackedEntityType.TEAMMATE }
        val opponents = reliable.filter { it.type == TrackedEntityType.OPPONENT }
        val ownPlayers = listOfNotNull(controlled) + teammates

        val nearestOwn = ownPlayers.minByOrNull { distance(it, ball) }
        val nearestOpponent = opponents.minByOrNull { distance(it, ball) }
        val ownDistance = nearestOwn?.let { distance(it, ball) }
        val opponentDistance = nearestOpponent?.let { distance(it, ball) }
        val possession = when {
            ownDistance != null && ownDistance <= possessionRadius &&
                (opponentDistance == null || ownDistance <= opponentDistance) -> Possession.PLAYER
            opponentDistance != null && opponentDistance <= possessionRadius -> Possession.OPPONENT
            else -> Possession.LOOSE
        }

        val reference = controlled ?: nearestOwn
        val attackProgress = progress(ball.x, ball.y, pitch, attackDirection)
        val pressureTarget = reference ?: ball
        val nearestPressure = opponents.minOfOrNull { distance(it, pressureTarget) }
        val pressure = nearestPressure?.let { (1.0 - it / pressureRadius).coerceIn(0.0, 1.0) } ?: 0.0

        val forwardLaneOpen = isForwardLaneOpen(pressureTarget, opponents, pitch, attackDirection)
        val teammateAvailable = reference?.let { referencePlayer ->
            teammates.any { teammate ->
                progress(teammate.x, teammate.y, pitch, attackDirection) >
                    progress(referencePlayer.x, referencePlayer.y, pitch, attackDirection) &&
                    distance(teammate, referencePlayer) <= 0.35
            }
        } ?: false

        val nearOwnGoal = attackProgress <= 0.18
        val opponentThreat = if (possession == Possession.OPPONENT) {
            (1.0 - attackProgress).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        return MatchObservation(
            phase = phase,
            possession = possession,
            attackProgress = attackProgress,
            pressure = pressure,
            opponentThreat = opponentThreat,
            forwardLaneOpen = forwardLaneOpen,
            teammateAvailable = teammateAvailable,
            nearOwnGoal = nearOwnGoal,
            autoPlayEnabled = autoPlayEnabled
        )
    }

    private fun progress(x: Double, y: Double, pitch: PitchBounds, direction: AttackDirection): Double {
        val raw = when (direction) {
            AttackDirection.LEFT_TO_RIGHT -> (x - pitch.left) / pitch.width
            AttackDirection.RIGHT_TO_LEFT -> (pitch.right - x) / pitch.width
            AttackDirection.TOP_TO_BOTTOM -> (y - pitch.top) / pitch.height
            AttackDirection.BOTTOM_TO_TOP -> (pitch.bottom - y) / pitch.height
        }
        return raw.coerceIn(0.0, 1.0)
    }

    private fun isForwardLaneOpen(
        player: TrackedEntity,
        opponents: List<TrackedEntity>,
        pitch: PitchBounds,
        direction: AttackDirection
    ): Boolean {
        val end = when (direction) {
            AttackDirection.LEFT_TO_RIGHT -> pitch.right to player.y
            AttackDirection.RIGHT_TO_LEFT -> pitch.left to player.y
            AttackDirection.TOP_TO_BOTTOM -> player.x to pitch.bottom
            AttackDirection.BOTTOM_TO_TOP -> player.x to pitch.top
        }
        val start = player.x to player.y
        return opponents.none { point ->
            distanceToSegment(point.x to point.y, start, end) <= laneHalfWidth
        }
    }

    private fun distance(a: TrackedEntity, b: TrackedEntity): Double =
        sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))

    private fun distanceToSegment(
        point: Pair<Double, Double>,
        start: Pair<Double, Double>,
        end: Pair<Double, Double>
    ): Double {
        val dx = end.first - start.first
        val dy = end.second - start.second
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) {
            return sqrt((point.first - start.first) * (point.first - start.first) +
                (point.second - start.second) * (point.second - start.second))
        }
        val t = (((point.first - start.first) * dx + (point.second - start.second) * dy) /
            lengthSquared).coerceIn(0.0, 1.0)
        val nearestX = start.first + t * dx
        val nearestY = start.second + t * dy
        return sqrt((point.first - nearestX) * (point.first - nearestX) +
            (point.second - nearestY) * (point.second - nearestY))
    }
}
