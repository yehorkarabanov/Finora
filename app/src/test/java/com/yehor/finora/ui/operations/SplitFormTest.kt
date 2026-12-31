package com.yehor.finora.ui.operations

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RateRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.model.OperationType
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionEntryView
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.domain.split.DebtTransfer
import com.yehor.finora.domain.split.ExpenseShare
import com.yehor.finora.domain.split.ExpenseSplit
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.events.noEvents
import com.yehor.finora.ui.navigation.EditorArgs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The split of the expense form, with the real view model over a tiny in-memory store. */
@OptIn(ExperimentalCoroutinesApi::class)
class SplitFormTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val rate = Recorded.AtRate(eur, BigDecimal("4.27"), LocalDate.of(2026, 12, 23))
    private val rates = MutableStateFlow(RateTable(mapOf(CurrencyPair(eur, pln) to RateQuote(rate.rate, rate.date, 0))))

    private fun account(id: Long, name: String, type: AccountType, currency: Currency = pln, status: AccountStatus = AccountStatus.ACTIVE) =
        Account(id, name, currency, type, null, null, null, status, 0)

    private val card = account(1, "Main card", AccountType.BANK)
    private val revolut = account(2, "Revolut", AccountType.BANK, eur)
    private val denys = account(3, "Denys", AccountType.DEBT)
    private val anna = account(4, "Anna", AccountType.DEBT)
    private val max = account(5, "Max", AccountType.DEBT, eur)
    private val stored = MutableStateFlow(listOf(card, revolut, denys, anna, max))

    private var saved: TransactionItem? = null
    private val writes = mutableListOf<TransactionDraft>()
    private val created = mutableListOf<NewDebt>()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun form(scope: CoroutineScope, edit: Boolean = false, duplicate: Boolean = false): TransactionEditViewModel {
        val accounts = mockk<AccountRepository> {
            every { observeAll() } returns MutableStateFlow(stored.value.map { AccountWithBalance(it, Balance.Value(Money(0, it.currency))) })
            coEvery { getAccounts() } answers { stored.value }
            coEvery { withNewDebts<Any?>(any(), any(), any()) } coAnswers {
                val debts = firstArg<List<NewDebt>>()
                created += debts
                // Stored under 100, 101, …
                thirdArg<suspend ((Long) -> Long) -> Any?>().invoke { id -> debts.indexOfFirst { it.id == id }.let { if (it < 0) id else 100L + it } }
            }
        }
        val transactions = mockk<TransactionRepository> {
            coEvery { recentCategoryIds(any()) } returns emptyList()
            coEvery { defaultAccountId() } returns 1L
            every { observeTransaction(any()) } answers { flowOf(saved) }
            coEvery { create(capture(writes), any()) } returns 9L
            coEvery { update(any(), capture(writes), any(), any()) } returns Unit
        }
        val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
        val tags = mockk<TagRepository> {
            every { observeAllWithUsage() } returns flowOf(emptyList())
            every { observeUsage() } returns flowOf(emptyList())
        }
        val settings = mockk<SettingsRepository> { every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(pln, true)) }
        val source = mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) }
        val rateRepository = mockk<RateRepository> { every { observeTable() } returns rates }
        val args = EditorArgs(EditorMode.EXPENSE, if (edit) 7L else null, if (duplicate) 7L else null, null)
        return TransactionEditViewModel(args, transactions, accounts, mockk<RecurringRepository>(), categories, tags, settings, source, rateRepository, noEvents())
            .also { it.state.onEach { }.launchIn(scope + Dispatchers.Unconfined) }
    }

    private val TransactionEditViewModel.now get() = state.value
    private fun TransactionEditViewModel.shares() = now.resolvedSplit!!.let { s -> listOf(s.mine.amountMinor) + s.people.map { it.share.amountMinor } }

    private fun TransactionEditViewModel.fill(amount: String = "180", vararg people: SplitPerson) {
        onAmountChange(amount)
        onCategoryChange(7)
        if (people.isNotEmpty()) onSplitChange(SplitDraft(ShareRule.Equal, people.toList()))
    }

    private fun exact(text: String, minor: Long = 18_000, currency: Currency = pln) = ShareRule.exact(text, Money(minor, currency))

    /** The saved restaurant: 180 from [payer] for me and [people], 60 each. */
    private fun restaurant(payer: Account = card, vararg people: Account = arrayOf(denys, anna), rule: ShareRule = ShareRule.Equal): TransactionItem {
        val shares = people.map { ExpenseShare(it, Money(6_000, pln), Money(6_000, pln), rule, null) }
        val total = 6_000L * (people.size + 1)
        return TransactionItem(
            7, OperationType.EXPENSE, 0, "Restaurant", null, emptyList(), emptyList(),
            shares.map { TransactionEntryView(it.account, it.recorded) } + TransactionEntryView(payer, Money(-total, pln)), 0, 0,
            split = ExpenseSplit(Money(total, pln), Money(6_000, pln), ShareRule.Equal, shares),
        )
    }

    @Test fun rowFollowsTheForm() = runTest {
        val vm = form(backgroundScope)
        assertEquals(SplitRowState.NoAmount, vm.now.splitRow)
        listOf("0", "1.2.3", "").forEach {
            vm.onAmountChange(it)
            assertEquals(it, SplitRowState.NoAmount, vm.now.splitRow)
        }
        vm.fill()
        assertEquals(SplitRowState.Empty, vm.now.splitRow)
        vm.fill("180", SplitPerson(3), SplitPerson(4))
        assertEquals(listOf(6_000L, 6_000L, 6_000L), vm.shares())
        assertTrue(vm.now.splitRow is SplitRowState.Shared)
        vm.onKindChange(TransactionKind.INCOME)
        assertEquals(SplitRowState.Hidden, vm.now.splitRow)
    }

    // ---- Debt transfer: somebody paid for me and for others ----

    private fun part(minor: Long, currency: Currency = pln) = DebtTransfer.part(Money(minor, currency))

    /** Denys (3) paid: [mine] for me, and [added] for others. */
    private fun TransactionEditViewModel.denysPaid(mine: String = "100", vararg added: SplitPerson) {
        onAccountChange(3)
        fill(mine, *added)
    }

    @Test fun theAmountIsMyPart() = runTest {
        val vm = form(backgroundScope)
        vm.denysPaid("100")
        assertEquals(SplitRowState.Transfer(null), vm.now.splitRow)
        assertEquals(Money(10_000, pln), vm.now.total)
        vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(4, part(10_000)))))
        assertEquals(Money(20_000, pln), vm.now.total)
        assertEquals("100", vm.now.amountText)
        assertEquals(listOf(10_000L, 10_000L), vm.shares())
        vm.save()
        val written = writes.single()
        assertEquals(3L to 20_000L, written.accountId to written.amountMinor)
        assertEquals(10_000L, written.split!!.myShareMinor)
        assertEquals(listOf(4L to 10_000L), written.split!!.shares.map { it.accountId to it.recordedMinor })
    }

    @Test fun partsDontDependOnEachOther() = runTest {
        val vm = form(backgroundScope)
        vm.denysPaid("100", SplitPerson(4, part(10_000)))
        vm.onAmountChange("120")
        assertEquals(listOf(12_000L, 10_000L), vm.shares())
        assertEquals(Money(22_000, pln), vm.now.total)
        assertFalse("nothing is out of date", vm.now.splitNeedsLook)
        assertTrue(vm.now.canSave)
    }

    @Test fun myPartMayBeZeroOnceSomebodyIsAdded() = runTest {
        val vm = form(backgroundScope)
        listOf("" to TransactionDraftError.AMOUNT_EMPTY, "0" to TransactionDraftError.AMOUNT_NOT_POSITIVE).forEach { (text, error) ->
            vm.denysPaid(text)
            vm.onSplitChange(null)
            assertEquals(setOf(error), vm.now.errors)
            // Adding a person with nothing changes nothing.
            vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(4, part(0)))))
            assertEquals(setOf(error), vm.now.errors)
            assertEquals(SplitRowState.Transfer(null), vm.now.splitRow)
            vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(4, part(10_000)))))
            assertEquals(listOf(0L, 10_000L), vm.shares())
            assertTrue(vm.now.canSave)
        }
        vm.save()
        assertEquals(10_000L to 0L, writes.single().let { it.amountMinor to it.split!!.myShareMinor })
        vm.onAmountChange("1.2.3")
        assertEquals(setOf(TransactionDraftError.AMOUNT_INVALID), vm.now.errors)
        vm.onAccountChange(1)
        vm.onAmountChange("0")
        assertFalse("an account has to pay something", vm.now.canSave)
    }

    @Test fun theSameRecordWhoeverPays() = runTest {
        val vm = form(backgroundScope)
        vm.fill("200", SplitPerson(4, exact("100", 20_000)))
        vm.onAccountChange(3)
        assertEquals("100.00", vm.now.amountText)
        assertEquals(listOf(10_000L, 10_000L), vm.shares())
        assertEquals(Money(20_000, pln), vm.now.total)
        vm.onAccountChange(1)
        assertEquals("200.00", vm.now.amountText)
        assertEquals(SplitDraft(ShareRule.Equal, listOf(SplitPerson(4, exact("100", 20_000)))), vm.now.split)
        assertFalse(vm.now.splitNeedsLook)
        // Divided equally between three, it is 60 each on a debt as well.
        vm.fill("180", SplitPerson(4), SplitPerson(5))
        vm.onAccountChange(3)
        assertEquals("60.00", vm.now.amountText)
        assertEquals(listOf(6_000L, 6_000L, 6_000L), vm.shares())
    }

    @Test fun nothingOfMineStaysNothing() = runTest {
        val vm = form(backgroundScope)
        vm.onCategoryChange(7)
        vm.onAmountChange("100")
        vm.onSplitChange(SplitDraft(null, listOf(SplitPerson(4))))
        vm.onAccountChange(3)
        assertEquals("", vm.now.amountText)
        assertEquals(listOf(0L, 10_000L), vm.shares())
        vm.onAccountChange(1)
        assertEquals("100.00", vm.now.amountText)
        assertEquals(listOf(0L, 10_000L), vm.shares())
        assertTrue(vm.now.canSave)
    }

    @Test fun whoeverPaysIsNotAdded() = runTest {
        val vm = form(backgroundScope)
        vm.denysPaid("100", SplitPerson(4, part(10_000)))
        assertFalse(vm.now.splitPeople.any { it.account.id == 3L })
        vm.onAccountChange(4)
        assertEquals("100", vm.now.amountText)
        assertEquals(SplitRowState.Transfer(null), vm.now.splitRow)
        assertEquals(Money(10_000, pln), vm.now.total)
        vm.onAccountChange(3)
        assertEquals(Money(20_000, pln), vm.now.total)
        // And from the card, where both of us had a part of the bill Anna paid now.
        vm.onAccountChange(1)
        vm.onAccountChange(4)
        assertEquals(Money(10_000, pln), vm.now.total)
        vm.onAccountChange(1)
        assertEquals("200.00", vm.now.amountText)
    }

    @Test fun aSavedTransferOpensWithMyPart() = runTest {
        saved = restaurant(denys, anna)
        val vm = form(backgroundScope, edit = true)
        assertEquals("60.00", vm.now.amountText)
        assertEquals(Money(12_000, pln), vm.now.total)
        assertEquals(listOf(6_000L, 6_000L), vm.shares())
        assertFalse(vm.now.hasUnsavedChanges)
        vm.onSplitChange(vm.now.split)
        assertFalse(vm.now.hasUnsavedChanges)
        vm.onCategoryChange(7)
        vm.save()
        assertEquals(12_000L to 6_000L, writes.single().let { it.amountMinor to it.split!!.myShareMinor })
    }

    @Test fun aCopyKeepsMyPart() = runTest {
        stored.value = listOf(card, denys, anna.copy(status = AccountStatus.ARCHIVED), max)
        saved = restaurant(denys, stored.value[2])
        val vm = form(backgroundScope, duplicate = true)
        assertEquals("60.00", vm.now.amountText)
        assertEquals(SplitRowState.Transfer(null), vm.now.splitRow)
        assertEquals(Money(6_000, pln), vm.now.total)
    }

    @Test fun aNewPersonOnTop() = runTest {
        val vm = form(backgroundScope)
        val igor = NewDebt(-9, "Igor", pln, 0)
        vm.onNewDebt("Vadym", pln)
        val vadym = vm.now.selectedAccountId!!
        vm.fill("100")
        vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(-9, part(10_000)))), listOf(igor))
        assertEquals(Money(20_000, pln), vm.now.total)
        vm.save()
        assertEquals(setOf(vadym, -9L), created.map { it.id }.toSet())
        assertEquals(20_000L, writes.single().amountMinor)
    }

    @Test fun anAddedDebtInAnotherCurrency() = runTest {
        rates.value = RateTable.EMPTY
        val vm = form(backgroundScope)
        vm.denysPaid("100", SplitPerson(5, part(10_000)))
        assertEquals(setOf(TransactionDraftError.SPLIT_AMOUNT_MISSING), vm.now.errors)
        vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(5, part(10_000), Recorded.Typed(Money(2_300, eur), Money(10_000, pln))))))
        assertTrue(vm.now.canSave)
        assertEquals(Money(2_300, eur), vm.now.resolvedSplit!!.people.single().recorded)
    }

    @Test fun tooMuchTogether() = runTest {
        val vm = form(backgroundScope)
        vm.denysPaid("100", SplitPerson(4, part(Long.MAX_VALUE)))
        assertTrue(TransactionDraftError.AMOUNT_OUT_OF_RANGE in vm.now.errors)
        assertFalse(vm.now.canSave)
    }

    @Test fun anIncomeOnADebtIsNoTransfer() = runTest {
        val vm = form(backgroundScope)
        vm.fill("180", SplitPerson(4))
        vm.onKindChange(TransactionKind.INCOME)
        vm.onAccountChange(3)
        assertEquals("180", vm.now.amountText)
        assertEquals(SplitRowState.Hidden, vm.now.splitRow)
        vm.onKindChange(TransactionKind.EXPENSE)
        assertEquals(SplitRowState.Transfer(null), vm.now.splitRow)
        assertEquals(Money(18_000, pln), vm.now.total)
    }

    @Test fun aSavedSplitStaysWhenItsPayerBecameADebt() = runTest {
        val payer = card.copy(type = AccountType.DEBT)
        stored.value = listOf(payer, denys.copy(type = AccountType.BANK), anna.copy(status = AccountStatus.ARCHIVED), max)
        saved = restaurant(payer, stored.value[1], stored.value[2])
        val vm = form(backgroundScope, edit = true)
        assertEquals(listOf(6_000L, 6_000L, 6_000L), vm.shares())
        assertEquals(emptySet<TransactionDraftError>(), vm.now.errors - TransactionDraftError.CATEGORY_MISSING)
        // The archived and the changed one are offered as before, but only in the split.
        assertEquals(setOf(3L, 4L, 5L), vm.now.splitPeople.map { it.account.id }.toSet())
        assertFalse(vm.now.accounts.any { it.account.id == 4L })
        // As with any debt: the amount is mine, the others are on top.
        assertEquals("60.00", vm.now.amountText)
        assertEquals(Money(18_000, pln), vm.now.total)
        assertTrue(vm.now.splitRow is SplitRowState.Transfer)
    }

    @Test fun aNewTotal() = runTest {
        val vm = form(backgroundScope)
        vm.fill("180", SplitPerson(3, exact("80")), SplitPerson(4))
        vm.onAmountChange("210")
        assertEquals(listOf(6_500L, 8_000L, 6_500L), vm.shares())
        assertTrue(vm.now.resolvedSplit!!.people.first().shareStale)
        assertTrue(vm.now.canSave)
        assertTrue("the row has to be seen before saving", vm.now.splitNeedsLook)
        vm.onAmountChange("70")
        assertTrue(vm.now.splitNeedsLook)
        assertEquals(setOf(TransactionDraftError.SPLIT_TOO_MUCH), vm.now.errors)
        vm.onAmountChange("180")
        assertTrue(vm.now.canSave)
        assertFalse(vm.now.resolvedSplit!!.people.first().shareStale)
        assertFalse(vm.now.splitNeedsLook)
        vm.fill("180", SplitPerson(3, ShareRule.Fraction(2)), SplitPerson(4))
        vm.onAmountChange("210")
        assertFalse("everything follows the total", vm.now.splitNeedsLook)
    }

    @Test fun anotherPayingCurrency() = runTest {
        val vm = form(backgroundScope)
        vm.fill("180", SplitPerson(3, exact("80")), SplitPerson(5, recorded = Recorded.Typed(Money(1_100, eur), Money(5_000, pln))))
        val before = vm.now.resolvedSplit
        vm.onAccountChange(2)
        val inEuro = vm.now.resolvedSplit!!
        assertEquals(listOf(5_000L, 8_000L, 5_000L), vm.shares())
        assertEquals(listOf(true, false), inEuro.people.map { it.shareStale })
        assertEquals(Money(34_160, pln), inEuro.people[0].recorded)
        assertEquals("a euro debt needs no conversion", Money(5_000, eur), inEuro.people[1].recorded)
        rates.value = RateTable.EMPTY
        assertEquals(setOf(TransactionDraftError.SPLIT_AMOUNT_MISSING), vm.now.errors)
        vm.onAccountChange(1)
        assertEquals(before, vm.now.resolvedSplit)
    }

    @Test fun thePayerLeavesTheSplitWhilePaying() = runTest {
        saved = restaurant()
        stored.value = listOf(card, denys.copy(type = AccountType.CASH), anna)
        val vm = form(backgroundScope, edit = true)
        vm.onAccountChange(3)
        assertEquals(listOf(4L), vm.now.resolvedSplit!!.people.map { it.accountId })
        assertEquals(listOf(9_000L, 9_000L), vm.shares())
        vm.onAccountChange(1)
        assertEquals(listOf(6_000L, 6_000L, 6_000L), vm.shares())
    }

    @Test fun anIncomeIsSavedWithoutTheSplit() = runTest {
        val vm = form(backgroundScope)
        val igor = NewDebt(-9, "Igor", pln, 0)
        vm.fill()
        vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(-9))), listOf(igor))
        vm.onKindChange(TransactionKind.INCOME)
        vm.onKindChange(TransactionKind.EXPENSE)
        assertEquals(listOf(9_000L, 9_000L), vm.shares())
        vm.onKindChange(TransactionKind.INCOME)
        vm.onCategoryChange(8)
        vm.save()
        assertNull(writes.single().split)
        assertEquals(emptyList<NewDebt>(), created)
    }

    @Test fun newPeopleAreCreatedWithTheirShares() = runTest {
        val vm = form(backgroundScope)
        val igor = NewDebt(-9, "Igor", pln, 0)
        val oleh = NewDebt(-10, "Oleh", pln, 0)
        vm.fill()
        vm.onSplitChange(SplitDraft(null, listOf(SplitPerson(-9), SplitPerson(3), SplitPerson(-10, exact("0")))), listOf(igor, oleh))
        assertTrue(vm.now.hasUnsavedChanges)
        // Another paying account doesn't forget them.
        vm.onAccountChange(2)
        vm.onAccountChange(1)
        assertEquals(listOf(igor, oleh), vm.now.newDebts)
        vm.save()
        assertEquals("nothing is due from Oleh", listOf(igor), created)
        assertEquals(listOf(100L to 9_000L, 3L to 9_000L), writes.single().split!!.shares.map { it.accountId to it.shareMinor })
        assertEquals(0L, writes.single().split!!.myShareMinor)
    }

    @Test fun anUntickedPersonIsForgotten() = runTest {
        val vm = form(backgroundScope)
        vm.fill()
        vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(-9))), listOf(NewDebt(-9, "Igor", pln, 0)))
        vm.onSplitChange(null)
        assertEquals(emptyList<NewDebt>(), vm.now.newDebts)
        assertEquals(SplitRowState.Empty, vm.now.splitRow)
    }

    @Test fun aSplitCountsAsAChangeAndAnUntouchedOneDoesNot() = runTest {
        saved = restaurant()
        val vm = form(backgroundScope, edit = true)
        assertFalse(vm.now.hasUnsavedChanges)
        vm.onSplitChange(vm.now.split)
        assertFalse(vm.now.hasUnsavedChanges)
        vm.onSplitChange(null)
        assertTrue(vm.now.hasUnsavedChanges)
    }

    @Test fun theNextEntryIsNotShared() = runTest {
        val vm = form(backgroundScope)
        vm.fill("180", SplitPerson(3))
        vm.save(createAnother = true)
        assertNull(vm.now.split)
        assertEquals("", vm.now.amountText)
        assertFalse(vm.now.hasUnsavedChanges)
    }

    @Test fun aCopyKeepsTheRules() = runTest {
        stored.value = listOf(card, denys, anna.copy(status = AccountStatus.ARCHIVED))
        saved = restaurant(card, denys, stored.value[2], rule = ShareRule.Fraction(3))
        val vm = form(backgroundScope, duplicate = true)
        assertEquals(SplitDraft(ShareRule.Equal, listOf(SplitPerson(3, ShareRule.Fraction(3)))), vm.now.split)
        assertEquals(listOf(12_000L, 6_000L), vm.shares())
        assertEquals("180.00", vm.now.amountText)
        assertEquals(1L, vm.now.selectedAccountId)
    }

    @Test fun aNewNoteSavesTheSameAmounts() = runTest {
        val shares = listOf(
            ExpenseShare(denys, Money(2_000, eur), Money(8_200, pln), ShareRule.Equal, Recorded.AtRate(eur, BigDecimal("4.1"), LocalDate.of(2026, 11, 1))),
            ExpenseShare(max, Money(1_000, eur), Money(1_000, eur), ShareRule.Equal, null),
        )
        saved = restaurant().copy(
            entries = shares.map { TransactionEntryView(it.account, it.recorded) } + TransactionEntryView(revolut, Money(-6_000, eur)),
            split = ExpenseSplit(Money(6_000, eur), Money(3_000, eur), ShareRule.Equal, shares),
        )
        val vm = form(backgroundScope, edit = true)
        vm.onDescriptionChange("note")
        vm.onCategoryChange(7)
        vm.save()
        val split = writes.single().split!!
        assertEquals(3_000L, split.myShareMinor)
        assertEquals(listOf(2_000L to 8_200L, 1_000L to 1_000L), split.shares.map { it.shareMinor to it.recordedMinor })
        assertEquals(shares.first().rate, split.shares.first().rate)
    }

    @Test fun deleteNamesEveryBalance() = runTest {
        saved = restaurant()
        val vm = form(backgroundScope, edit = true)
        assertEquals(
            listOf("Main card" to 18_000L, "Denys" to -6_000L, "Anna" to -6_000L),
            vm.now.deleteBalanceChanges.map { it.account.name to it.money.amountMinor },
        )
        assertEquals("180.00", vm.now.amountText)
        assertEquals(1L, vm.now.selectedAccountId)
    }
}
