package com.optimeas.opticloudsensor.core.journal

import com.optimeas.opticloudsensor.core.JournalEntry
import com.optimeas.opticloudsensor.core.SessionClaims
import com.optimeas.opticloudsensor.core.api.OptiCloudException
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class JournalQueueTest {
    private val claims = SessionClaims("tenant", "project", "authority")

    private class FakeSession(var userId: String?, val claims: SessionClaims) : NoteSession {
        val sent = mutableListOf<JsonObject>()
        val answers = ArrayDeque<Throwable?>()

        override val currentUserId: String? get() = userId
        override val currentClaims: SessionClaims? get() = claims.takeIf { userId != null }

        override suspend fun createNote(body: JsonObject) {
            answers.removeFirstOrNull()?.let { throw it }
            sent += body
        }
    }

    private fun entry(text: String, savedAt: Long = 1_000) = JournalEntry("", text, savedAt = savedAt, utcOffsetMinutes = 60)

    private fun JsonObject.text() = this["name"]!!.jsonPrimitive.content

    private fun JsonObject.device() = this["entityId"]!!.jsonObject["id"]!!.jsonPrimitive.content

    @Test
    fun deliversInTheOrderOfSavingToTheDeviceOfEachEntry() = runTest {
        val queue = JournalQueue(MemoryJournalStore())
        assertTrue(queue.add(entry("first"), "device-a", "user"))
        assertTrue(queue.add(entry("second"), "device-b", "user"))
        val session = FakeSession("user", claims)
        queue.deliver(session)
        assertEquals(listOf("first", "second"), session.sent.map { it.text() })
        assertEquals(listOf("device-a", "device-b"), session.sent.map { it.device() })
        assertEquals(JournalStatus(), queue.status.value)
    }

    @Test
    fun aNetworkErrorOrAServerErrorKeepsTheEntryAndStops() = runTest {
        for (error in listOf(IOException("offline"), OptiCloudException.Api(503, null, null, "/api/notes"), OptiCloudException.Api(429, null, null, "/api/notes"))) {
            val queue = JournalQueue(MemoryJournalStore())
            queue.add(entry("first"), "device", "user")
            queue.add(entry("second"), "device", "user")
            val session = FakeSession("user", claims).apply { answers += error }
            queue.deliver(session)
            assertTrue(session.sent.isEmpty())
            assertEquals(2, queue.status.value.waiting)
            queue.deliver(session)
            assertEquals(listOf("first", "second"), session.sent.map { it.text() })
        }
    }

    @Test
    fun theEntriesOfADeletedAccountAreRemoved() {
        val queue = JournalQueue(MemoryJournalStore())
        queue.add(entry("deleted"), "device", "user")
        queue.add(entry("kept"), "device", "other")
        queue.deleteAllOf("user")
        assertEquals(listOf("other"), queue.entries().map { it.userId })
        assertEquals(1, queue.status.value.waiting)
    }

    @Test
    fun withoutASessionTheEntriesWaitAndTheUserIsAskedToSignIn() = runTest {
        val queue = JournalQueue(MemoryJournalStore())
        queue.add(entry("first"), "device", "user")
        queue.deliver(FakeSession(null, claims))
        assertEquals(JournalStatus(waiting = 1, signInNeeded = true), queue.status.value)
        // The renewal of the session fails.
        val session = FakeSession("user", claims).apply { answers += OptiCloudException.Api(401, 11, "expired", "/api/auth/token") }
        queue.deliver(session)
        assertEquals(JournalStatus(waiting = 1, signInNeeded = true), queue.status.value)
        queue.deliver(session)
        assertEquals(JournalStatus(), queue.status.value)
    }

    @Test
    fun anotherErrorSetsTheEntryAsideAndContinues() = runTest {
        val queue = JournalQueue(MemoryJournalStore())
        queue.add(entry("refused"), "device", "user")
        queue.add(entry("next"), "device", "user")
        val session = FakeSession("user", claims).apply { answers += OptiCloudException.Api(400, 31, "Invalid request", "/api/notes") }
        queue.deliver(session)
        assertEquals(listOf("next"), session.sent.map { it.text() })
        assertEquals(JournalStatus(setAside = 1), queue.status.value)
        val aside = queue.entries().single()
        assertEquals("Invalid request", aside.failure)
        // Sent again by the user.
        queue.sendAgain(aside.id)
        assertNull(queue.entries().single().failure)
        queue.deliver(session)
        assertEquals(listOf("next", "refused"), session.sent.map { it.text() })
        assertTrue(queue.entries().isEmpty())
    }

    @Test
    fun theEntriesOfAnotherUserWait() = runTest {
        val queue = JournalQueue(MemoryJournalStore())
        queue.add(entry("of the first user"), "device", "first")
        queue.add(entry("of the second user"), "device", "second")
        val session = FakeSession("second", claims)
        queue.deliver(session)
        assertEquals(listOf("of the second user"), session.sent.map { it.text() })
        assertEquals(JournalStatus(waiting = 1, otherUser = 1), queue.status.value)
        session.userId = "first"
        queue.deliver(session)
        assertEquals(JournalStatus(), queue.status.value)
    }

    @Test
    fun theQueueHoldsAtMost500Entries() = runTest {
        val queue = JournalQueue(MemoryJournalStore())
        repeat(500) { assertTrue(queue.add(entry("entry $it"), "device", "user")) }
        assertFalse(queue.add(entry("one too many"), "device", "user"))
        assertEquals(500, queue.status.value.waiting)
        queue.delete(queue.entries().first().id)
        assertTrue(queue.add(entry("fits again"), "device", "user"))
    }

    @Test
    fun theNoteCarriesTheClaimsOfTheSessionAtDelivery() = runTest {
        val queue = JournalQueue(MemoryJournalStore())
        queue.add(entry("note"), "device", "user")
        val session = FakeSession("user", SessionClaims("t2", "p2", "a2"))
        queue.deliver(session)
        val body = session.sent.single()
        assertEquals("p2", body["projectId"]!!.jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("a2", body["authorityDataId"]!!.jsonObject["id"]!!.jsonPrimitive.content)
    }
}
