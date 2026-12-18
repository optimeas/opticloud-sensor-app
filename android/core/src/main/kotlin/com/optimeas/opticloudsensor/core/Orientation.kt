package com.optimeas.opticloudsensor.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/** Roll, pitch, and yaw of the phone (see `docs/spec/sensors.md`, Orientation). */
object Orientation {
    /**
     * The values of the item `orientation`, rounded to the resolution of the catalog. [gravity] is the part of the
     * acceleration due to gravity on the axes of the catalog in m/s², [magneticField] the calibrated magnetic field
     * on the same axes in µT, or null; without it `yaw` is left out. Null if [gravity] has no length.
     */
    fun values(gravity: DoubleArray, magneticField: DoubleArray?): Map<String, Double>? {
        val g = norm(gravity).takeIf { it > 0 } ?: return null
        val values = buildMap {
            put("pitch", Math.toDegrees(asin((gravity[1] / g).coerceIn(-1.0, 1.0))))
            put("roll", Math.toDegrees(atan2(-gravity[0], gravity[2])))
            magneticField?.let { yaw(gravity, it) }?.let { put("yaw", it) }
        }
        return values.mapValues { (key, value) ->
            val rounded = Catalog.resolutionOf(key)!!.round(value)
            if (key == "yaw" && rounded >= 360.0) rounded - 360.0 else rounded + 0.0
        }
    }

    private fun yaw(g: DoubleArray, m: DoubleArray): Double? {
        val east = cross(m, g)
        val north = cross(g, east)
        val e = norm(east).takeIf { it > 0 } ?: return null
        val n = norm(north).takeIf { it > 0 } ?: return null
        val yaw = Math.toDegrees(atan2(east[1] / e, north[1] / n))
        return if (yaw < 0) yaw + 360.0 else yaw
    }

    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )

    private fun norm(v: DoubleArray) = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
}