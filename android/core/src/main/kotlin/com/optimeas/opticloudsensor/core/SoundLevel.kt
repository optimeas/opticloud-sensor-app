package com.optimeas.opticloudsensor.core

import kotlin.math.log10

/** The estimated sound level (see `docs/spec/sensors.md`, Sound level). */
object SoundLevel {
    const val KEY = "soundLevel"

    /**
     * The level of the audio [samples] since the previous tick, scaled so that full scale is 1: 10 · log10 of the mean
     * of the squared samples plus 100, not below 0, rounded to the resolution of the catalog. Null without samples.
     */
    fun level(samples: FloatArray): Double? {
        if (samples.isEmpty()) return null
        var sum = 0.0
        for (sample in samples) sum += sample.toDouble() * sample
        return level(sum / samples.size)
    }

    /** The level of a mean of squared samples; for a caller that sums up the samples itself. */
    fun level(meanSquare: Double): Double {
        val level = if (meanSquare > 0) (10 * log10(meanSquare) + 100).coerceAtLeast(0.0) else 0.0
        return Catalog.resolutionOf(KEY)!!.round(level)
    }
}