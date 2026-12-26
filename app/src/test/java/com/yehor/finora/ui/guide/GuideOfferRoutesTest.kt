package com.yehor.finora.ui.guide

import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.navigation.AccountDetail
import com.yehor.finora.ui.navigation.AccountNew
import com.yehor.finora.ui.navigation.AccountsRoute
import com.yehor.finora.ui.navigation.DashboardRoute
import com.yehor.finora.ui.navigation.Data
import com.yehor.finora.ui.navigation.Guide
import com.yehor.finora.ui.navigation.GuideChapterRoute
import com.yehor.finora.ui.navigation.RecurringNew
import com.yehor.finora.ui.navigation.StatisticsRoute
import com.yehor.finora.ui.navigation.TransactionEdit
import com.yehor.finora.ui.navigation.TransactionNew
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.TransactionsRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which page brings up which chapter. */
class GuideOfferRoutesTest {

    private val debts = setOf(7L)

    @Test
    fun `a page is explained by the chapter about it`() {
        assertEquals(GuideTopic.HISTORY, TransactionsRoute.explainedBy(debts::contains))
        assertEquals("the same page, filtered", GuideTopic.HISTORY, TransactionsPreset("x").explainedBy(debts::contains))
        assertEquals(GuideTopic.ACCOUNTS, AccountsRoute.explainedBy(debts::contains))
        assertEquals(GuideTopic.STATISTICS, StatisticsRoute.explainedBy(debts::contains))
        assertEquals(GuideTopic.BACKUP, Data.explainedBy(debts::contains))
    }

    @Test
    fun `of the accounts only a debt has a chapter`() {
        assertEquals(GuideTopic.DEBTS, AccountDetail(7).explainedBy(debts::contains))
        assertNull(AccountDetail(1).explainedBy(debts::contains))
    }

    @Test
    fun `nothing over Home, a form or the guide itself`() =
        listOf(DashboardRoute, TransactionNew(), TransactionEdit(1), AccountNew, RecurringNew, Guide, GuideChapterRoute(GuideTopic.HISTORY))
            .forEach { assertNull("$it", it.explainedBy(debts::contains)) }
}
