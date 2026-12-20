package com.optimeas.opticloudsensor.core.journal

import com.optimeas.opticloudsensor.core.JournalEntry
import com.optimeas.opticloudsensor.core.JournalNote
import com.optimeas.opticloudsensor.core.SessionClaims
import com.optimeas.opticloudsensor.core.api.OptiCloudException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/**
 * A journal entry in the queue with what its note needs: the device it was saved for and the user who saved it.
 * [failure] is the message of the server for an entry set aside, null for an entry that waits.
 */
data class QueuedEntry(val id: Long, val entry: JournalEntry, val deviceId: String, val userId: String, val failure: String? = null)

/** Where the queue of journal entries is kept. It lists the entries in the order they were saved. */
interface JournalStore {
    fun add(entry: JournalEntry, deviceId: String, userId: String): Long

    fun all(): List<QueuedEntry>

    fun setFailure(id: Long, failure: String?)

    fun remove(id: Long)
}

/** The user's session as the queue needs it. */
interface NoteSession {
    /** The `userId` of the signed-in user, or null without a session. */
    val currentUserId: String?

    val currentClaims: SessionClaims?

    /** Creates a note with `POST /api/notes`; throws on an error. */
    suspend fun createNote(body: JsonObject)
}

/**
 * What the app shows of the queue: the entries that wait (of them [otherUser] saved by another user than the one
 * signed in), the entries set aside, and whether delivery needs the user to sign in.
 */
data class JournalStatus(val waiting: Int = 0, val setAside: Int = 0, val otherUser: Int = 0, val signInNeeded: Boolean = false)

/** The queue of journal entries (see `docs/spec/offline-queue.md`, Journal entries). */
class JournalQueue(private val store: JournalStore) {
    private val delivery = Mutex()
    private var signInNeeded = false
    private var userId: String? = null

    private val _status = MutableStateFlow(status())
    val status: StateFlow<JournalStatus> = _status.asStateFlow()

    fun entries(): List<QueuedEntry> = store.all()

    /** Puts [entry] into the queue. False if the queue is full; the entry is not saved then. */
    @Synchronized
    fun add(entry: JournalEntry, deviceId: String, userId: String): Boolean {
        if (store.all().size >= MAX_ENTRIES) return false
        store.add(entry, deviceId, userId)
        update()
        return true
    }

    /** Makes an entry that was set aside wait again. */
    fun sendAgain(id: Long) {
        store.setFailure(id, null)
        update()
    }

    fun delete(id: Long) {
        store.remove(id)
        update()
    }

    /** Removes all entries of a user whose account was deleted. */
    fun deleteAllOf(userId: String) {
        store.all().filter { it.userId == userId }.forEach { store.remove(it.id) }
        update()
    }

    /** Delivers the waiting entries of the signed-in user, one request at a time, oldest first. */
    suspend fun deliver(session: NoteSession) = delivery.withLock {
        userId = session.currentUserId
        signInNeeded = false
        try {
            while (true) {
                val user = session.currentUserId
                if (user == null) {
                    signInNeeded = store.all().any { it.failure == null }
                    return@withLock
                }
                userId = user
                val next = store.all().firstOrNull { it.failure == null && it.userId == user } ?: return@withLock
                val claims = session.currentClaims ?: run {
                    signInNeeded = true
                    return@withLock
                }
                try {
                    session.createNote(JournalNote.body(next.entry, claims, next.deviceId))
                    store.remove(next.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    when (outcome(e)) {
                        Outcome.WAIT -> return@withLock
                        Outcome.SIGN_IN -> {
                            signInNeeded = true
                            return@withLock
                        }
                        Outcome.SET_ASIDE -> store.setFailure(next.id, message(e))
                    }
                }
                update()
            }
        } finally {
            update()
        }
    }

    private enum class Outcome { WAIT, SIGN_IN, SET_ASIDE }

    private fun outcome(e: Exception): Outcome = when {
        e is IOException -> Outcome.WAIT
        e is OptiCloudException.NotSignedIn -> Outcome.SIGN_IN
        e is OptiCloudException.Api && e.path == RENEWAL_PATH -> Outcome.SIGN_IN
        e is OptiCloudException.Api && e.status == 401 -> Outcome.SIGN_IN
        e is OptiCloudException.Api && (e.status == 429 || e.status >= 500) -> Outcome.WAIT
        else -> Outcome.SET_ASIDE
    }

    private fun message(e: Exception): String = when (e) {
        is OptiCloudException.Api -> e.serverMessage?.takeIf { it.isNotBlank() } ?: "HTTP ${e.status}"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun update() {
        _status.value = status()
    }

    private fun status(): JournalStatus {
        val all = store.all()
        val waiting = all.filter { it.failure == null }
        val user = userId
        return JournalStatus(
            waiting = waiting.size,
            setAside = all.size - waiting.size,
            otherUser = if (user == null) 0 else waiting.count { it.userId != user },
            signInNeeded = signInNeeded && waiting.isNotEmpty(),
        )
    }

    companion object {
        const val MAX_ENTRIES = 500

        /** A failed request here means that the session cannot be renewed. */
        private const val RENEWAL_PATH = "/api/auth/token"
    }
}

/** A queue that lives only in memory, for tests. */
class MemoryJournalStore : JournalStore {
    private val entries = mutableListOf<QueuedEntry>()
    private var nextId = 1L

    override fun add(entry: JournalEntry, deviceId: String, userId: String): Long =
        nextId++.also { entries += QueuedEntry(it, entry, deviceId, userId) }

    override fun all(): List<QueuedEntry> = entries.toList()

    override fun setFailure(id: Long, failure: String?) {
        val index = entries.indexOfFirst { it.id == id }
        if (index >= 0) entries[index] = entries[index].copy(failure = failure)
    }

    override fun remove(id: Long) {
        entries.removeAll { it.id == id }
    }
}
