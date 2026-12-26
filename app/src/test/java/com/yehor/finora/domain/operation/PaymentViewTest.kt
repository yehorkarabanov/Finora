package com.yehor.finora.domain.operation

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.ShareRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a list shows of a payment, by the accounts it is filtered by. The spec's rent: 3000 + 1000, of which Denys owes 1000. */
class PaymentViewTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")

    private fun account(id: Long, name: String, currency: Currency = pln, type: AccountType = AccountType.BANK) =
        Account(id, name, currency, type, null, null, null, AccountStatus.ACTIVE, 0)

    private val parents = account(1, "Parents")
    private val card = account(2, "My card")
    private val denys = account(4, "Denys", type = AccountType.DEBT)

    private fun part(operationId: Long, account: Account, share: Long, vararg debts: Pair<Account, Long>, paid: Long = share): PaymentPart {
        val shares = debts.map { (debt, minor) -> ExpenseShare(debt, Money(minor, pln), Money(minor, debt.currency), ShareRule.exact(Money(minor, pln), Money(share, pln)), null) }
        val split = if (shares.isEmpty()) null else ExpenseSplit(Money(share, pln), Money(share - shares.sumOf { it.share.amountMinor }, pln), ShareRule.Equal, shares)
        return PaymentPart(operationId, account, Money(share, pln), Money(paid, account.currency), ShareRule.Equal, null, split)
    }

    private fun payment(vararg parts: PaymentPart): TransactionItem =
        TransactionItem(parts.last().operationId, OperationType.EXPENSE, 0, "Apartment", null, emptyList(), emptyList(), emptyList(), 0, 0).joinedPayment(10, parts.toList())

    private val rent = payment(part(10, parents, 300_000, denys to 100_000), part(11, card, 100_000))

    private fun pln(minor: Long) = Money(minor, pln)
    private fun ExpenseSplit?.debts() = this?.shares.orEmpty().map { it.account.name to it.share.amountMinor }

    @Test
    fun `the joined item is the whole bill`() {
        assertEquals(10L, rent.id)
        assertEquals(pln(400_000), rent.total)
        assertEquals(parents, rent.payer.account)
        assertEquals(listOf("Parents" to -300_000L, "Denys" to 100_000L, "My card" to -100_000L), rent.entries.map { it.account.name to it.money.amountMinor })
        assertEquals(pln(300_000), rent.split?.mine)
        assertEquals(listOf("Denys" to 100_000L), rent.split.debts())
    }

    @Test
    fun `no choice and every account show the whole bill`() {
        assertSame(rent, rent.shownFor(emptySet()))
        assertSame(rent, rent.shownFor(setOf(1, 2)))
        assertEquals(SplitView.Whole(pln(400_000), pln(300_000), rent.split!!.shares), splitView(rent, emptySet()))
        assertEquals(pln(-300_000), dayAmount(rent, emptySet()))
    }

    @Test
    fun `one account shows its own part`() {
        val shown = rent.shownFor(setOf(2))
        assertEquals(pln(100_000), shown.total)
        assertEquals(listOf(card), shown.payment?.parts?.map { it.account })
        assertEquals(card, shown.payer.account)
        assertNull(splitView(rent, setOf(2)))
        assertEquals(pln(-100_000), dayAmount(rent, setOf(2)))
    }

    @Test
    fun `the main account shows the debts written on it`() {
        assertEquals(SplitView.Whole(pln(300_000), pln(200_000), rent.payment!!.parts[0].split!!.shares), splitView(rent, setOf(1)))
        assertEquals(pln(-200_000), dayAmount(rent, setOf(1)))
    }

    @Test
    fun `a debt shows its share of the whole bill`() {
        val view = splitView(rent, setOf(4)) as SplitView.Shares
        assertEquals(pln(100_000), view.sum)
        assertEquals(pln(400_000), view.paid)
        assertEquals(listOf(parents, card), view.payers)
        assertNull(dayAmount(rent, setOf(4)))
    }

    @Test
    fun `an account and a debt of another one show both`() {
        // Denys's debt is written on Parents: it is no share of what the card paid.
        val view = splitView(rent, setOf(2, 4)) as SplitView.Apart
        assertEquals(listOf(card), view.payers.map { it.account })
        assertEquals(pln(100_000), view.mine)
        assertEquals(listOf("Denys" to 100_000L), view.shares.map { it.account.name to it.share.amountMinor })
        assertTrue(splitView(rent, setOf(1, 4)) is SplitView.Whole)
        assertEquals(pln(-100_000), dayAmount(rent, setOf(2, 4)))
    }

    @Test
    fun `a debt on two parts is one share`() {
        val item = payment(part(10, parents, 300_000, denys to 300_000), part(11, card, 100_000, denys to 50_000))
        assertEquals(listOf("Denys" to 350_000L), item.split.debts())
        assertEquals(pln(50_000), item.split?.mine)
        assertEquals(ShareRule.exact(pln(350_000), pln(400_000)), item.split!!.shares.single().rule)
        assertEquals(pln(350_000), (splitView(item, setOf(4)) as SplitView.Shares).sum)
        assertEquals(listOf("Denys" to 50_000L), item.shownFor(setOf(2)).split.debts())
    }

    @Test
    fun `some of three accounts show their sum`() {
        val cash = account(3, "Cash")
        val item = payment(part(10, parents, 250_000), part(11, card, 100_000), part(12, cash, 50_000))
        val shown = item.shownFor(setOf(2, 3))
        assertEquals(pln(150_000), shown.total)
        assertEquals(pln(400_000), shown.payment?.bill)
        assertEquals(pln(-150_000), dayAmount(item, setOf(2, 3)))
    }

    @Test
    fun `one account in another currency shows what it paid`() {
        val euro = account(5, "Revolut", eur)
        val item = payment(part(10, parents, 300_000), part(11, euro, 100_000, paid = 23_400))
        assertEquals(Money(23_400, eur), item.shownFor(setOf(5)).total)
        assertEquals(Money(-23_400, eur), dayAmount(item, setOf(5)))
        assertEquals(pln(400_000), item.total)
    }

    @Test
    fun `a debt on accounts in two currencies adds up in the bill's one`() {
        val euro = account(5, "Revolut", eur)
        val onEuro = ExpenseShare(denys, Money(12_500, eur), pln(50_000), ShareRule.Equal, null, billShare = pln(50_000))
        val item = payment(
            part(10, parents, 300_000, denys to 300_000),
            part(11, euro, 100_000, paid = 25_000).copy(split = ExpenseSplit(Money(25_000, eur), Money(12_500, eur), ShareRule.Equal, listOf(onEuro))),
        )
        assertEquals(pln(400_000), item.total)
        assertEquals(listOf("Denys" to 350_000L), item.split.debts())
        assertEquals(pln(350_000), item.split!!.shares.single().recorded)
        assertEquals(pln(50_000), item.split.mine)
        // Alone, each account shows its part in its own currency.
        assertEquals(Money(12_500, eur), item.shownFor(setOf(5)).split?.mine)
        assertEquals(Money(-12_500, eur), dayAmount(item, setOf(5)))
        assertEquals(listOf(Money(12_500, eur)), item.shownFor(setOf(5)).split?.shares?.map { it.share })
        assertEquals(pln(350_000), (splitView(item, setOf(4)) as SplitView.Shares).sum)
        // The euro account and the debt: his whole share, which only the bill's currency can hold.
        val apart = splitView(item, setOf(4, 5)) as SplitView.Apart
        assertEquals(Money(12_500, eur), apart.mine)
        assertEquals(pln(350_000), apart.shares.single().share)
    }

    @Test
    fun `an ordinary expense is shown as it is`() {
        val coffee = TransactionItem(1, OperationType.EXPENSE, 0, null, null, emptyList(), emptyList(), listOf(TransactionEntryView(card, pln(-1_500))), 0, 0)
        assertSame(coffee, coffee.shownFor(setOf(2)))
        assertEquals(pln(1_500), coffee.total)
        assertEquals(pln(-1_500), dayAmount(coffee, emptySet()))
    }
}
