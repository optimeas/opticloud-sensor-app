package com.optimeas.opticloudsensor.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.optimeas.opticloudsensor.core.JournalEntry
import com.optimeas.opticloudsensor.core.journal.JournalStore
import com.optimeas.opticloudsensor.core.journal.QueuedEntry

/** The queue of journal entries in a database on the phone; it survives a restart of the app and of the phone. */
class SqliteJournalStore(context: Context) : JournalStore {
    private val database = Helper(context).writableDatabase

    @Synchronized
    override fun add(entry: JournalEntry, deviceId: String, userId: String): Long =
        database.insertOrThrow(TABLE, null, ContentValues().apply {
            put("title", entry.title)
            put("text", entry.text)
            put("status", entry.status.name)
            put("priority", entry.priority.name)
            put("savedAt", entry.savedAt)
            put("utcOffset", entry.utcOffsetMinutes)
            put("latitude", entry.latitude)
            put("longitude", entry.longitude)
            put("deviceId", deviceId)
            put("userId", userId)
        })

    @Synchronized
    override fun all(): List<QueuedEntry> =
        database.rawQuery("SELECT * FROM $TABLE ORDER BY id", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.entry()) }
        }

    @Synchronized
    override fun setFailure(id: Long, failure: String?) {
        database.update(TABLE, ContentValues().apply { put("failure", failure) }, "id = ?", arrayOf(id.toString()))
    }

    @Synchronized
    override fun remove(id: Long) {
        database.delete(TABLE, "id = ?", arrayOf(id.toString()))
    }

    private fun Cursor.entry(): QueuedEntry {
        fun string(name: String) = getString(getColumnIndexOrThrow(name))
        fun double(name: String) = getColumnIndexOrThrow(name).let { if (isNull(it)) null else getDouble(it) }
        return QueuedEntry(
            id = getLong(getColumnIndexOrThrow("id")),
            entry = JournalEntry(
                title = string("title"),
                text = string("text"),
                status = JournalEntry.Status.valueOf(string("status")),
                priority = JournalEntry.Priority.valueOf(string("priority")),
                savedAt = getLong(getColumnIndexOrThrow("savedAt")),
                utcOffsetMinutes = getInt(getColumnIndexOrThrow("utcOffset")),
                latitude = double("latitude"),
                longitude = double("longitude"),
            ),
            deviceId = string("deviceId"),
            userId = string("userId"),
            failure = string("failure"),
        )
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, "journal.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE $TABLE (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL, text TEXT NOT NULL, status TEXT NOT NULL, priority TEXT NOT NULL,
                    savedAt INTEGER NOT NULL, utcOffset INTEGER NOT NULL, latitude REAL, longitude REAL,
                    deviceId TEXT NOT NULL, userId TEXT NOT NULL, failure TEXT
                )
                """.trimIndent(),
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private companion object {
        const val TABLE = "journal"
    }
}
