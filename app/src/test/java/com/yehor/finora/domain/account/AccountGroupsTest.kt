package com.yehor.finora.domain.account

import com.yehor.finora.domain.account.AccountGroup.ACCOUNTS
import com.yehor.finora.domain.account.AccountGroup.DEBTS
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountGroupsTest {
    private val pln = CurrencyRegistry.get("PLN")

    private fun account(id: Long, type: AccountType) =
        Account(id, "a$id", pln, type, null, null, null, AccountStatus.ACTIVE, 0)

    private fun settled(type: AccountType, balance: Balance, hasEntries: Boolean) =
        AccountWithBalance(account(1, type), balance, hasEntries).settled

    private fun value(minor: Long) = Balance.Value(Money(minor, pln))

    @Test
    fun aDebtIsSettledOnlyAtZeroWithAtLeastOneEntry() {
        assertTrue(settled(AccountType.DEBT, value(0), hasEntries = true))
        assertFalse("just created by hand", settled(AccountType.DEBT, value(0), hasEntries = false))
        assertFalse(settled(AccountType.DEBT, value(1), hasEntries = true))
        assertFalse(settled(AccountType.DEBT, value(-1), hasEntries = true))
        assertFalse(settled(AccountType.DEBT, Balance.Overflow, hasEntries = true))
        assertFalse("only debts settle", settled(AccountType.BANK, value(0), hasEntries = true))
    }

    private val bank = account(1, AccountType.BANK)
    private val denys = account(2, AccountType.DEBT)
    private val cash = account(3, AccountType.CASH)
    private val anna = account(4, AccountType.DEBT)

    @Test
    fun sectionsFollowTheGroupOrderAndKeepTheItemOrder() {
        val layout = AccountLayout(listOf(DEBTS, ACCOUNTS), settledIds = setOf(4))
        val sections = layout.sections(listOf(bank, denys, cash, anna)) { it }
        assertEquals(
            listOf(
                AccountSection(DEBTS, open = listOf(denys), settled = listOf(anna)),
                AccountSection(ACCOUNTS, open = listOf(bank, cash), settled = emptyList()),
            ),
            sections,
        )
        assertTrue(sections.titled())
    }

    @Test
    fun withoutDebtsThereIsOneUntitledSection() {
        val sections = AccountLayout().sections(listOf(bank, cash)) { it }
        assertEquals(listOf(AccountSection(ACCOUNTS, listOf(bank, cash), emptyList())), sections)
        assertFalse(sections.titled())
        assertEquals(emptyList<AccountSection<Account>>(), AccountLayout().sections(emptyList<Account>()) { it })
    }

    @Test
    fun aGroupOfOnlySettledDebtsStays() {
        val sections = AccountLayout(settledIds = setOf(2, 4)).sections(listOf(denys, bank, anna)) { it }
        assertEquals(listOf(ACCOUNTS, DEBTS), sections.map { it.group })
        assertEquals(emptyList<Account>(), sections.last().open)
        assertEquals(listOf(denys, anna), sections.last().settled)
    }

    @Test
    fun groupOrderIsStoredByName() {
        assertEquals("DEBTS,ACCOUNTS", AccountGroup.store(listOf(DEBTS, ACCOUNTS)))
        assertEquals(listOf(DEBTS, ACCOUNTS), AccountGroup.orderOf("DEBTS,ACCOUNTS"))
    }

    @Test
    fun brokenGroupOrderStillHasEveryGroupOnce() {
        listOf(null, "", "X", "X,Y").forEach { assertEquals("$it", listOf(ACCOUNTS, DEBTS), AccountGroup.orderOf(it)) }
        assertEquals(listOf(DEBTS, ACCOUNTS), AccountGroup.orderOf("DEBTS"))
        assertEquals(listOf(DEBTS, ACCOUNTS), AccountGroup.orderOf("DEBTS,X,DEBTS,ACCOUNTS"))
    }

    @Test
    fun aHiddenAccountStaysBesideItsNeighbors() {
        val full = listOf(1L, 9L, 2L, 3L)
        val visible = listOf(1L, 2L, 3L)
        assertEquals(listOf(9L, 2L, 3L, 1L), moveAmongVisible(full, visible, 0, 2))
        assertEquals(listOf(3L, 1L, 9L, 2L), moveAmongVisible(full, visible, 2, 0))
        assertEquals(listOf(1L, 9L, 3L, 2L), moveAmongVisible(full, visible, 1, 2))
        assertEquals(full, moveAmongVisible(full, visible, 1, 1))
    }

    @Test
    fun aMoveInOneGroupLeavesTheOtherAlone() {
        assertEquals(listOf(1L, 2L, 51L, 50L), moveAmongVisible(listOf(1, 50, 2, 51), listOf(50, 51), 0, 1))
    }

    @Test
    fun aMoveOutsideTheListChangesNothing() {
        assertEquals(listOf(1L, 2L), moveAmongVisible(listOf(1, 2), listOf(1, 2), 0, 5))
        assertEquals(listOf(1L, 2L), moveAmongVisible(listOf(1, 2), listOf(1, 2), -1, 0))
    }
}
