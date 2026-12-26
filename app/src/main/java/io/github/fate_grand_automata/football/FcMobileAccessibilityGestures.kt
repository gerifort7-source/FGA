package io.github.fate_grand_automata.football

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import io.github.fate_grand_automata.accessibility.TapperService
import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Small dedicated adapter for the FC Mobile foreground service.
 *
 * It dispatches only through the user's explicitly enabled AccessibilityService.
 * Calls are serialized by FootballAutopilotLoop; an unaccepted or cancelled Android
 * gesture is surfaced as an error so the current frame is skipped.
 */
class FcMobileAccessibilityGestures(
    private val clickDurationMs: Long = 55L,
    private val swipeDurationMs: Long = 190L,
    private val completionTimeoutMs: Long = 2_500L
) : GestureService {
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        require(clickDurationMs in 1L..500L)
        require(swipeDurationMs in 50L..1_500L)
        require(completionTimeoutMs > swipeDurationMs)
    }

    override fun click(location: Location, times: Int) {
        require(times in 1..3) { "FC Mobile click count must be between 1 and 3" }
        repeat(times) {
            dispatch(Path().apply { moveTo(location.x.toFloat(), location.y.toFloat()) }, clickDurationMs)
        }
    }

    override fun hold(location: Location, durationMs: Long) {
        require(durationMs in 1L..2_500L) { "FC Mobile hold duration is outside safe limits" }
        dispatch(Path().apply { moveTo(location.x.toFloat(), location.y.toFloat()) }, durationMs)
    }

    override fun swipe(start: Location, end: Location) {
        val path = Path().apply {
            moveTo(start.x.toFloat(), start.y.toFloat())
            lineTo(end.x.toFloat(), end.y.toFloat())
        }
        dispatch(path, swipeDurationMs)
    }

    /** Keeps one touch continuously down while steering the virtual stick. */
    override fun drag(start: Location, end: Location, durationMs: Long) {
        require(durationMs in 150L..2_500L) { "Joystick drag duration is outside safe limits" }
        val path = Path().apply {
            moveTo(start.x.toFloat(), start.y.toFloat())
            lineTo(end.x.toFloat(), end.y.toFloat())
        }
        dispatch(path, durationMs)
    }

    private fun dispatch(path: Path, durationMs: Long) {
        val latch = CountDownLatch(1)
        val completed = AtomicBoolean(false)
        val accepted = AtomicBoolean(false)
        val service = TapperService.instance
            ?: throw IllegalStateException("Android AccessibilityService is not connected")

        mainHandler.post {
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
                .build()
            accepted.set(service.dispatchGesture(
                gesture,
                object : android.accessibilityservice.AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        completed.set(true)
                        latch.countDown()
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        latch.countDown()
                    }
                },
                null
            ))
            if (!accepted.get()) latch.countDown()
        }

        check(latch.await(completionTimeoutMs, TimeUnit.MILLISECONDS)) {
            "Android gesture timed out"
        }
        check(accepted.get() && completed.get()) { "Android cancelled or rejected the gesture" }
    }

    override fun close() = Unit
}
