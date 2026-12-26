package io.github.fate_grand_automata.football

import kotlin.math.atan2

class FootballMovementDirectionResolver(
    private val minimumEntityConfidence: Double = 0.45
) {
    init {
        require(minimumEntityConfidence in 0.0..1.0)
    }

    fun resolve(
        action: GameAction,
        entities: List<TrackedEntity>,
        attackDirection: AttackDirection
    ): SwipeDirection? = when (action) {
        GameAction.CARRY_BALL -> attackDirection.toSwipeDirection()
        GameAction.CHASE_BALL, GameAction.PRESS, GameAction.CONTAIN -> directionToBall(entities)
        else -> null
    }

    private fun directionToBall(entities: List<TrackedEntity>): SwipeDirection? {
        val reliable = entities.filter { it.confidence >= minimumEntityConfidence }
        val ball = reliable.filter { it.type == TrackedEntityType.BALL }
            .maxByOrNull { it.confidence } ?: return null
        // Prefer the actual selected player. If its marker is temporarily occluded,
        // use the nearest detected teammate only as a directional proxy; never relabel it
        // as the controlled player. This keeps defensive chase/press commands actionable.
        val player = reliable.filter { it.type == TrackedEntityType.CONTROLLED_PLAYER }
            .maxByOrNull { it.confidence }
            ?: reliable.filter { it.type == TrackedEntityType.TEAMMATE }
                .minByOrNull { distance(it, ball) }
            ?: return null

        val dx = ball.x - player.x
        val dy = ball.y - player.y
        if (dx == 0.0 && dy == 0.0) return null

        val sector = ((Math.toDegrees(atan2(dy, dx)) + 360.0 + 22.5) % 360.0 / 45.0)
            .toInt() % 8
        return when (sector) {
            0 -> SwipeDirection.RIGHT
            1 -> SwipeDirection.DOWN_RIGHT
            2 -> SwipeDirection.DOWN
            3 -> SwipeDirection.DOWN_LEFT
            4 -> SwipeDirection.LEFT
            5 -> SwipeDirection.UP_LEFT
            6 -> SwipeDirection.UP
            else -> SwipeDirection.UP_RIGHT
        }
    }

    private fun distance(a: TrackedEntity, b: TrackedEntity): Double {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun AttackDirection.toSwipeDirection() = when (this) {
        AttackDirection.LEFT_TO_RIGHT -> SwipeDirection.RIGHT
        AttackDirection.RIGHT_TO_LEFT -> SwipeDirection.LEFT
        AttackDirection.TOP_TO_BOTTOM -> SwipeDirection.DOWN
        AttackDirection.BOTTOM_TO_TOP -> SwipeDirection.UP
    }
}
