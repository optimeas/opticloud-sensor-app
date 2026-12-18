package com.optimeas.opticloudsensor.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The steps since midnight, local time, from a step counter that counts since the phone started (see
 * `docs/spec/sensors.md`, activity). The app knows the steps since midnight only when it has the reading of the
 * counter at midnight: it was listening to the counter at midnight, without a gap and without a restart of the
 * phone. It keeps that reading until the phone restarts. Without it, `steps` is left out.
 */
class StepsToday(private val store: Store, private val zone: ZoneId = ZoneId.systemDefault()) {
    /** The reading of the counter at the start of [date], on the start of the phone [boot]. */
    data class Start(val date: LocalDate, val boot: Int, val counter: Double)

    /** Keeps the starting value across a restart of the app. */
    interface Store {
        fun load(): Start?

        fun save(start: Start)
    }

    private class Reading(val counter: Double, val date: LocalDate, val boot: Int)

    private var start: Start? = store.load()
    private var last: Reading? = null

    /** The listener of the counter was registered again; a reading before this does not describe the time between. */
    @Synchronized
    fun listeningStarted() {
        last = null
    }

    /**
     * A reading [counter] of the step counter at [at] on the start of the phone [boot]. Returns the steps since
     * midnight, or null without a starting value for today.
     */
    @Synchronized
    fun counter(counter: Double, at: Long, boot: Int): Double? {
        val date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val previous = last
        // The counter reports only when it changes: while listening, the last reading before midnight is the reading at midnight.
        if (previous != null && previous.boot == boot && previous.date < date) {
            start = Start(date, boot, previous.counter).also(store::save)
        }
        last = Reading(counter, date, boot)
        val today = start?.takeIf { it.date == date && it.boot == boot } ?: return null
        return (counter - today.counter).takeIf { it >= 0 }
    }
}
