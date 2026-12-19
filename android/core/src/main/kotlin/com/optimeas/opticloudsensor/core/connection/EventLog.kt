package com.optimeas.opticloudsensor.core.connection

import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * An entry of the log that the diagnosis shows. It holds no text in a language: [subject] is what the event is about,
 * such as the method of a command, and [detail] holds values as they were sent or received.
 */
@Serializable
data class LogEntry(val ts: Long, val event: Event, val subject: String? = null, val detail: String? = null) {
    enum class Event {
        APP_STARTED,
        FOREGROUND,
        BACKGROUND,

        /** The ticks stopped for longer than the maximum age of values; [subject] is the length in seconds. */
        PAUSED,

        /** The connection state changed; [subject] is a [State], [detail] a [ConnectionReason] or null. */
        STATE,
        BOUND,
        SHARED_READ,
        SHARED_AFTER_CONNECT,
        SHARED_CHANGED,
        SHARED_UNREADABLE,

        /** A shared attribute, the [subject], has a value the app cannot use. */
        VALUE_IGNORED,
        COMMAND,
        COMMAND_UNREADABLE,
        TELEMETRY_SENT,
        ATTRIBUTE_SENT,
        ATTRIBUTE_NOT_SENT,
        ;

        val isProblem: Boolean
            get() = this in setOf(SHARED_UNREADABLE, VALUE_IGNORED, COMMAND_UNREADABLE, ATTRIBUTE_NOT_SENT)
    }

    enum class State { DISCONNECTED, CONNECTING, CONNECTED, WAITING, REFUSED }
}

/** Where the log is kept across restarts of the app. */
interface LogStore {
    /** All entries, oldest first. */
    fun load(): List<LogEntry>

    fun append(entry: LogEntry)

    fun replace(entries: List<LogEntry>)
}

/**
 * The log of the diagnosis: commands, shared attributes, values the app could not use, connection changes, and starts
 * of the app. It holds the last [CAPACITY] entries.
 */
class EventLog(private val store: LogStore? = null, private val clock: () -> Long = System::currentTimeMillis) {
    private var stored = 0
    private val _entries = MutableStateFlow(store?.load().orEmpty().also { stored = it.size }.takeLast(CAPACITY).reversed())

    /** The newest entry first. */
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    @Synchronized
    fun add(event: LogEntry.Event, subject: String? = null, detail: String? = null) {
        val entry = LogEntry(clock(), event, subject, detail)
        _entries.value = (listOf(entry) + _entries.value).take(CAPACITY)
        if (stored >= CAPACITY + SLACK) {
            rewrite()
        } else {
            store?.append(entry)
            stored++
        }
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        rewrite()
    }

    private fun rewrite() {
        store?.replace(_entries.value.reversed())
        stored = _entries.value.size
    }

    companion object {
        const val CAPACITY = 1000

        /** The store may hold this many more entries before it is written again without the oldest. */
        private const val SLACK = 200
    }
}

/** Keeps the log in [file], one line of JSON per entry. A line that cannot be read is skipped. */
class FileLogStore(private val file: File) : LogStore {
    private val json = Json { ignoreUnknownKeys = true }

    override fun load(): List<LogEntry> {
        val text = try {
            if (file.exists()) file.readText() else return emptyList()
        } catch (_: IOException) {
            return emptyList()
        }
        val entries = text.lineSequence().filter { it.isNotEmpty() }
            .mapNotNull { runCatching { json.decodeFromString(LogEntry.serializer(), it) }.getOrNull() }.toList()
        // A line cut off by a crash would swallow the next entry appended to it.
        if (text.isNotEmpty() && !text.endsWith('\n')) replace(entries)
        return entries
    }

    override fun append(entry: LogEntry) = write { file.appendText(line(entry)) }

    override fun replace(entries: List<LogEntry>) = write { file.writeText(entries.joinToString("", transform = ::line)) }

    private fun line(entry: LogEntry) = json.encodeToString(LogEntry.serializer(), entry) + "\n"

    /** A full or broken storage must not stop the app; the entry is then in memory only. */
    private fun write(action: () -> Unit) {
        try {
            action()
        } catch (_: IOException) {
        }
    }
}
