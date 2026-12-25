package com.yehor.finora.domain.payment

import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentDraftTest {
    private val typed = Recorded.Typed(Money(100, CurrencyRegistry.get("EUR")), Money(427, CurrencyRegistry.get("PLN")))

    @Test
    fun `a ticked main account stays`() {
        val draft = PaymentDraft(1, SplitDraft(ShareRule.Fraction(2), listOf(SplitPerson(2))))
        assertEquals(draft, draft.normalized(setOf(1, 2)))
        assertTrue(draft.isSeveral)
    }

    @Test
    fun `the next account takes the place of an unticked one`() {
        val draft = PaymentDraft(1, SplitDraft(null, listOf(SplitPerson(2, ShareRule.Fraction(4)), SplitPerson(3, ShareRule.Equal, typed))))
        assertEquals(PaymentDraft(2, SplitDraft(ShareRule.Fraction(4), listOf(SplitPerson(3, ShareRule.Equal, typed)))), draft.normalized(setOf(1, 2)))
    }

    @Test
    fun `the bill keeps its currency`() {
        val draft = PaymentDraft(1, SplitDraft(null, listOf(SplitPerson(3, ShareRule.Equal, typed), SplitPerson(2, ShareRule.Fraction(4)))))
        assertEquals(PaymentDraft(2, SplitDraft(ShareRule.Fraction(4), listOf(SplitPerson(3, ShareRule.Equal, typed)))), draft.normalized(setOf(1, 2)))
        assertNull(draft.normalized(setOf(1)))
    }

    @Test
    fun `one account left is not several`() {
        assertFalse(PaymentDraft(1, SplitDraft(ShareRule.Equal, emptyList())).isSeveral)
        assertFalse(PaymentDraft(1, SplitDraft(null, listOf(SplitPerson(2)))).normalized(setOf(2))!!.isSeveral)
    }

    @Test
    fun `with nobody ticked the main account pays`() {
        assertEquals(PaymentDraft(1, SplitDraft(ShareRule.Equal, emptyList())), PaymentDraft(1, SplitDraft(null, emptyList())).normalized(setOf(1)))
    }
}
