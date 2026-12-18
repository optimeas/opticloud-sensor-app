package com.optimeas.opticloudsensor.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import com.optimeas.opticloudsensor.core.JournalEntry
import com.optimeas.opticloudsensor.core.SessionClaims
import com.optimeas.opticloudsensor.core.api.OptiCloudClient
import com.optimeas.opticloudsensor.core.journal.JournalQueue
import com.optimeas.opticloudsensor.core.journal.NoteSession
import java.time.ZoneId
import java.time.Instant
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

/** What the user filled in for a journal entry (see `docs/spec/journal.md`, Entry). */
data class NoteInput(
    val title: String,
    val text: String,
    val status: JournalEntry.Status = JournalEntry.Status.CREATED,
    val priority: JournalEntry.Priority = JournalEntry.Priority.MEDIUM,
)

/** Whether an entry was saved, and if not, why. */
enum class SaveResult { SAVED, FULL, NOT_SIGNED_IN }

/**
 * The journal of the app: saving entries with the position at that moment, and delivering the queue
 * (see `docs/spec/offline-queue.md`, Journal entries) right after saving, when the app comes to the foreground,
 * after a sign-in, and every 60 seconds while the app runs and an entry waits.
 */
class Journal(
    private val context: Context,
    private val scope: CoroutineScope,
    private val client: () -> OptiCloudClient,
    private val deviceId: () -> String?,
) {
    val queue = JournalQueue(SqliteJournalStore(context))

    private val session = object : NoteSession {
        override val currentUserId: String? get() = client().takeIf { it.isSignedIn }?.claims?.userId

        override val currentClaims: SessionClaims?
            get() {
                val claims = client().claims ?: return null
                return SessionClaims(
                    claims.tenantId ?: return null,
                    claims.projectId ?: return null,
                    claims.authorityDataId ?: return null,
                )
            }

        override suspend fun createNote(body: JsonObject) = client().createNote(body)
    }

    /** Starts delivering on the occasions of the specification. */
    fun follow(foreground: Flow<Boolean>, signedIn: Flow<Boolean>) {
        scope.launch {
            combine(foreground, signedIn) { visible, user -> visible to user }.collectLatest { (visible, user) ->
                if (visible && user) deliver()
            }
        }
        scope.launch {
            while (true) {
                delay(RETRY_MILLIS)
                if (queue.status.value.waiting > 0) deliver()
            }
        }
    }

    /**
     * Saves an entry for the chosen device and the signed-in user and starts delivering it. Without a user or with
     * a full queue the entry is not saved.
     */
    suspend fun save(input: NoteInput): SaveResult {
        val userId = session.currentUserId ?: return SaveResult.NOT_SIGNED_IN
        val device = deviceId() ?: return SaveResult.NOT_SIGNED_IN
        val savedAt = System.currentTimeMillis()
        val offset = ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(savedAt)).totalSeconds / 60
        val position = position()
        val entry = JournalEntry(
            title = input.title,
            text = input.text,
            status = input.status,
            priority = input.priority,
            savedAt = savedAt,
            utcOffsetMinutes = offset,
            latitude = position?.latitude,
            longitude = position?.longitude,
        )
        if (!queue.add(entry, device, userId)) return SaveResult.FULL
        deliver()
        return SaveResult.SAVED
    }

    private var delivery: Job? = null

    /** Delivers the queue in the background; a delivery under way is not started twice. */
    fun deliver() {
        if (delivery?.isActive == true) return
        delivery = scope.launch { queue.deliver(session) }
    }

    /** The current position, if the user allowed location; waits at most 5 seconds for one. */
    private suspend fun position(): Location? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        return withTimeoutOrNull(POSITION_TIMEOUT_MILLIS) {
            suspendCancellableCoroutine { continuation ->
                val cancel = CancellationSignal()
                continuation.invokeOnCancellation { cancel.cancel() }
                try {
                    manager.getCurrentLocation(provider, cancel, context.mainExecutor) { continuation.resume(it) }
                } catch (e: SecurityException) {
                    continuation.resume(null)
                }
            }
        }
    }

    private companion object {
        const val RETRY_MILLIS = 60_000L
        const val POSITION_TIMEOUT_MILLIS = 5_000L
    }
}
