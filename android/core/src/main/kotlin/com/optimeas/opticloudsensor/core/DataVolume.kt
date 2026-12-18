package com.optimeas.opticloudsensor.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * The data volume of the app, counted per day in the local time of the phone (see `docs/spec/connection.md`,
 * Data volume). Not thread-safe; the caller keeps it in one place and stores [days].
 */
class DataVolume(days: Map<LocalDate, Totals> = emptyMap()) {
    enum class Network { MOBILE, WIFI }

    enum class Direction { SENT, RECEIVED }

    data class Totals(val mobileSent: Long = 0, val mobileReceived: Long = 0, val wifiSent: Long = 0, val wifiReceived: Long = 0) {
        val mobile get() = mobileSent + mobileReceived
        val wifi get() = wifiSent + wifiReceived

        operator fun plus(other: Totals) = Totals(
            mobileSent + other.mobileSent,
            mobileReceived + other.mobileReceived,
            wifiSent + other.wifiSent,
            wifiReceived + other.wifiReceived,
        )

        fun add(network: Network, direction: Direction, bytes: Long): Totals = when (network) {
            Network.MOBILE -> if (direction == Direction.SENT) copy(mobileSent = mobileSent + bytes) else copy(mobileReceived = mobileReceived + bytes)
            Network.WIFI -> if (direction == Direction.SENT) copy(wifiSent = wifiSent + bytes) else copy(wifiReceived = wifiReceived + bytes)
        }
    }

    private val counters = days.toMutableMap()

    val days: Map<LocalDate, Totals> get() = counters.toMap()

    /** Counts one MQTT packet, REST request, or answer of [bytes] on [day], with the overhead of TLS, TCP, and IP. */
    fun count(day: LocalDate, network: Network, direction: Direction, bytes: Long) {
        counters[day] = (counters[day] ?: Totals()).add(network, direction, bytes + OVERHEAD)
    }

    fun today(now: LocalDate): Totals = sum(now, now)

    /** The week from Monday up to [now]. */
    fun week(now: LocalDate): Totals = sum(now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), now)

    fun month(now: LocalDate): Totals = sum(now.withDayOfMonth(1), now)

    /** The values of the item `dataVolume`, before rounding. */
    fun telemetry(now: LocalDate): Map<String, Long> {
        val today = today(now)
        val month = month(now)
        return mapOf(
            "dataMobileToday" to today.mobile,
            "dataWifiToday" to today.wifi,
            "dataMobileMonth" to month.mobile,
            "dataWifiMonth" to month.wifi,
        )
    }

    private fun sum(from: LocalDate, to: LocalDate): Totals =
        counters.filterKeys { !it.isBefore(from) && !it.isAfter(to) }.values.fold(Totals(), Totals::plus)

    companion object {
        /** Bytes added to each MQTT packet and each REST request and answer for TLS, TCP, and IP. */
        const val OVERHEAD = 80L
    }
}