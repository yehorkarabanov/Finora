package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.dataio.DataSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class HomeNoticesTest {

    private val now = 1_800_000_000_000L

    private fun summary(entries: Int, days: Long) = DataSummary(
        accounts = 1, activeAccounts = 1, categories = 60, tags = 0, transactions = entries, transfers = 0, schedules = 0,
        firstOperationAt = (now - TimeUnit.DAYS.toMillis(days)).takeIf { entries > 0 }, lastOperationAt = null,
        databaseBytes = 0, schemaVersion = 8,
    )

    @Test
    fun `a fresh app does not nag about backups`() {
        assertFalse(worthBackingUp(summary(entries = 0, days = 0), now))
        assertFalse(worthBackingUp(summary(entries = 9, days = 6), now))
    }

    @Test
    fun `a dozen entries or a week of use is worth it`() {
        assertTrue(worthBackingUp(summary(entries = 10, days = 0), now))
        assertTrue(worthBackingUp(summary(entries = 1, days = 7), now))
    }
}
