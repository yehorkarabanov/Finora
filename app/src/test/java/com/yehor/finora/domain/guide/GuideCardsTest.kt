package com.yehor.finora.domain.guide

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideCardsTest {

    private val today = LocalDate.of(2026, 12, 24)
    private val newcomer = GuideProgress(newcomer = true, welcomed = true)
    private val regular = GuideProgress(newcomer = false)
    private val oneAccount = GuideFacts(hasAccounts = true, hasDebts = false, operations = 0)
    private val busy = GuideFacts(hasAccounts = true, hasDebts = true, operations = GuideCards.BACKUP_AFTER)

    /** Somebody new who has seen the guide's contents. */
    private val settledIn = newcomer.copy(guideOpened = true)

    private fun pick(progress: GuideProgress, facts: GuideFacts) = GuideCards.pick(progress, facts, today)

    @Test
    fun `the welcome is for an empty app that has not shown it`() {
        assertTrue(GuideCards.showsWelcome(GuideProgress(newcomer = true)))
        assertFalse(GuideCards.showsWelcome(newcomer))
        assertFalse(GuideCards.showsWelcome(regular))
        assertFalse("not decided yet", GuideCards.showsWelcome(GuideProgress()))
    }

    @Test
    fun `no card before it is known who this is, or under the welcome`() {
        assertNull(pick(GuideProgress(), oneAccount))
        assertNull(pick(GuideProgress(newcomer = true), oneAccount))
    }

    @Test
    fun `without an account there is only the way to the guide, whoever it is`() {
        val empty = GuideFacts(hasAccounts = false, hasDebts = false, operations = 0)
        assertEquals(GuideCard.NO_ACCOUNT, pick(newcomer, empty))
        assertEquals(GuideCard.NO_ACCOUNT, pick(regular.copy(guideOpened = true, lastClosed = today), empty))
    }

    @Test
    fun `somebody new is led to the first expense, then to the guide`() {
        assertEquals(GuideCard.FIRST_EXPENSE, pick(newcomer, oneAccount))
        assertEquals(GuideCard.SEE_MORE, pick(newcomer, oneAccount.copy(operations = 1)))
        assertNull(pick(settledIn, oneAccount.copy(operations = 1)))
    }

    @Test
    fun `a closed card does not come back`() {
        val closed = newcomer.copy(closedCards = setOf(GuideCard.FIRST_EXPENSE), lastClosed = today.minusDays(1))
        assertNull(pick(closed, oneAccount))
        assertEquals(GuideCard.SEE_MORE, pick(closed, oneAccount.copy(operations = 1)))
    }

    @Test
    fun `tips come one at a time, the most specific first`() {
        assertEquals(GuideCard.TIP_DEBTS, pick(settledIn, busy))
        assertEquals(GuideCard.TIP_GESTURES, pick(settledIn, busy.copy(hasDebts = false)))
        assertNull(pick(settledIn, busy.copy(hasDebts = false, operations = GuideCards.GESTURES_AFTER - 1)))
    }

    @Test
    fun `a topic somebody has already looked at needs no tip`() =
        assertEquals(GuideCard.TIP_GESTURES, pick(settledIn.copy(openedTopics = setOf(GuideTopic.DEBTS)), busy))

    @Test
    fun `after a closed card the next one waits for another day`() {
        val closed = settledIn.copy(closedCards = setOf(GuideCard.TIP_DEBTS), lastClosed = today)
        assertNull(pick(closed, busy))
        assertEquals(GuideCard.TIP_GESTURES, GuideCards.pick(closed, busy, today.plusDays(1)))
    }

    @Test
    fun `operations are counted only while the count can still matter`() {
        assertTrue(GuideCards.countsOperations(newcomer))
        assertTrue("two tips are left", GuideCards.countsOperations(settledIn))
        val seen = settledIn.copy(openedTopics = setOf(GuideTopic.GESTURES), closedCards = setOf(GuideCard.TIP_BACKUP))
        assertFalse(GuideCards.countsOperations(seen))
        assertNull(pick(seen, GuideFacts(hasAccounts = true, hasDebts = false, operations = Int.MAX_VALUE)))
        assertFalse(GuideCards.countsOperations(regular))
    }

    @Test
    fun `somebody who knew the app before hears once that the guide is there, and nothing else`() {
        assertEquals(GuideCard.INTRO, pick(regular, busy))
        assertNull(pick(regular.copy(guideOpened = true), busy))
        assertNull(pick(regular.copy(closedCards = setOf(GuideCard.INTRO), lastClosed = today.minusDays(9)), busy))
    }
}
