package com.yehor.finora.ui.data

import com.yehor.finora.designsystem.component.input.CalendarLogic
import com.yehor.finora.domain.dataio.DataSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The days of the first and of the last operation. The last one can be in the future. */
internal data class RecordedPeriod(val from: LocalDate, val to: LocalDate) {
    /** Counted as days of the calendar, both of them included: a day of 23 hours is a day as well. */
    val days: Int get() = CalendarLogic.days(from, to)
}

/** Null without operations. */
internal fun DataSummary.recordedPeriod(zone: ZoneId): RecordedPeriod? = recordedPeriod(firstOperationAt, lastOperationAt, zone)

internal fun recordedPeriod(firstAt: Long?, lastAt: Long?, zone: ZoneId): RecordedPeriod? {
    if (firstAt == null || lastAt == null) return null
    fun day(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    return RecordedPeriod(day(firstAt), day(lastAt))
}
