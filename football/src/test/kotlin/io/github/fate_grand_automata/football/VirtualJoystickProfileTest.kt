package io.github.fate_grand_automata.football

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VirtualJoystickProfileTest {
    @Test
    fun floatingStickDefaultsToLeftLowerZone() {
        val profile = VirtualJoystickProfile()

        assertEquals(VirtualJoystickMode.FLOATING, profile.mode)
        assertEquals(0.15, profile.anchorX)
        assertEquals(0.76, profile.anchorY)
        assertEquals(600L, profile.moveDurationMs)
    }

    @Test
    fun rejectsAnchorOutsideLeftMovementZone() {
        assertFailsWith<IllegalArgumentException> {
            VirtualJoystickProfile(anchorX = 0.72)
        }
    }

    @Test
    fun rejectsUnsafeMovementDuration() {
        assertFailsWith<IllegalArgumentException> {
            VirtualJoystickProfile(moveDurationMs = 100L)
        }
    }
}
