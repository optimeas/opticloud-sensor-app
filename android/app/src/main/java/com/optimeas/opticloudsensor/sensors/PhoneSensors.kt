package com.optimeas.opticloudsensor.sensors

import android.content.Context
import androidx.core.content.edit
import com.optimeas.opticloudsensor.connection.NetworkMonitor
import com.optimeas.opticloudsensor.core.Readings
import com.optimeas.opticloudsensor.core.SoundLevel
import com.optimeas.opticloudsensor.core.StepsToday
import com.optimeas.opticloudsensor.core.TelemetryValue
import com.optimeas.opticloudsensor.core.connection.DeviceSettings
import com.optimeas.opticloudsensor.core.connection.Moment
import com.optimeas.opticloudsensor.core.connection.SensorSource
import com.optimeas.opticloudsensor.storage.DataVolumeCounter
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * All sensors of the phone (see `docs/spec/sensors.md`). The sources listen only to the items that are selected
 * and permitted, and only while transmission is on; the microphone only while the app is in the foreground.
 */
class PhoneSensors(private val context: Context, network: NetworkMonitor, dataVolume: DataVolumeCounter) : SensorSource {
    private val readings = Readings()
    private val device = DeviceSampler(context, network, dataVolume)
    private val hardware = HardwareSensors(context, readings, StepsToday(StepsStore(context)))
    private val location = LocationSensor(context, readings)
    private val sound = SoundMeter(context)

    override val offered: Set<String> = device.offered + hardware.offered + location.offered + sound.offered

    private val _permissions = MutableStateFlow(permissions())

    /** The offered items whose permission is granted. */
    val permitted: StateFlow<Set<String>> = _permissions.asStateFlow()

    /** Checks the permissions again, for example after the user answered a request or came back from the settings. */
    fun permissionsChanged() {
        _permissions.value = permissions()
    }

    private fun permissions() = offered.filter { Permissions.granted(context, it) }.toSet()

    /** Follows the selection, transmission, the permissions, and whether the app is in the foreground. */
    fun follow(scope: CoroutineScope, settings: StateFlow<DeviceSettings>, foreground: StateFlow<Boolean>) {
        scope.launch {
            combine(settings, _permissions, foreground) { current, permitted, inForeground ->
                val active = if (current.transmitting) current.selection.items(offered).filter { it in permitted }.toSet() else emptySet()
                active to inForeground
            }.collect { (active, inForeground) ->
                hardware.setActive(active)
                location.setActive(active)
                sound.setActive(SoundLevel.KEY in active && inForeground)
            }
        }
    }

    override fun measure(items: List<String>, moment: Moment): Map<String, TelemetryValue> = buildMap {
        putAll(device.measure(items.filter { it in device.offered }, moment))
        // Called at every tick, also without such items, so that a pause of the app is noticed.
        putAll(readings.take(items.filter { it !in device.offered }, moment.now, moment.maxAgeMillis, moment.tick))
        if (SoundLevel.KEY in items) sound.take(moment)?.let { put(SoundLevel.KEY, TelemetryValue.Number(it)) }
    }
}

/** Keeps the starting value of the steps in the app's preferences. */
private class StepsStore(context: Context) : StepsToday.Store {
    private val preferences = context.getSharedPreferences("steps", Context.MODE_PRIVATE)

    override fun load(): StepsToday.Start? {
        val date = preferences.getString(DATE, null) ?: return null
        return StepsToday.Start(LocalDate.parse(date), preferences.getInt(BOOT, -1), preferences.getFloat(COUNTER, 0f).toDouble())
    }

    override fun save(start: StepsToday.Start) = preferences.edit {
        putString(DATE, start.date.toString())
        putInt(BOOT, start.boot)
        putFloat(COUNTER, start.counter.toFloat())
    }

    private companion object {
        const val DATE = "date"
        const val BOOT = "boot"
        const val COUNTER = "counter"
    }
}
