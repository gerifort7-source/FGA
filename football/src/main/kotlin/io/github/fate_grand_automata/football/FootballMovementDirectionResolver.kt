package io.github.fate_grand_automata.football

import kotlin.math.atan2
import kotlin.math.roundToInt

class FootballMovementDirectionResolver {
    fun resolve(
        action: GameAction,
        entities: List<TrackedEntity>,
        attackDirection: AttackDirection
    ): SwipeDirection? = when (action) {
        GameAction.CARRY_BALL -> attackDirection.toSwipeDirection()
        GameAction.CHASE_BALL -> directionToBall(entities)
        else -> null
    }

    private fun directionToBall(entities: List<TrackedEntity>): SwipeDirection? {
        val ball = entities.filter { it.type == TrackedEntityType.BALL }
            .maxByOrNull { it.confidence } ?: return null
        val player = entities.filter { it.type == TrackedEntityType.CONTROLLED_PLAYER }
            .maxByOrNull { it.confidence } ?: return null

        val dx = ball.x - player.x
        val dy = ball.y - player.y
        if (dx == 0.0 && dy == 0.0) return null

        val sector = ((Math.toDegrees(atan2(dy, dx)) + 360.0 + 22.5) % 360.0 / 45.0)
            .roundToInt() % 8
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

    private fun AttackDirection.toSwipeDirection() = when (this) {
        AttackDirection.LEFT_TO_RIGHT -> SwipeDirection.RIGHT
        AttackDirection.RIGHT_TO_LEFT -> SwipeDirection.LEFT
        AttackDirection.TOP_TO_BOTTOM -> SwipeDirection.DOWN
        AttackDirection.BOTTOM_TO_TOP -> SwipeDirection.UP
    }
}
