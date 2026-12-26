package io.github.fate_grand_automata.football

import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import kotlin.test.Test
import kotlin.test.assertEquals

class FootballGestureExecutorTest {
    private class RecordingGestures : GestureService {
        var dragStart: Location? = null
        var dragEnd: Location? = null
        var dragDurationMs: Long? = null

        override fun swipe(start: Location, end: Location) = Unit
        override fun click(location: Location, times: Int) = Unit
        override fun hold(location: Location, durationMs: Long) = Unit
        override fun drag(start: Location, end: Location, durationMs: Long) {
            dragStart = start
            dragEnd = end
            dragDurationMs = durationMs
        }
        override fun close() = Unit
    }

    @Test
    fun joystickMoveUsesSustainedDragFromFloatingAnchor() {
        val gestures = RecordingGestures()
        val executor = FootballGestureExecutor(
            gestures = gestures,
            screenWidth = 2048,
            screenHeight = 916,
            joystickMoveDurationMs = 600L
        )
        val control = DetectedControl(
            target = ControlTarget.VIRTUAL_JOYSTICK,
            centerX = 0.15,
            centerY = 0.76,
            width = 0.08,
            height = 0.16
        )
        val command = TouchCommand(
            target = ControlTarget.VIRTUAL_JOYSTICK,
            gesture = GestureType.JOYSTICK_MOVE,
            direction = SwipeDirection.RIGHT,
            confidence = 0.9,
            reason = "Manual joystick movement"
        )

        executor.execute(command, control)

        assertEquals(Location(307, 696), gestures.dragStart)
        assertEquals(600L, gestures.dragDurationMs)
        assertEquals(true, gestures.dragEnd!!.x > gestures.dragStart!!.x)
        assertEquals(gestures.dragStart!!.y, gestures.dragEnd!!.y)
    }
}
