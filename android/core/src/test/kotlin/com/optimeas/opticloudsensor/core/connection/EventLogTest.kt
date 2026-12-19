package com.optimeas.opticloudsensor.core.connection

import com.optimeas.opticloudsensor.core.connection.LogEntry.Event
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class EventLogTest {
    private val file = File.createTempFile("log", ".jsonl").also { it.delete() }

    @AfterTest
    fun remove() {
        file.delete()
    }

    private fun log() = EventLog(FileLogStore(file)) { 1 }

    @Test
    fun survivesARestartWithTheNewestFirst() {
        val log = log()
        log.add(Event.APP_STARTED)
        log.add(Event.COMMAND, "sendNow", "{}\n→ ok")
        assertEquals(log.entries.value, log().entries.value)
        assertEquals(listOf(Event.COMMAND, Event.APP_STARTED), log().entries.value.map { it.event })
        log.clear()
        assertEquals(emptyList(), log().entries.value)
    }

    @Test
    fun aLineCutOffByACrashIsSkipped() {
        log().add(Event.APP_STARTED)
        file.appendText("""{"ts":1,"ev""")
        log().add(Event.FOREGROUND)
        assertEquals(listOf(Event.FOREGROUND, Event.APP_STARTED), log().entries.value.map { it.event })
    }

    @Test
    fun keepsTheLastThousandEntries() {
        val log = log()
        repeat(1_500) { log.add(Event.COMMAND, "$it") }
        assertEquals(1_000, log.entries.value.size)
        assertEquals("1499", log().entries.value.first().subject)
        assertEquals("500", log().entries.value.last().subject)
    }
}
