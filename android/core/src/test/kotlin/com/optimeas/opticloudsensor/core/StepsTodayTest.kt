package com.optimeas.opticloudsensor.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StepsTodayTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private class MemoryStore : StepsToday.Store {
        var start: StepsToday.Start? = null

        override fun load() = start

        override fun save(start: StepsToday.Start) {
            this.start = start
        }
    }

    @Test
    fun withoutAStartingValueStepsAreLeftOut() {
        val steps = StepsToday(MemoryStore(), zone)
        steps.listeningStarted()
        assertNull(steps.counter(5_000.0, at("2026-12-18T10:00"), boot = 7))
        assertNull(steps.counter(5_010.0, at("2026-12-18T10:01"), boot = 7))
    }

    @Test
    fun listeningAcrossMidnightGivesTheStartingValue() {
        val steps = StepsToday(MemoryStore(), zone)
        steps.listeningStarted()
        assertNull(steps.counter(5_000.0, at("2026-12-18T23:50"), boot = 7))
        assertEquals(30.0, steps.counter(5_030.0, at("2026-12-19T00:10"), boot = 7))
        assertEquals(100.0, steps.counter(5_100.0, at("2026-12-19T08:00"), boot = 7))
    }

    @Test
    fun startingValueIsKeptAcrossARestartOfTheApp() {
        val store = MemoryStore()
        StepsToday(store, zone).apply {
            listeningStarted()
            counter(5_000.0, at("2026-12-18T23:50"), boot = 7)
            counter(5_030.0, at("2026-12-19T00:10"), boot = 7)
        }
        val steps = StepsToday(store, zone)
        steps.listeningStarted()
        assertEquals(500.0, steps.counter(5_500.0, at("2026-12-19T12:00"), boot = 7))
    }

    @Test
    fun startingValueOfAnotherDayDoesNotCount() {
        val store = MemoryStore()
        StepsToday(store, zone).apply {
            listeningStarted()
            counter(5_000.0, at("2026-12-18T23:50"), boot = 7)
            counter(5_030.0, at("2026-12-19T00:10"), boot = 7)
        }
        val steps = StepsToday(store, zone)
        steps.listeningStarted()
        assertNull(steps.counter(9_000.0, at("2026-12-20T09:00"), boot = 7))
    }

    @Test
    fun restartOfThePhoneEndsTheStartingValue() {
        val store = MemoryStore()
        StepsToday(store, zone).apply {
            listeningStarted()
            counter(5_000.0, at("2026-12-18T23:50"), boot = 7)
            counter(5_030.0, at("2026-12-19T00:10"), boot = 7)
        }
        val steps = StepsToday(store, zone)
        steps.listeningStarted()
        assertNull(steps.counter(40.0, at("2026-12-19T12:00"), boot = 8))
    }

    @Test
    fun aGapInListeningAcrossMidnightGivesNoStartingValue() {
        val steps = StepsToday(MemoryStore(), zone)
        steps.listeningStarted()
        steps.counter(5_000.0, at("2026-12-18T23:50"), boot = 7)
        steps.listeningStarted()
        assertNull(steps.counter(5_300.0, at("2026-12-19T08:00"), boot = 7))
    }

    @Test
    fun midnightWithoutStepsUsesTheLastReadingOfAnEarlierDay() {
        // The counter reports only when it changes: no report for two days means no steps.
        val steps = StepsToday(MemoryStore(), zone)
        steps.listeningStarted()
        steps.counter(5_000.0, at("2026-12-17T22:00"), boot = 7)
        assertEquals(12.0, steps.counter(5_012.0, at("2026-12-19T07:00"), boot = 7))
    }

    @Test
    fun counterBelowTheStartingValueGivesNoSteps() {
        val steps = StepsToday(MemoryStore(), zone)
        steps.listeningStarted()
        steps.counter(5_000.0, at("2026-12-18T23:50"), boot = 7)
        assertNull(steps.counter(10.0, at("2026-12-19T00:10"), boot = 7))
    }
}
