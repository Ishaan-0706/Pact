package com.socialscreentime.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.socialscreentime.model.UsageEvent
import java.util.UUID
import kotlin.math.max

interface UsageLedgerStore {
    fun insert(event: UsageEvent)
    fun getPending(): List<UsageEvent>
    fun markSynced(eventIds: List<String>)
    fun getLastKnownRemainingSeconds(): Int
    fun setLastKnownRemainingSeconds(seconds: Int)
}

class InMemoryUsageLedgerStore(initialRemainingSeconds: Int = 120) : UsageLedgerStore {
    private val events = linkedMapOf<String, Pair<UsageEvent, Boolean>>()
    private var lastKnownRemaining = initialRemainingSeconds

    override fun insert(event: UsageEvent) {
        events.putIfAbsent(event.eventId, event to false)
    }

    override fun getPending(): List<UsageEvent> =
        events.values.filter { !it.second }.map { it.first }

    override fun markSynced(eventIds: List<String>) {
        eventIds.forEach { id ->
            events[id]?.let { (event, _) -> events[id] = event to true }
        }
    }

    override fun getLastKnownRemainingSeconds(): Int = lastKnownRemaining

    override fun setLastKnownRemainingSeconds(seconds: Int) {
        lastKnownRemaining = max(0, seconds)
    }
}

class SqliteUsageLedgerStore(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION), UsageLedgerStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE usage_events (
                event_id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                app_id TEXT NOT NULL,
                started_at TEXT NOT NULL,
                duration_seconds INTEGER NOT NULL,
                is_offline_reconciliation INTEGER NOT NULL,
                synced INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE ledger_meta (
                key TEXT PRIMARY KEY,
                value INTEGER NOT NULL
            )
            """.trimIndent()
        )
        // Default prototype pool = 120s until authoritative server state arrives.
        db.execSQL("INSERT INTO ledger_meta (key, value) VALUES ('last_known_remaining', 120)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun insert(event: UsageEvent) {
        val values = ContentValues().apply {
            put("event_id", event.eventId)
            put("group_id", event.groupId)
            put("app_id", event.appId)
            put("started_at", event.startedAt)
            put("duration_seconds", event.durationSeconds)
            put("is_offline_reconciliation", if (event.isOfflineReconciliation) 1 else 0)
            put("synced", 0)
        }
        writableDatabase.insertWithOnConflict("usage_events", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    override fun getPending(): List<UsageEvent> {
        val list = mutableListOf<UsageEvent>()
        readableDatabase.rawQuery(
            "SELECT event_id, group_id, app_id, started_at, duration_seconds, is_offline_reconciliation FROM usage_events WHERE synced = 0 ORDER BY rowid ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    UsageEvent(
                        eventId = cursor.getString(0),
                        groupId = cursor.getString(1),
                        appId = cursor.getString(2),
                        startedAt = cursor.getString(3),
                        durationSeconds = cursor.getInt(4),
                        isOfflineReconciliation = cursor.getInt(5) == 1
                    )
                )
            }
        }
        return list
    }

    override fun markSynced(eventIds: List<String>) {
        if (eventIds.isEmpty()) return
        writableDatabase.beginTransaction()
        try {
            val values = ContentValues().apply { put("synced", 1) }
            for (id in eventIds) {
                writableDatabase.update("usage_events", values, "event_id = ?", arrayOf(id))
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    override fun getLastKnownRemainingSeconds(): Int {
        readableDatabase.rawQuery(
            "SELECT value FROM ledger_meta WHERE key = 'last_known_remaining'",
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    override fun setLastKnownRemainingSeconds(seconds: Int) {
        val values = ContentValues().apply {
            put("key", "last_known_remaining")
            put("value", max(0, seconds))
        }
        writableDatabase.insertWithOnConflict("ledger_meta", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    companion object {
        private const val DB_NAME = "social_screentime_ledger.db"
        private const val DB_VERSION = 1
    }
}

/**
 * Offline-resilient local usage ledger.
 * Server remains authoritative; this class only caps optimistically against last-known remaining seconds.
 */
class LocalUsageLedger(
    private val store: UsageLedgerStore,
    private val groupId: String,
    private val uuidProvider: () -> String = { UUID.randomUUID().toString() }
) {
    fun recordUsage(
        startedAtIso: String,
        durationSeconds: Int,
        isOfflineReconciliation: Boolean = false
    ): UsageEvent {
        require(durationSeconds in 1..300) {
            "durationSeconds must be between 1 and 300, got $durationSeconds"
        }
        val event = UsageEvent(
            eventId = uuidProvider(),
            groupId = groupId,
            appId = UsageEvent.TARGET_APP_PACKAGE,
            startedAt = startedAtIso,
            durationSeconds = durationSeconds,
            isOfflineReconciliation = isOfflineReconciliation
        )
        store.insert(event)
        return event
    }

    fun pendingEvents(): List<UsageEvent> = store.getPending()

    fun optimisticRemainingSeconds(): Int {
        val pendingConsumed = store.getPending().sumOf { it.durationSeconds }
        return max(0, store.getLastKnownRemainingSeconds() - pendingConsumed)
    }

    fun isOptimisticallyExhausted(): Boolean = optimisticRemainingSeconds() <= 0

    fun applyServerSyncResult(
        acceptedEventIds: List<String>,
        duplicateEventIds: List<String>,
        authoritativeRemainingSeconds: Int,
        rejectedEventIds: List<String> = emptyList()
    ) {
        store.markSynced(acceptedEventIds + duplicateEventIds + rejectedEventIds)
        store.setLastKnownRemainingSeconds(authoritativeRemainingSeconds)
    }

    fun updateAuthoritativeRemaining(seconds: Int) {
        store.setLastKnownRemainingSeconds(seconds)
    }
}
