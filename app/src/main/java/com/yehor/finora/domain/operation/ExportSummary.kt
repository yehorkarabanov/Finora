package com.yehor.finora.domain.operation

import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Money

/** What the CSV export would contain for the current filter. */
data class ExportSummary(
    val count: Int,
    val firstAt: Long?,
    val lastAt: Long?,
    val currencies: List<String>,
    /** The first operations of the file, at most [SHOWN_LINES]. */
    val lines: List<ExportLine> = emptyList(),
) {
    companion object {
        val EMPTY = ExportSummary(0, null, null, emptyList())

        const val SHOWN_LINES = 3
    }
}

/** One operation of the file: when it was, the name of its category and the amount with its sign, as the export writes them. */
data class ExportLine(val type: OperationType, val occurredAt: Long, val category: String?, val amount: Money?)

/** The entry whose amount the export gives an operation of [type]: what left an account, or else the first one. */
fun <T> List<T>.exportedEntry(type: OperationType, minor: (T) -> Long): T? =
    (if (type == OperationType.INCOME) null else firstOrNull { minor(it) < 0 }) ?: firstOrNull()
