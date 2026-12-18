package com.optimeas.opticloudsensor.core

/**
 * The latest values of the sensors, with the moment they belong to, and the measurements of aggregated values
 * since the previous tick (see `docs/spec/sensors.md`, Sampling and Age of values). The sensor sources write into
 * it from their own threads; the sampler takes the values of a sample at a tick.
 */
class Readings {
    private class Entry(val values: Map<String, TelemetryValue>, val at: Long)

    /** The measurements of one item within one second, so that a long send rate does not keep every measurement. */
    private class Bucket(val second: Long) {
        val aggregates = linkedMapOf<String, Aggregate>()
        var at = 0L
    }

    private val sampled = mutableMapOf<String, Entry>()
    private val changed = mutableMapOf<String, Entry>()
    private val measurements = mutableMapOf<String, ArrayDeque<Bucket>>()
    private var previousTick: Long? = null

    /** A value that exists at any moment, measured at [measuredAt]. It is left out when it gets older than the maximum age. */
    @Synchronized
    fun sampled(item: String, values: Map<String, TelemetryValue>, measuredAt: Long) {
        sampled[item] = Entry(values, measuredAt)
    }

    /**
     * A value the platform reports only when it changes, such as `steps`. It stays current while the app runs; after a
     * pause it is left out until the platform reports it again.
     */
    @Synchronized
    fun changed(item: String, values: Map<String, TelemetryValue>, reportedAt: Long) {
        changed[item] = Entry(values, reportedAt)
    }

    /** One measurement of an aggregated item, with a number for each of its value keys. */
    @Synchronized
    fun measured(item: String, values: Map<String, Double>, at: Long) {
        val buckets = measurements.getOrPut(item) { ArrayDeque() }
        val second = Math.floorDiv(at, 1000L)
        val bucket = buckets.lastOrNull()?.takeIf { it.second == second } ?: Bucket(second).also {
            buckets.addLast(it)
            if (buckets.size > MAX_BUCKETS) buckets.removeFirst()
        }
        for ((key, value) in values) bucket.aggregates.getOrPut(key) { Aggregate() }.add(value)
        bucket.at = maxOf(bucket.at, at)
    }

    /** Forgets everything about [item], for example when its sensor stops. */
    @Synchronized
    fun clear(item: String) {
        sampled.remove(item)
        changed.remove(item)
        measurements.remove(item)
    }

    /**
     * The values of [items] for a sample at [now]. A [tick] starts a new interval for the aggregated values; a sample
     * that is not a tick, such as one sent by the command `sendNow`, leaves the measurements for the next tick.
     */
    @Synchronized
    fun take(items: List<String>, now: Long, maxAgeMillis: Long, tick: Boolean): Map<String, TelemetryValue> {
        val oldest = now - maxAgeMillis
        if (tick) {
            val previous = previousTick
            // The app was paused: what was reported before the pause no longer describes the present.
            if (previous != null && now - previous > maxAgeMillis) changed.values.removeAll { it.at <= previous }
            previousTick = now
        }
        val values = buildMap {
            for (item in items) {
                sampled[item]?.takeIf { it.at >= oldest }?.let { putAll(it.values) }
                changed[item]?.let { putAll(it.values) }
                measurements[item]?.let { buckets -> putAll(aggregate(buckets.filter { it.at >= oldest })) }
            }
        }
        // Measurements of items that are not selected are dropped as well, so that nothing piles up.
        if (tick) measurements.values.forEach { it.clear() }
        return values
    }

    private fun aggregate(buckets: List<Bucket>): Map<String, TelemetryValue> {
        val aggregates = linkedMapOf<String, Aggregate>()
        for (bucket in buckets) {
            for ((key, aggregate) in bucket.aggregates) aggregates.getOrPut(key) { Aggregate() }.merge(aggregate)
        }
        return buildMap {
            for ((key, aggregate) in aggregates) putAll(aggregate.values(key, Catalog.resolutionOf(key)))
        }
    }

    companion object {
        /** Seconds of measurements kept per item: the maximum age at the longest send rate of 3600 s. */
        private const val MAX_BUCKETS = 7200

        /** The maximum age of a value: twice the send rate, and at least 10 seconds. */
        fun maxAgeMillis(sendRateSeconds: Int): Long = maxOf(2L * sendRateSeconds, 10L) * 1000
    }
}
