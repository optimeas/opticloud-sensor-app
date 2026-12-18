package com.optimeas.opticloudsensor.storage

import android.content.Context
import androidx.core.content.edit
import com.optimeas.opticloudsensor.connection.NetworkKind
import com.optimeas.opticloudsensor.connection.NetworkMonitor
import com.optimeas.opticloudsensor.core.DataVolume
import com.optimeas.opticloudsensor.core.TrafficCounter
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** The totals the app shows: today, this week from Monday, and this month. */
data class DataVolumeSummary(val today: DataVolume.Totals, val week: DataVolume.Totals, val month: DataVolume.Totals)

/**
 * The counters of the app's own data volume (see `docs/spec/connection.md`, Data volume), per day in the local time
 * of the phone and by the network the system reports at that moment. They are kept in the app's preferences until
 * the end of the following month (see `docs/spec/configuration.md`, Stored data).
 */
class DataVolumeCounter(context: Context, private val network: NetworkMonitor) : TrafficCounter {
    private val preferences = context.getSharedPreferences("dataVolume", Context.MODE_PRIVATE)
    private val volume = DataVolume(load())
    private var savedAt = 0L

    private val _summary = MutableStateFlow(summary(LocalDate.now()))
    val summary: StateFlow<DataVolumeSummary> = _summary.asStateFlow()

    override fun count(direction: DataVolume.Direction, bytes: Int) {
        val today = LocalDate.now()
        // Other networks count as Wi-Fi.
        val kind = if (network.kind.value == NetworkKind.CELLULAR) DataVolume.Network.MOBILE else DataVolume.Network.WIFI
        synchronized(volume) {
            volume.count(today, kind, direction, bytes.toLong())
            _summary.value = summary(today)
            // Saved at most every 10 seconds; the app sends a packet every few seconds while it transmits.
            val now = System.currentTimeMillis()
            if (now - savedAt >= SAVE_INTERVAL_MILLIS) {
                savedAt = now
                save(today)
            }
        }
    }

    /** The values of the item `dataVolume`, before rounding. */
    fun telemetry(): Map<String, Long> = synchronized(volume) { volume.telemetry(LocalDate.now()) }

    /** Brings the totals up to date, for example when a new day has begun without traffic. */
    fun refresh() = synchronized(volume) { _summary.value = summary(LocalDate.now()) }

    private fun summary(today: LocalDate) = DataVolumeSummary(volume.today(today), volume.week(today), volume.month(today))

    private fun load(): Map<LocalDate, DataVolume.Totals> {
        val text = preferences.getString(DAYS, null) ?: return emptyMap()
        return runCatching {
            Json.parseToJsonElement(text).jsonObject.mapKeys { LocalDate.parse(it.key) }.mapValues { (_, value) ->
                val v = value.jsonArray.map { it.toString().toLong() }
                DataVolume.Totals(v[0], v[1], v[2], v[3])
            }
        }.getOrDefault(emptyMap())
    }

    /** Keeps the days from the first of the previous month on. */
    private fun save(today: LocalDate) {
        val first = today.minusMonths(1).withDayOfMonth(1)
        val days = volume.days.filterKeys { !it.isBefore(first) }
        val json = JsonObject(
            days.entries.associate { (day, t) ->
                day.toString() to JsonArray(listOf(t.mobileSent, t.mobileReceived, t.wifiSent, t.wifiReceived).map(::JsonPrimitive))
            },
        )
        preferences.edit { putString(DAYS, json.toString()) }
    }

    private companion object {
        const val DAYS = "days"
        const val SAVE_INTERVAL_MILLIS = 10_000L
    }
}
