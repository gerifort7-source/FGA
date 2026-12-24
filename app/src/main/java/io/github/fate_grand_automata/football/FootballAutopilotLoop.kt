package io.github.fate_grand_automata.football

import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the FC Mobile perception -> decision -> gesture pipeline while the caller confirms
 * that FC Mobile is in the foreground.
 *
 * The loop deliberately does not start a match, change modes, or infer calibration. A caller
 * must supply calibrated pitch bounds, attack direction, control templates and a foreground
 * guard. A failed/uncertain frame is reported and skipped; it never replays the previous action.
 */
class FootballAutopilotLoop(
    private val controller: FootballMatchController,
    private val executor: FootballGestureExecutor,
    private val mode: FootballMode,
    private val pitch: PitchBounds,
    private val attackDirection: AttackDirection,
    private val isGameForeground: () -> Boolean,
    private val onGameExit: () -> Unit = {},
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val onDecision: (FootballDecisionFrame, Boolean) -> Unit = { _, _ -> },
    private val onError: (Throwable) -> Unit = {}
) : Closeable {
    private val running = AtomicBoolean(false)
    private val hasEnteredForeground = AtomicBoolean(false)
    private val scheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "fc-mobile-autopilot").apply { isDaemon = true }
        }

    @Volatile
    private var scheduledTask: ScheduledFuture<*>? = null

    init {
        require(intervalMs in MIN_INTERVAL_MS..MAX_INTERVAL_MS) {
            "Frame interval must be between $MIN_INTERVAL_MS and $MAX_INTERVAL_MS ms"
        }
    }

    /** Starts one serialized analysis loop. Returns false if it is already running. */
    @Synchronized
    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return false

        scheduledTask = scheduler.scheduleWithFixedDelay(
            { analyzeAndDispatch() },
            0L,
            intervalMs,
            TimeUnit.MILLISECONDS
        )
        return true
    }

    /** Stops future frames. An in-flight frame is allowed to finish without another dispatch. */
    @Synchronized
    fun stop() {
        running.set(false)
        scheduledTask?.cancel(false)
        scheduledTask = null
    }

    fun isRunning(): Boolean = running.get()

    private fun analyzeAndDispatch() {
        if (!running.get()) return

        try {
            // Never send input to another app if the foreground changed between frames.
            if (!isGameForeground()) {
                // Starting from the companion app is allowed: wait until the game opens.
                // Once the game has been seen, leaving it stops automation permanently.
                if (hasEnteredForeground.get()) {
                    stop()
                    onGameExit()
                }
                return
            }
            hasEnteredForeground.set(true)

            val decision = controller.analyzeFrame(mode, pitch, attackDirection)

            // Re-check immediately before dispatch; foreground can change during CV analysis.
            val submitted = if (running.get() && isGameForeground()) {
                controller.dispatch(decision, executor)
            } else {
                stop()
                onGameExit()
                false
            }

            onDecision(decision, submitted)
        } catch (error: Throwable) {
            onError(error)
            // A capture/detector failure must not terminate the scheduler or reuse stale input.
        }
    }

    override fun close() {
        stop()
        scheduler.shutdownNow()
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 250L
        const val MIN_INTERVAL_MS = 100L
        const val MAX_INTERVAL_MS = 2_000L
    }
}
