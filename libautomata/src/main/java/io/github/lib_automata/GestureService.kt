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
    fun hold(location: Location, durationMs: Long)
}
