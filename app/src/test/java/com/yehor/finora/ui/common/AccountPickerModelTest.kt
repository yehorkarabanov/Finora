package com.yehor.finora.ui.common

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountGroup.ACCOUNTS
import com.yehor.finora.domain.account.AccountGroup.DEBTS
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountUsage
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountPickerModelTest {
    private val pln = CurrencyRegistry.get("PLN")

    private fun account(id: Long, name: String, type: AccountType = AccountType.DEBT) =
        PickableAccount(Account(id, name, pln, type, null, null, null, AccountStatus.ACTIVE, 0), false)

    private val card = account(1, "Main card", AccountType.BANK)
    private val cash = account(2, "Cash", AccountType.CASH)
    private val denys = account(3, "Denys")
    private val anna = account(4, "Anna")
    private val vadym = account(5, "Vadym")
    private val max = account(6, "Max")
    private val everyone = listOf(card, denys, cash, anna, vadym, max)

    private fun data(
        order: List<com.yehor.finora.domain.account.AccountGroup> = listOf(ACCOUNTS, DEBTS),
        settled: Set<Long> = emptySet(),
        usage: Map<Long, AccountUsage> = emptyMap(),
    ) = AccountPickerData(AccountLayout(order, settled), usage)

    private fun names(
        data: AccountPickerData,
        selected: Long? = null,
        canAdd: Boolean = true,
        showSettled: Boolean = false,
        accounts: List<PickableAccount> = everyone,
    ) = AccountPickerModel.sections(accounts, data, selected, canAdd, showSettled).map { s -> s.group to s.open.map { it.account.name } }

    @Test
    fun peopleAreOrderedByUseAndMoneyByTheOwner() {
        val usage = mapOf(
            2L to AccountUsage(99, 99, 99), // a money account: its use changes nothing
            3L to AccountUsage(0, 9, 5),
            4L to AccountUsage(2, 2, 1),
            5L to AccountUsage(0, 9, 7),
        )
        assertEquals(
            listOf(ACCOUNTS to listOf("Main card", "Cash"), DEBTS to listOf("Anna", "Vadym", "Denys", "Max")),
            names(data(usage = usage)),
        )
    }

    @Test
    fun peopleNeverUsedKeepTheOwnersOrder() =
        assertEquals(listOf("Denys", "Anna", "Vadym", "Max"), names(data()).last().second)

    @Test
    fun aPersonTypedInTheFormComesFirst() {
        val igor = account(-2, "Igor")
        val usage = mapOf(3L to AccountUsage(5, 5, 5))
        assertEquals(listOf("Igor", "Denys"), names(data(usage = usage), accounts = listOf(denys, igor)).last().second)
    }

    @Test
    fun settledDebtsAreListedOnlyWhenChosenOrAskedFor() {
        val data = data(settled = setOf(4, 6))
        assertEquals(listOf("Denys", "Vadym"), names(data).last().second)
        assertEquals(listOf("Denys", "Vadym", "Max"), names(data, selected = 6).last().second)
        assertEquals(listOf("Denys", "Anna", "Vadym", "Max"), names(data, showSettled = true).last().second)
    }

    @Test
    fun groupsFollowTheAccountsTab() {
        val data = data(order = listOf(DEBTS, ACCOUNTS))
        assertEquals(listOf(DEBTS, ACCOUNTS), names(data).map { it.first })
        assertEquals("Denys", AccountPickerModel.matches(everyone, data, " ").first().account.name)
    }

    @Test
    fun theDebtsGroupIsThereForANewPersonEvenWithoutDebts() {
        val money = listOf(card, cash)
        assertEquals(listOf(ACCOUNTS to listOf("Main card", "Cash"), DEBTS to emptyList<String>()), names(data(), accounts = money))
        assertEquals(listOf(ACCOUNTS), names(data(), canAdd = false, accounts = money).map { it.first })
        assertEquals(
            "a title over nothing",
            listOf(ACCOUNTS),
            names(data(settled = setOf(3)), canAdd = false, accounts = listOf(card, denys)).map { it.first },
        )
        assertEquals(listOf(DEBTS to emptyList<String>()), names(data(), accounts = emptyList()))
    }

    @Test
    fun searchFindsSettledDebtsAndMoneyAlike() {
        fun found(query: String) = AccountPickerModel.matches(everyone, data(settled = setOf(6)), query).map { it.account.name }
        assertEquals(listOf("Max"), found("max"))
        assertEquals(listOf("Main card", "Max"), found("ma"))
        assertEquals(emptyList<String>(), found("igor"))
    }
}
