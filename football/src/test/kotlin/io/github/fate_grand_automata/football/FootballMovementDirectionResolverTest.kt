package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FootballMovementDirectionResolverTest {
    private val resolver = FootballMovementDirectionResolver()

    @Test
    fun chaseBallUsesRelativeBallPosition() {
        val direction = resolver.resolve(
            action = GameAction.CHASE_BALL,
            entities = listOf(
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.5, 0.5, 0.95),
                TrackedEntity(TrackedEntityType.BALL, 0.7, 0.3, 0.98)
            ),
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(SwipeDirection.UP_RIGHT, direction)
    }

    @Test
    fun carryBallUsesConfiguredAttackDirection() {
        assertEquals(
            SwipeDirection.LEFT,
            resolver.resolve(
                GameAction.CARRY_BALL,
                emptyList(),
                AttackDirection.RIGHT_TO_LEFT
            )
        )
    }

    @Test
    fun defensivePressUsesTheBallVectorForJoystickMovement() {
        val direction = resolver.resolve(
            action = GameAction.PRESS,
            entities = listOf(
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.6, 0.6, 0.95),
                TrackedEntity(TrackedEntityType.BALL, 0.4, 0.5, 0.98)
            ),
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(SwipeDirection.UP_LEFT, direction)
    }

    @Test
    fun containAlsoMovesTowardTheBall() {
        val direction = resolver.resolve(
            action = GameAction.CONTAIN,
            entities = listOf(
                TrackedEntity(TrackedEntityType.CONTROLLED_PLAYER, 0.6, 0.4, 0.95),
                TrackedEntity(TrackedEntityType.BALL, 0.5, 0.5, 0.98)
            ),
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(SwipeDirection.DOWN_LEFT, direction)
    }

    @Test
    fun defensivePressUsesNearestTeammateAsDirectionProxyWhenSelectedPlayerIsOccluded() {
        val direction = resolver.resolve(
            action = GameAction.PRESS,
            entities = listOf(
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.6, 0.6, 0.9),
                TrackedEntity(TrackedEntityType.TEAMMATE, 0.8, 0.8, 0.8),
                TrackedEntity(TrackedEntityType.BALL, 0.4, 0.4, 0.98)
            ),
            attackDirection = AttackDirection.LEFT_TO_RIGHT
        )

        assertEquals(SwipeDirection.UP_LEFT, direction)
    }

    @Test
    fun chaseBallWithoutPlayerOrBallDoesNotGuessDirection() {
        assertNull(
            resolver.resolve(
                GameAction.CHASE_BALL,
                emptyList(),
                AttackDirection.LEFT_TO_RIGHT
            )
        )
    }
}
