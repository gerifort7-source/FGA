package io.github.lib_automata

/**
 * Interface for classes which can perform gestures.
 */
interface GestureService : AutoCloseable {
    /** Swipes from one [Location] to another [Location]. */
    fun swipe(start: Location, end: Location)

    /** Clicks on a given [location]. */
    fun click(location: Location, times: Int = 1)

    /** Keeps one finger pressed at a fixed location for [durationMs]. */
    /**
     * Keeps one finger down while moving it from [start] to [end].
     * Implementations can override this to preserve the touch for [durationMs].
     */
    fun drag(start: Location, end: Location, durationMs: Long) {
        swipe(start, end)
    }

    fun hold(location: Location, durationMs: Long)
}
