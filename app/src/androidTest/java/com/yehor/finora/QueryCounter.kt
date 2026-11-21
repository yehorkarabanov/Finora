package com.yehor.finora

import androidx.room.RoomDatabase
import com.yehor.finora.data.db.FinoraDatabase
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger

/** Counts the SELECT statements a Room database runs, to assert a flow's query count stays constant. */
class QueryCounter {
    private val count = AtomicInteger()

    fun install(builder: RoomDatabase.Builder<FinoraDatabase>): RoomDatabase.Builder<FinoraDatabase> =
        builder.setQueryCallback({ sql, _ -> record(sql) }, Executor { it.run() })

    private fun record(sql: String) {
        val s = sql.trim()
        if (!s.startsWith("SELECT", ignoreCase = true)) return
        if (s.contains("room_table_modification_log", ignoreCase = true)) return
        if (s.contains("sqlite_master", ignoreCase = true)) return
        count.incrementAndGet()
    }

    /** SELECTs seen since the last [reset]; PRAGMA, transaction control, invalidation-tracker and schema statements are ignored. */
    fun selects(): Int = count.get()

    fun reset() = count.set(0)
}
