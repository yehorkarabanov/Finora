package com.yehor.finora.data.dataio

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yehor.finora.domain.dataio.DataSummary

object DataSummaryReader {

    fun read(db: SupportSQLiteDatabase, databaseBytes: Long, schemaVersion: Int): DataSummary =
        read({ sql -> db.query(sql).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null } }, databaseBytes, schemaVersion)

    /** Without Room, for a file that may have an older schema: what it has no table for counts as zero. */
    fun read(db: SQLiteDatabase, databaseBytes: Long): DataSummary = read(
        { sql ->
            runCatching { db.rawQuery(sql, null).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null } }.getOrNull()
        },
        databaseBytes,
        db.version,
    )

    private fun read(query: (String) -> Long?, databaseBytes: Long, schemaVersion: Int): DataSummary {
        fun count(sql: String) = (query(sql) ?: 0L).toInt()
        val accounts = count("SELECT COUNT(*) FROM account")
        val activeAccounts = count("SELECT COUNT(*) FROM account WHERE status = 'ACTIVE'")
        val categories = count("SELECT COUNT(*) FROM category")
        val tags = count("SELECT COUNT(*) FROM tag")
        val transactions = count("SELECT COUNT(*) FROM operation WHERE type IN ('INCOME', 'EXPENSE')")
        val transfers = count("SELECT COUNT(*) FROM operation WHERE type = 'TRANSFER'")
        val schedules = count("SELECT COUNT(*) FROM recurring_schedule")
        val firstOp = query("SELECT MIN(occurred_at) FROM operation WHERE type <> 'OPENING_BALANCE'")
        val lastOp = query("SELECT MAX(occurred_at) FROM operation WHERE type <> 'OPENING_BALANCE'")

        return DataSummary(
            accounts = accounts,
            activeAccounts = activeAccounts,
            categories = categories,
            tags = tags,
            transactions = transactions,
            transfers = transfers,
            schedules = schedules,
            firstOperationAt = firstOp,
            lastOperationAt = lastOp,
            databaseBytes = databaseBytes,
            schemaVersion = schemaVersion,
        )
    }
}
