package com.optimeas.opticloudsensor.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.location.altitude.AltitudeConverter
import android.os.Build
import android.os.SystemClock
import com.optimeas.opticloudsensor.core.LocationMovement
import com.optimeas.opticloudsensor.core.Readings
import com.optimeas.opticloudsensor.core.TelemetryValue
import java.util.concurrent.Executors

/**
 * The group `location` (see `docs/spec/sensors.md`, location), from the location service of Android without Google
 * Play services. The age of each value is that of the position fix.
 */
class LocationSensor(private val context: Context, private val readings: Readings) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val executor = Executors.newSingleThreadExecutor()
    private val altitudeConverter = if (Build.VERSION.SDK_INT >= 34) AltitudeConverter() else null

    val offered: Set<String> = buildSet {
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION)) {
            addAll(listOf("position", "speed", "course", "locationAccuracy"))
            // Android reports the height above the ellipsoid; the height above sea level needs Android 14.
            if (altitudeConverter != null) add("altitude")
        }
    }

    private val listener = LocationListener(::onLocation)
    private var active: Set<String> = emptySet()

    /** Listens to the location while [items] contains one of its items; the caller checks the permission. */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun setActive(items: Set<String>) {
        val wanted = items.intersect(offered)
        for (item in active - wanted) readings.clear(item)
        val wasListening = active.isNotEmpty()
        active = wanted
        if (wanted.isNotEmpty() && !wasListening) {
            val provider = if (manager.hasProvider(LocationManager.FUSED_PROVIDER)) LocationManager.FUSED_PROVIDER else LocationManager.GPS_PROVIDER
            val request = LocationRequest.Builder(INTERVAL_MILLIS).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
            runCatching { manager.requestLocationUpdates(provider, request, executor, listener) }
        } else if (wanted.isEmpty() && wasListening) {
            manager.removeUpdates(listener)
        }
    }

    private fun onLocation(location: Location) {
        val at = System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
        fun put(item: String, values: Map<String, Double>?) {
            if (values == null) readings.clear(item) else readings.sampled(item, values.mapValues { TelemetryValue.Number(it.value) }, at)
        }
        put("position", mapOf("latitude" to location.latitude, "longitude" to location.longitude))
        // A rough fix can come with a speed that is far off, also while the phone is at rest.
        val hasMovement = location.hasSpeed() && LocationMovement.isSent(if (location.hasAccuracy()) location.accuracy.toDouble() else null)
        put("speed", if (hasMovement) mapOf("speed" to location.speed * 3.6) else null)
        // A direction of travel exists only while the phone moves.
        val moving = hasMovement && location.speed > 0f
        put("course", if (location.hasBearing() && moving) mapOf("course" to location.bearing.toDouble()) else null)
        put("locationAccuracy", if (location.hasAccuracy()) mapOf("locationAccuracy" to location.accuracy.toDouble()) else null)
        if (altitudeConverter != null && "altitude" in active) put("altitude", mslAltitude(location)?.let { mapOf("altitude" to it) })
    }

    /** The height above sea level. The converter reads a model of the geoid from a file, so this runs on the executor. */
    private fun mslAltitude(location: Location): Double? {
        if (Build.VERSION.SDK_INT < 34 || !location.hasAltitude()) return null
        if (!location.hasMslAltitude()) runCatching { altitudeConverter!!.addMslAltitudeToLocation(context, location) }
        return if (location.hasMslAltitude()) location.mslAltitudeMeters else null
    }

    private companion object {
        const val INTERVAL_MILLIS = 1_000L
    }
}
