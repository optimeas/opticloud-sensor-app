package com.optimeas.opticloudsensor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadingsTest {
    private fun number(value: Double) = TelemetryValue.Number(value)

    @Test
    fun maxAgeIsTwiceTheSendRateAndAtLeastTenSeconds() {
        assertEquals(10_000, Readings.maxAgeMillis(1))
        assertEquals(10_000, Readings.maxAgeMillis(5))
        assertEquals(20_000, Readings.maxAgeMillis(10))
        assertEquals(60_000, Readings.maxAgeMillis(30))
    }

    @Test
    fun sampledValueOlderThanTheMaximumAgeIsLeftOut() {
        val readings = Readings()
        readings.sampled("pressure", mapOf("pressure" to number(1013.2)), measuredAt = 1_000)
        assertEquals(mapOf("pressure" to number(1013.2)), readings.take(listOf("pressure"), now = 11_000, maxAgeMillis = 10_000, tick = true))
        assertEquals(emptyMap(), readings.take(listOf("pressure"), now = 11_001, maxAgeMillis = 10_000, tick = true))
    }

    @Test
    fun onlySelectedItemsAreTaken() {
        val readings = Readings()
        readings.sampled("pressure", mapOf("pressure" to number(1013.2)), measuredAt = 1_000)
        readings.sampled("light", mapOf("light" to number(300.0)), measuredAt = 1_000)
        assertEquals(setOf("light"), readings.take(listOf("light"), now = 2_000, maxAgeMillis = 10_000, tick = true).keys)
    }

    @Test
    fun aggregatedItemSendsMeanMinimumAndMaximumOfTheMeasurementsSinceThePreviousTick() {
        val readings = Readings()
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to 9.0), at = 1_000)
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to 10.004), at = 1_020)
        assertEquals(
            mapOf("accelMagnitude" to number(9.5), "accelMagnitudeMin" to number(9.0), "accelMagnitudeMax" to number(10.0)),
            readings.take(listOf("accelMagnitude"), now = 2_000, maxAgeMillis = 10_000, tick = true),
        )
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to 9.81), at = 2_020)
        assertEquals(
            mapOf("accelMagnitude" to number(9.81), "accelMagnitudeMin" to number(9.81), "accelMagnitudeMax" to number(9.81)),
            readings.take(listOf("accelMagnitude"), now = 4_000, maxAgeMillis = 10_000, tick = true),
        )
        assertEquals(emptyMap(), readings.take(listOf("accelMagnitude"), now = 6_000, maxAgeMillis = 10_000, tick = true))
    }

    @Test
    fun aggregatedItemTakesOnlyMeasurementsOfTheLastMaximumAge() {
        val readings = Readings()
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to 1.0), at = 1_000)
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to 3.0), at = 25_000)
        assertEquals(
            mapOf("accelMagnitude" to number(3.0), "accelMagnitudeMin" to number(3.0), "accelMagnitudeMax" to number(3.0)),
            readings.take(listOf("accelMagnitude"), now = 30_000, maxAgeMillis = 10_000, tick = true),
        )
    }

    @Test
    fun aSampleThatIsNoTickLeavesTheMeasurementsForTheNextTick() {
        val readings = Readings()
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to 2.0), at = 1_000)
        assertEquals(number(2.0), readings.take(listOf("accelMagnitude"), now = 1_500, maxAgeMillis = 10_000, tick = false)["accelMagnitude"])
        assertEquals(number(2.0), readings.take(listOf("accelMagnitude"), now = 2_000, maxAgeMillis = 10_000, tick = true)["accelMagnitude"])
    }

    @Test
    fun aggregatedItemWithThreeAxesSendsEachAxis() {
        val readings = Readings()
        readings.measured("accel", mapOf("accelX" to 1.0, "accelY" to 2.0, "accelZ" to 9.81), at = 1_000)
        assertEquals(
            setOf("accelX", "accelXMin", "accelXMax", "accelY", "accelYMin", "accelYMax", "accelZ", "accelZMin", "accelZMax"),
            readings.take(listOf("accel"), now = 2_000, maxAgeMillis = 10_000, tick = true).keys,
        )
    }

    @Test
    fun valueReportedOnChangeStaysCurrentWhileTheAppRuns() {
        val readings = Readings()
        readings.changed("steps", mapOf("steps" to number(100.0)), reportedAt = 1_000)
        for (now in 2_000L..60_000L step 2_000) {
            assertEquals(mapOf("steps" to number(100.0)), readings.take(listOf("steps"), now, maxAgeMillis = 10_000, tick = true))
        }
    }

    @Test
    fun valueReportedOnChangeBeforeAPauseIsLeftOutUntilItIsReportedAgain() {
        val readings = Readings()
        readings.changed("steps", mapOf("steps" to number(100.0)), reportedAt = 1_000)
        readings.take(listOf("steps"), now = 2_000, maxAgeMillis = 10_000, tick = true)
        // The app was paused: 30 s since the previous tick.
        assertEquals(emptyMap(), readings.take(listOf("steps"), now = 32_000, maxAgeMillis = 10_000, tick = true))
        assertEquals(emptyMap(), readings.take(listOf("steps"), now = 34_000, maxAgeMillis = 10_000, tick = true))
        readings.changed("steps", mapOf("steps" to number(140.0)), reportedAt = 35_000)
        assertEquals(mapOf("steps" to number(140.0)), readings.take(listOf("steps"), now = 36_000, maxAgeMillis = 10_000, tick = true))
    }

    @Test
    fun valueReportedDuringThePauseCounts() {
        val readings = Readings()
        readings.take(listOf("steps"), now = 2_000, maxAgeMillis = 10_000, tick = true)
        readings.changed("steps", mapOf("steps" to number(140.0)), reportedAt = 31_900)
        assertEquals(mapOf("steps" to number(140.0)), readings.take(listOf("steps"), now = 32_000, maxAgeMillis = 10_000, tick = true))
    }

    @Test
    fun clearedItemIsLeftOut() {
        val readings = Readings()
        readings.sampled("pressure", mapOf("pressure" to number(1013.2)), measuredAt = 1_000)
        readings.changed("steps", mapOf("steps" to number(100.0)), reportedAt = 1_000)
        readings.measured("accelMagnitude", mapOf("accelMagnitude" to 2.0), at = 1_000)
        readings.clear("pressure")
        readings.clear("steps")
        readings.clear("accelMagnitude")
        assertEquals(emptyMap(), readings.take(listOf("pressure", "steps", "accelMagnitude"), now = 2_000, maxAgeMillis = 10_000, tick = true))
    }

    @Test
    fun sampledItemWithoutSomeKeysSendsTheOthers() {
        val readings = Readings()
        readings.sampled("orientation", mapOf("roll" to number(1.0), "pitch" to number(2.0)), measuredAt = 1_000)
        val values = readings.take(listOf("orientation"), now = 2_000, maxAgeMillis = 10_000, tick = true)
        assertEquals(setOf("roll", "pitch"), values.keys)
        assertNull(values["yaw"])
    }
}
