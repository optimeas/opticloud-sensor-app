package com.optimeas.opticloudsensor.core

import kotlin.math.PI
import kotlin.math.sin

/**
 * The group `test`: values known in advance, so that the delivery can be checked in optiCLOUD
 * (see `docs/spec/sensors.md`, test). It needs no sensor, and every phone offers it.
 */
object TestSignal {
    const val GROUP = "test"
    const val COUNTER = "testCounter"
    const val SINE = "testSine"

    val items: Set<String> = setOf(COUNTER, SINE)

    /** `testSine` of a sample with the time stamp [ts] in milliseconds: one period per minute. */
    fun sine(ts: Long): Double = sin(2 * PI * Math.floorMod(ts, PERIOD_MILLIS) / PERIOD_MILLIS)

    private const val PERIOD_MILLIS = 60_000L
}
