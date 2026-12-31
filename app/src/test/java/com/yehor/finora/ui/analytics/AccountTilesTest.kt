package com.yehor.finora.ui.analytics

import com.yehor.finora.domain.analytics.AccountFigures
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountTilesTest {
    private val pln = CurrencyRegistry.get("PLN")

    private fun tiles(income: Long = 0, expense: Long = 0, moved: Pair<Long, Long> = 0L to 0L, initial: Long = 0, others: Long = 0) = accountTiles(
        AccountFigures(
            currency = pln,
            balanceAtStart = Money(0, pln),
            balanceAtEnd = Money(0, pln),
            income = Money(income, pln),
            expense = Money(expense, pln),
            transfersIn = Money(moved.first, pln),
            transfersOut = Money(moved.second, pln),
            initialBalanceInPeriod = Money(initial, pln),
            paidForOthers = Money(others, pln),
        ),
    ).map { pair -> pair.map { it.flow } }

    @Test
    fun withoutMovementThereAreNoTiles() = assertEquals(emptyList<Any>(), tiles())

    @Test
    fun expensesStandBesideIncomeEvenWithoutIt() =
        assertEquals(listOf(listOf(AccountFlow.INCOME, AccountFlow.EXPENSES)), tiles(expense = 500))

    @Test
    fun transfersAreTheSecondPair() = assertEquals(
        listOf(listOf(AccountFlow.INCOME, AccountFlow.EXPENSES), listOf(AccountFlow.TRANSFERS_IN, AccountFlow.TRANSFERS_OUT)),
        tiles(income = 900, expense = 500, moved = 100L to 200L),
    )

    @Test
    fun aDebtHasOnlyItsTransfers() = assertEquals(listOf(listOf(AccountFlow.TRANSFERS_OUT)), tiles(moved = 0L to 200L))

    @Test
    fun noFlowIsLost() = assertEquals(
        listOf(
            listOf(AccountFlow.INCOME, AccountFlow.EXPENSES),
            listOf(AccountFlow.TRANSFERS_IN, AccountFlow.PAID_FOR_OTHERS),
            listOf(AccountFlow.INITIAL),
        ),
        tiles(income = 1, moved = 1L to 0L, initial = 1, others = 1),
    )
}
