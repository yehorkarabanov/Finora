package com.yehor.finora.designsystem.component.receipt

import com.yehor.finora.designsystem.component.receipt.DetailsKind.ACCOUNT
import com.yehor.finora.designsystem.component.receipt.DetailsKind.CATEGORY
import com.yehor.finora.designsystem.component.receipt.DetailsKind.DATE
import com.yehor.finora.designsystem.component.receipt.DetailsKind.EXTRA
import com.yehor.finora.designsystem.component.receipt.DetailsKind.NOTE
import com.yehor.finora.designsystem.component.receipt.DetailsKind.PAYMENT
import com.yehor.finora.designsystem.component.receipt.DetailsKind.ROUTE
import com.yehor.finora.designsystem.component.receipt.DetailsKind.SCHEDULE
import com.yehor.finora.designsystem.component.receipt.DetailsKind.SHORTCUTS
import com.yehor.finora.designsystem.component.receipt.DetailsKind.SPLIT
import org.junit.Assert.assertEquals
import org.junit.Test

/** The order of a receipt, whatever the order of the form. */
class DetailsFormTest {
    @Test
    fun `an expense`() = assertEquals(
        listOf(listOf(NOTE), listOf(CATEGORY, SHORTCUTS, ACCOUNT, DATE), listOf(EXTRA, EXTRA)),
        receiptParts(listOf(ACCOUNT, CATEGORY, DATE, NOTE, EXTRA, EXTRA, SHORTCUTS)),
    )

    @Test
    fun `a transfer begins with its accounts`() = assertEquals(
        listOf(listOf(NOTE), listOf(ROUTE), listOf(CATEGORY, SHORTCUTS, DATE), listOf(EXTRA)),
        receiptParts(listOf(ROUTE, CATEGORY, DATE, NOTE, EXTRA, SHORTCUTS)),
    )

    @Test
    fun `several accounts and a split have parts of their own`() = assertEquals(
        listOf(listOf(NOTE), listOf(CATEGORY, SHORTCUTS, DATE), listOf(PAYMENT), listOf(SPLIT), listOf(EXTRA)),
        receiptParts(listOf(PAYMENT, CATEGORY, DATE, NOTE, EXTRA, SPLIT, SHORTCUTS)),
    )

    @Test
    fun `a schedule stands between what it is for and the tags`() = assertEquals(
        listOf(listOf(NOTE), listOf(CATEGORY, SHORTCUTS, ACCOUNT), listOf(SCHEDULE), listOf(EXTRA)),
        receiptParts(listOf(NOTE, CATEGORY, SHORTCUTS, ACCOUNT, SCHEDULE, EXTRA)),
    )

    @Test
    fun `no kind is lost`() = assertEquals(DetailsKind.entries.toSet(), receiptParts(DetailsKind.entries).flatten().toSet())
}
