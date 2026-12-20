package com.optimeas.opticloudsensor.core

/** Whether the speed and the course of a position fix can be trusted (see `docs/spec/sensors.md`, Speed and course). */
object LocationMovement {
    /** The worst horizontal accuracy in meters at which speed and course are sent. */
    const val MAX_ACCURACY_METERS = 20.0

    /** [accuracy] is the horizontal accuracy of the fix in meters, not rounded, or null when the fix has none. */
    fun isSent(accuracy: Double?): Boolean = accuracy != null && accuracy <= MAX_ACCURACY_METERS
}
