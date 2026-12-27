package io.github.fate_grand_automata.football

import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Runs the FC Mobile perception -> decision -> gesture pipeline while FC Mobile is foreground.
 * When another app temporarily becomes foreground, input pauses but screen capture stays alive.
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
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val onDecision: (FootballDecisionFrame, Boolean) -> Unit = { _, _ -> },
    private val onError: (Throwable) -> Unit = {}
) : Closeable {
    private val running = AtomicBoolean(false)
    private val analysisLock = Any()
    private val runGeneration = AtomicLong(0L)
    private val hasEnteredForeground = AtomicBoolean(false)
    private val phaseStabilityGate = MatchPhaseStabilityGate(requiredConsecutiveFrames = 2)
    private var lastActionSignature: String? = null
    private var lastActionAtMs = 0L
    private var cornerAlreadySelected = false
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

        val generation = runGeneration.incrementAndGet()
        scheduledTask = scheduler.scheduleWithFixedDelay(
            { analyzeAndDispatch(generation) },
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
        runGeneration.incrementAndGet()
        scheduledTask?.cancel(false)
        scheduledTask = null
    }

    fun isRunning(): Boolean = running.get()

    /**
     * Runs one diagnostic gesture without racing the normal decision loop.
     * The in-flight frame completes first; scheduled analysis pauses until the
     * diagnostic input is done, then the loop resumes automatically.
     */
    fun runExclusiveInput(action: () -> Unit): Boolean = synchronized(analysisLock) {
        if (!running.get()) return@synchronized false
        stop()
        try {
            action()
            true
        } finally {
            start()
        }
    }

    private fun analyzeAndDispatch(expectedGeneration: Long) {
        synchronized(analysisLock) {
            if (!running.get() || runGeneration.get() != expectedGeneration) return

            try {
                // Never send input to another app if the foreground changed between frames.
                if (!isGameForeground()) {
                    // The user may return to Assistant or Android may briefly show a system
                    // window. Pause input, reset phase confidence, but keep MediaProjection alive.
                    if (hasEnteredForeground.get()) phaseStabilityGate.reset()
                    return
                }
                hasEnteredForeground.set(true)

                val decision = controller.analyzeFrame(mode, pitch, attackDirection)

                // A corner receiver is selected once per corner phase. In normal play,
                // throttle repeated identical gestures so a stale frame cannot spam a button.
                val phaseStable = phaseStabilityGate.confirm(decision.frame.phase)
                val canDispatch = phaseStable && canDispatch(decision, System.currentTimeMillis())
                // Re-check immediately before dispatch; foreground can change during CV analysis.
                val submitted = if (
                    canDispatch &&
                    running.get() &&
                    runGeneration.get() == expectedGeneration &&
                    isGameForeground()
                ) {
                    controller.dispatch(decision, executor)
                } else if (running.get() && !isGameForeground()) {
                    phaseStabilityGate.reset()
                    false
                } else {
                    false
                }

                if (submitted) markDispatched(decision, System.currentTimeMillis())
                if (decision.frame.phase != MatchPhase.CORNER_KICK) cornerAlreadySelected = false
                onDecision(decision, submitted)
            } catch (error: Throwable) {
                onError(error)
                // A capture/detector failure must not terminate the scheduler or reuse stale input.
            }
        }
    }

    private fun canDispatch(decision: FootballDecisionFrame, nowMs: Long): Boolean {
        if (decision.frame.phase == MatchPhase.CORNER_KICK) {
            return !cornerAlreadySelected
        }
        if (decision.frame.phase != MatchPhase.IN_PLAY) return false
        if (decision.intent.action == GameAction.WAIT ||
            decision.command.gesture == GestureType.NO_OP
        ) return false

        val signature = listOf(
            decision.intent.action.name,
            decision.command.target.name,
            decision.command.gesture.name,
            decision.command.direction?.name.orEmpty()
        ).joinToString(":")
        val cooldown = if (decision.command.gesture == GestureType.JOYSTICK_MOVE) {
            JOYSTICK_REPEAT_COOLDOWN_MS
        } else {
            ACTION_REPEAT_COOLDOWN_MS
        }
        return signature != lastActionSignature || nowMs - lastActionAtMs >= cooldown
    }

    private fun markDispatched(decision: FootballDecisionFrame, nowMs: Long) {
        if (decision.frame.phase == MatchPhase.CORNER_KICK) {
            cornerAlreadySelected = true
            return
        }
        lastActionSignature = listOf(
            decision.intent.action.name,
            decision.command.target.name,
            decision.command.gesture.name,
            decision.command.direction?.name.orEmpty()
        ).joinToString(":")
        lastActionAtMs = nowMs
    }

    override fun close() {
        stop()
        scheduler.shutdownNow()
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 250L
        const val MIN_INTERVAL_MS = 100L
        const val MAX_INTERVAL_MS = 2_000L
        const val ACTION_REPEAT_COOLDOWN_MS = 1_100L
        const val JOYSTICK_REPEAT_COOLDOWN_MS = 100L
    }
}
