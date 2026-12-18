package com.optimeas.opticloudsensor.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.Settings
import com.optimeas.opticloudsensor.core.Aggregate
import com.optimeas.opticloudsensor.core.Orientation
import com.optimeas.opticloudsensor.core.Readings
import com.optimeas.opticloudsensor.core.StepsToday
import com.optimeas.opticloudsensor.core.TelemetryValue

/**
 * The groups `motion` and `environment` and the item `steps`, from the sensors of the phone (see
 * `docs/spec/sensors.md`). Android reports all of them on the axes of the catalog: x to the right, y up, z out of
 * the screen, and a positive rotation rate counterclockwise. The values go into [readings]; the sampler takes them
 * at the tick.
 */
class HardwareSensors(context: Context, private val readings: Readings, private val steps: StepsToday) {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val resolver = context.contentResolver
    private val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val magnetometer = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val gravitySensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val barometer = manager.getDefaultSensor(Sensor.TYPE_PRESSURE)
    private val lightSensor = manager.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val stepCounter = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    val offered: Set<String> = buildSet {
        if (accelerometer != null) addAll(listOf("accel", "accelMagnitude"))
        if (gyroscope != null) add("gyro")
        if (magnetometer != null) add("mag")
        if (gravitySensor != null || accelerometer != null) add("orientation")
        if (barometer != null) add("pressure")
        if (lightSensor != null) add("light")
        if (stepCounter != null) add("steps")
    }

    private val thread = HandlerThread("sensors").apply { start() }
    private val handler = Handler(thread.looper)
    private val registered = mutableMapOf<Sensor, SensorEventListener>()
    private var active: Set<String> = emptySet()

    // Written and read on the sensor thread only.
    private var gravity: DoubleArray? = null
    private var magneticField: DoubleArray? = null
    private var magneticFieldAt = 0L

    /** Listens to the sensors that [items] need and stops the others. */
    @Synchronized
    fun setActive(items: Set<String>) {
        val wanted = items.intersect(offered)
        if (wanted == active) return
        for (item in active - wanted) readings.clear(item)
        active = wanted
        val needed = buildMap {
            if ("accel" in wanted || "accelMagnitude" in wanted || ("orientation" in wanted && gravitySensor == null)) {
                put(accelerometer!!, FAST)
            }
            if ("gyro" in wanted) put(gyroscope!!, FAST)
            if ("mag" in wanted || "orientation" in wanted) magnetometer?.let { put(it, SLOW) }
            if ("orientation" in wanted) gravitySensor?.let { put(it, SLOW) }
            if ("pressure" in wanted) put(barometer!!, SLOW)
            if ("light" in wanted) put(lightSensor!!, SLOW)
            if ("steps" in wanted) put(stepCounter!!, SLOW)
        }
        for (sensor in registered.keys - needed.keys) manager.unregisterListener(registered.remove(sensor))
        for ((sensor, period) in needed) {
            if (sensor in registered) continue
            if (sensor == stepCounter) steps.listeningStarted()
            if (sensor == gravitySensor || sensor == accelerometer) handler.post { gravity = null }
            if (sensor == magnetometer) handler.post { magneticField = null }
            val listener = Listener()
            registered[sensor] = listener
            manager.registerListener(listener, sensor, period, handler)
        }
    }

    private inner class Listener : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            // The time stamp of the event counts from the start of the phone; batched events arrive later than measured.
            val at = System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000
            val v = event.values
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> accelerometer(v, at)
                Sensor.TYPE_GYROSCOPE -> readings.measured("gyro", mapOf("gyroX" to d(v[0]), "gyroY" to d(v[1]), "gyroZ" to d(v[2])), at)
                Sensor.TYPE_MAGNETIC_FIELD -> magnetometer(v, event.accuracy, at)
                Sensor.TYPE_GRAVITY -> gravity(doubleArrayOf(d(v[0]), d(v[1]), d(v[2])), at)
                Sensor.TYPE_PRESSURE -> readings.sampled("pressure", mapOf("pressure" to number(v[0])), at)
                // The light sensor reports only when the light changes.
                Sensor.TYPE_LIGHT -> readings.changed("light", mapOf("light" to number(v[0])), at)
                Sensor.TYPE_STEP_COUNTER -> stepCounter(d(v[0]), at)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
            if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD && accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
                magneticField = null
                readings.clear("mag")
            }
        }
    }

    private fun accelerometer(v: FloatArray, at: Long) {
        val x = d(v[0])
        val y = d(v[1])
        val z = d(v[2])
        readings.measured("accel", mapOf("accelX" to x, "accelY" to y, "accelZ" to z), at)
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to Aggregate.magnitude(x, y, z)), at)
        if (gravitySensor == null) {
            // Without a gravity sensor, a low-pass filter separates gravity from the movement of the phone.
            val previous = gravity
            val filtered = if (previous == null) {
                doubleArrayOf(x, y, z)
            } else {
                doubleArrayOf(previous[0] + LOW_PASS * (x - previous[0]), previous[1] + LOW_PASS * (y - previous[1]), previous[2] + LOW_PASS * (z - previous[2]))
            }
            gravity(filtered, at)
        }
    }

    private fun magnetometer(v: FloatArray, accuracy: Int, at: Long) {
        // The magnetic field counts as calibrated unless Android reports it as unreliable.
        if (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            magneticField = null
            readings.clear("mag")
            return
        }
        val field = doubleArrayOf(d(v[0]), d(v[1]), d(v[2]))
        magneticField = field
        magneticFieldAt = at
        readings.sampled("mag", mapOf("magX" to number(field[0]), "magY" to number(field[1]), "magZ" to number(field[2])), at)
    }

    private fun gravity(g: DoubleArray, at: Long) {
        gravity = g
        val field = magneticField?.takeIf { at - magneticFieldAt <= MAGNETIC_FIELD_MAX_AGE_MILLIS }
        val values = Orientation.values(g, field) ?: return
        readings.sampled("orientation", values.mapValues { TelemetryValue.Number(it.value) }, at)
    }

    private fun stepCounter(counter: Double, at: Long) {
        val today = steps.counter(counter, at, Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, -1))
        if (today == null) {
            readings.clear("steps")
        } else {
            readings.changed("steps", mapOf("steps" to TelemetryValue.Number(today)), at)
        }
    }

    private fun d(value: Float) = value.toDouble()

    private fun number(value: Float) = TelemetryValue.Number(value.toDouble())

    private fun number(value: Double) = TelemetryValue.Number(value)

    private companion object {
        /** 50 Hz for the aggregated values (see `docs/spec/sensors.md`, Sampling). */
        const val FAST = 20_000

        /** 10 Hz for the sampled values; one per tick would do, but the orientation should follow the phone. */
        const val SLOW = 100_000

        const val LOW_PASS = 0.1
        const val MAGNETIC_FIELD_MAX_AGE_MILLIS = 2_000L
    }
}
