package com.yehor.finora.ui.operations

import androidx.compose.runtime.mutableStateOf
import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CurrencyChangeNotConfirmedException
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
import com.yehor.finora.domain.operation.ReassignmentDialogInfo
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionDraftError
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.operation.joinedPayment
import com.yehor.finora.domain.payment.PartWrite
import com.yehor.finora.domain.payment.PaymentDraft
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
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

/** A payment from several accounts in the expense form, with the real view model over a tiny in-memory store. */
@OptIn(ExperimentalCoroutinesApi::class)
class PaymentFormTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val rates = MutableStateFlow(RateTable(mapOf(CurrencyPair(pln, eur) to RateQuote(BigDecimal("0.25"), LocalDate.of(2026, 12, 23), 0))))

    private fun account(id: Long, name: String, type: AccountType, currency: Currency = pln, status: AccountStatus = AccountStatus.ACTIVE) =
        Account(id, name, currency, type, null, null, null, status, 0)

    private val parents = account(1, "Parents", AccountType.BANK)
    private val card = account(2, "My card", AccountType.BANK)
    private val cash = account(3, "Cash", AccountType.CASH)
    private val euro = account(4, "Revolut", AccountType.BANK, eur)
    private val denys = account(5, "Denys", AccountType.DEBT)
    private val stored = MutableStateFlow(listOf(parents, card, cash, euro, denys))

    private var saved: TransactionItem? = null
    private var asksForCurrency = false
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
            coEvery { update(any(), capture(writes), any(), any()) } coAnswers {
                if (asksForCurrency && !arg<Boolean>(3)) throw CurrencyChangeNotConfirmedException("PLN", "EUR")
            }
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
    private fun TransactionEditViewModel.parts() = now.resolvedPayment!!.let { s -> listOf(s.mine.amountMinor) + s.people.map { it.share.amountMinor } }

    private val quarter = SplitPerson(2, ShareRule.Fraction(4))

    @Test
    fun `only a new payment is counted from the balances`() = runTest {
        assertEquals(stored.value.map { it.id }.toSet(), form(backgroundScope).now.payableBalances.keys)
        saved = rent()
        assertEquals(emptyMap<Long, Money>(), form(backgroundScope, edit = true).now.payableBalances)
    }

    private fun TransactionEditViewModel.pay(vararg others: SplitPerson, main: Long = 1, me: ShareRule? = ShareRule.Equal) =
        onPaymentChange(PaymentDraft(main, SplitDraft(me, others.toList())))

    /** The rent of [amount] from Parents and [others]; [owed] of it is Denys's. */
    private fun TransactionEditViewModel.fill(amount: String = "4000", vararg others: SplitPerson = arrayOf(quarter), owed: String? = null) {
        onAmountChange(amount)
        onCategoryChange(7)
        pay(*others)
        if (owed != null) onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(5, exact(owed)))))
    }

    private fun exact(text: String, minor: Long = 400_000, currency: Currency = pln) = ShareRule.exact(text, Money(minor, currency))

    /** `account paid | my share, debt=share` */
    private fun TransactionDraft.lines() = parts.map { part ->
        "${part.accountId} ${part.paidMinor}" + part.split?.let { split -> " | ${split.myShareMinor}" + split.shares.joinToString("") { ", ${it.accountId}=${it.shareMinor}" } }.orEmpty()
    }

    /** The saved rent: 3000 from [main] and 1000 from [other], Denys owes 1000. */
    private fun rent(main: Account = parents, other: Account = card): TransactionItem {
        val debt = ExpenseShare(denys, Money(100_000, pln), Money(100_000, pln), exact("1000", 300_000), null)
        val split = ExpenseSplit(Money(300_000, pln), Money(200_000, pln), ShareRule.Equal, listOf(debt))
        return TransactionItem(7, OperationType.EXPENSE, 0, "Apartment", null, emptyList(), emptyList(), emptyList(), 0, 0).joinedPayment(
            7,
            listOf(
                PaymentPart(7, main, Money(300_000, pln), Money(300_000, pln), ShareRule.Equal, null, split),
                PaymentPart(8, other, Money(100_000, pln), Money(100_000, pln), ShareRule.Fraction(4), null, null),
            ),
        )
    }

    @Test fun theRentIsSavedAsTwoParts() = runTest {
        val vm = form(backgroundScope)
        vm.fill()
        assertEquals(listOf(300_000L, 100_000L), vm.parts())
        assertTrue(vm.now.hasUnsavedChanges)
        vm.save()
        assertEquals(listOf("1 300000", "2 100000"), writes.single().lines())
        assertEquals(400_000L to 1L, writes.single().let { it.amountMinor to it.accountId })
        assertNull(writes.single().split)
    }

    @Test fun aDebtIsWrittenOnTheMainAccount() = runTest {
        val vm = form(backgroundScope)
        vm.fill(owed = "1000")
        vm.save()
        assertEquals(listOf("1 300000 | 200000, 5=100000", "2 100000"), writes.single().lines())
    }

    @Test fun someoneNewGetsADebtOnEveryPart() = runTest {
        val vm = form(backgroundScope)
        val igor = NewDebt(-9, "Igor", pln, 0)
        vm.fill()
        vm.onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(-9, exact("3500")))), listOf(igor))
        // Choosing other accounts doesn't forget them.
        vm.pay(quarter, SplitPerson(3, ShareRule.Fraction(4)))
        assertEquals(listOf(igor), vm.now.newDebts)
        vm.save()
        assertEquals(listOf(igor), created)
        assertEquals(listOf("1 200000 | 0, 100=200000", "2 100000 | 0, 100=100000", "3 100000 | 50000, 100=50000"), writes.single().lines())
    }

    @Test fun anotherAmountMovesTheParts() = runTest {
        val vm = form(backgroundScope)
        vm.fill()
        vm.onAmountChange("4400")
        assertEquals(listOf(330_000L, 110_000L), vm.parts())
        assertFalse(vm.now.billNeedsLook)
        vm.fill("4000", SplitPerson(2, exact("1000")))
        vm.onAmountChange("4400")
        assertEquals(listOf(340_000L, 100_000L), vm.parts())
        assertTrue(vm.now.resolvedPayment!!.people.single().shareStale)
        assertTrue("the row has to be seen before saving", vm.now.billNeedsLook)
        assertTrue(vm.now.canSave)
    }

    @Test fun partsAboveTheAmountBlockSaving() = runTest {
        val vm = form(backgroundScope)
        vm.fill("4000", SplitPerson(2, exact("1000")))
        vm.onAmountChange("900")
        assertEquals(setOf(TransactionDraftError.PAYMENT_TOO_MUCH), vm.now.errors)
        assertFalse(vm.now.canSave)
        assertTrue(vm.now.billNeedsLook)
    }

    @Test fun debtsMayTakeAnAccountInAnotherCurrency() = runTest {
        val vm = form(backgroundScope)
        vm.fill("4000", SplitPerson(4, ShareRule.Fraction(4)), owed = "3000")
        assertTrue(vm.now.canSave)
        vm.fill("4000", SplitPerson(4, ShareRule.Fraction(4)), owed = "3500")
        assertEquals(emptySet<TransactionDraftError>(), vm.now.errors)
        assertFalse(vm.now.billNeedsLook)
        vm.save()
        assertEquals(listOf("1 300000 | 0, 5=300000", "4 25000 | 12500, 5=12500"), writes.single().lines())
    }

    @Test fun anAmountTooSmallToDivideBlocksSaving() = runTest {
        val vm = form(backgroundScope)
        vm.fill("4000", SplitPerson(4, ShareRule.Fraction(4), Recorded.Typed(Money(1, eur), Money(100_000, pln))), owed = "3500")
        assertEquals(setOf(TransactionDraftError.DEBTS_DONT_FIT), vm.now.errors)
        assertTrue(vm.now.billNeedsLook)
    }

    @Test fun aMainAccountThatPaysNothing() = runTest {
        val vm = form(backgroundScope)
        vm.fill("4000", SplitPerson(4, exact("4000")))
        assertEquals(setOf(TransactionDraftError.MAIN_PAYS_NOTHING), vm.now.errors)
        // An account with the same currency simply pays alone.
        vm.fill("4000", SplitPerson(2, exact("4000")))
        assertTrue(vm.now.canSave)
        vm.save()
        assertEquals(Triple(2L, 400_000L, 0), writes.single().let { Triple(it.accountId, it.amountMinor, it.parts.size) })
    }

    @Test fun withoutARateTheAmountIsNeeded() = runTest {
        rates.value = RateTable.EMPTY
        val vm = form(backgroundScope)
        vm.fill("4000", SplitPerson(4, ShareRule.Fraction(4)))
        assertEquals(setOf(TransactionDraftError.PAYMENT_AMOUNT_MISSING), vm.now.errors)
        vm.fill("4000", SplitPerson(4, ShareRule.Fraction(4), Recorded.Typed(Money(23_400, eur), Money(100_000, pln))))
        assertTrue(vm.now.canSave)
        vm.save()
        assertEquals(listOf("1 300000", "4 23400"), writes.single().lines())
    }

    /** What the form asks after [change] to a saved payment and a save. */
    private fun TransactionEditViewModel.changedTo(change: TransactionEditViewModel.() -> Unit): ReassignmentDialogInfo {
        change()
        save()
        return now.reassignmentInfo!!
    }

    @Test fun aConvertedAmountIsNotCalledTheSameNumber() = runTest {
        saved = rent()
        asksForCurrency = true
        // The sheet converted 4000 zł at 0.25: everyone gets back what the parts took, and the euro account pays it all.
        val info = form(backgroundScope, edit = true).changedTo {
            onSplitChange(null)
            onPaymentChange(PaymentDraft(4, SplitDraft(ShareRule.Equal, emptyList()), Money(100_000, eur)))
        }
        assertFalse(info.sameNumber)
        assertEquals(Money(400_000, pln) to Money(100_000, eur), info.before to info.after)
        assertEquals(
            listOf("Parents" to 300_000L, "My card" to 100_000L, "Denys" to -100_000L, "Revolut" to -100_000L),
            info.balanceChanges.map { it.account.name to it.money.amountMinor },
        )
    }

    @Test fun theSameNumberInAnotherCurrencyIsNoConversion() = runTest {
        saved = rent()
        asksForCurrency = true
        val info = form(backgroundScope, edit = true).changedTo {
            onSplitChange(null)
            onAccountChange(4)
        }
        assertTrue(info.sameNumber)
        assertEquals(Money(-400_000, eur), info.balanceChanges.last().money)
    }

    @Test fun accountsAndDebtsAreIndependent() = runTest {
        val vm = form(backgroundScope)
        vm.fill(owed = "1000")
        val split = vm.now.split
        vm.pay(SplitPerson(3, ShareRule.Fraction(2)))
        assertEquals(split, vm.now.split)
        assertEquals(300_000L, vm.now.resolvedSplit!!.mine.amountMinor)
        val payment = vm.now.payment
        vm.onSplitChange(null)
        assertEquals(payment, vm.now.payment)
        assertEquals(listOf(200_000L, 200_000L), vm.parts())
    }

    @Test fun oneAccountIsNeverAPayerAndADebtor() = runTest {
        // Denys was a debt when the expense was saved, and is a wallet now.
        val wallet = denys.copy(type = AccountType.CASH)
        saved = rent()
        stored.value = listOf(parents, card, cash, wallet)
        val vm = form(backgroundScope, edit = true)
        assertEquals(listOf(5L), vm.now.splitPeople.map { it.account.id })
        assertEquals(listOf(2L, 3L), vm.now.paymentAccounts.map { it.account.id })
        vm.onSplitChange(null)
        assertEquals(listOf(2L, 3L, 5L), vm.now.paymentAccounts.map { it.account.id })
        vm.pay(SplitPerson(5))
        assertEquals(emptyList<Long>(), vm.now.splitPeople.map { it.account.id })
    }

    @Test fun onlyMoneyAccountsCanPay() = runTest {
        stored.value = listOf(parents, card, cash.copy(status = AccountStatus.ARCHIVED), denys)
        val vm = form(backgroundScope)
        assertEquals(1L to listOf(2L), vm.now.paymentMain?.id to vm.now.paymentAccounts.map { it.account.id })
        // Nothing can be paid from a debt and an account together, so the sheet starts with an account.
        vm.onAccountChange(5)
        assertEquals(1L to listOf(2L), vm.now.paymentMain?.id to vm.now.paymentAccounts.map { it.account.id })
    }

    @Test fun oneAccountInAnotherCurrencyPaysWhatTheSheetShowed() = runTest {
        val vm = form(backgroundScope)
        vm.fill()
        vm.onPaymentChange(PaymentDraft(4, SplitDraft(ShareRule.Equal, emptyList()), amount = Money(93_650, eur)))
        assertEquals("936.50" to 4L, vm.now.amountText to vm.now.selectedAccountId)
        assertNull(vm.now.payment)
    }

    @Test fun theSheetReadsTheAmountInItsOwnCurrency() = runTest {
        val jpy = CurrencyRegistry.get("JPY")
        stored.value = listOf(parents, card, denys.copy(currency = jpy))
        val vm = form(backgroundScope)
        vm.onAccountChange(5)
        vm.onAmountChange("4000")
        assertEquals(Money(4_000, jpy), vm.now.total)
        assertEquals(Money(400_000, pln), vm.now.paymentTotal)
        vm.onAmountChange("")
        assertNull(vm.now.paymentTotal)
    }

    @Test fun withoutAnAmountThePillOpensThePicker() = runTest {
        fun closed() = mutableStateOf(false)
        fun pickers() = ExpenseIncomePickerState(closed(), closed(), closed(), closed(), closed(), closed())
        val vm = form(backgroundScope)
        vm.fill()
        pickers().let { it.openAccounts(vm.now); assertEquals(false to true, it.account to it.payment) }
        vm.onAmountChange("")
        pickers().let { it.openAccounts(vm.now); assertEquals(true to false, it.account to it.payment) }
    }

    @Test fun anotherMainAccountInAnotherCurrency() = runTest {
        val vm = form(backgroundScope)
        vm.fill("4000", SplitPerson(4, ShareRule.Fraction(4)), SplitPerson(2, exact("1000")))
        vm.pay(SplitPerson(2, exact("1000")), main = 4, me = ShareRule.Fraction(4))
        assertEquals(4L, vm.now.selectedAccountId)
        assertEquals(eur, vm.now.currency)
        val card = vm.now.resolvedPayment!!.people.single()
        assertEquals("the typed number stays", Money(100_000, eur), card.share)
        assertTrue(card.shareStale)
        assertEquals("no rate from euros", setOf(TransactionDraftError.PAYMENT_AMOUNT_MISSING), vm.now.errors)
    }

    @Test fun incomeKeepsTheMainAccountAndExpenseBringsTheOthersBack() = runTest {
        val vm = form(backgroundScope)
        vm.fill()
        vm.onKindChange(TransactionKind.INCOME)
        assertNull(vm.now.resolvedPayment)
        vm.onCategoryChange(8)
        vm.save()
        assertEquals(1L to emptyList<PartWrite>(), writes.single().let { it.accountId to it.parts })
        vm.onKindChange(TransactionKind.EXPENSE)
        assertEquals(listOf(300_000L, 100_000L), vm.parts())
        vm.onKindChange(TransactionKind.INCOME)
        vm.onAccountChange(3)
        vm.onKindChange(TransactionKind.EXPENSE)
        assertNull("another account was chosen alone", vm.now.payment)
    }

    @Test fun aSavedPaymentIsOpenedWhole() = runTest {
        saved = rent()
        val vm = form(backgroundScope, edit = true)
        assertEquals("4000.00", vm.now.amountText)
        assertEquals(listOf(300_000L, 100_000L), vm.parts())
        assertEquals(300_000L, vm.now.resolvedSplit!!.mine.amountMinor)
        assertFalse(vm.now.hasUnsavedChanges)
        assertEquals(
            listOf("Parents" to 300_000L, "My card" to 100_000L, "Denys" to -100_000L),
            vm.now.deleteBalanceChanges.map { it.account.name to it.money.amountMinor },
        )
        vm.pay()
        assertTrue(vm.now.hasUnsavedChanges)
        assertNull(vm.now.payment)
        vm.onCategoryChange(7)
        vm.save()
        assertEquals(1L to 0, writes.single().let { it.accountId to it.parts.size })
        assertEquals(300_000L, writes.single().split!!.myShareMinor)
    }

    @Test fun aSavedPaymentKeepsAnArchivedAccount() = runTest {
        val gone = card.copy(status = AccountStatus.ARCHIVED)
        saved = rent(other = gone)
        stored.value = listOf(parents, gone, cash, denys)
        val vm = form(backgroundScope, edit = true)
        assertEquals(listOf(300_000L, 100_000L), vm.parts())
        vm.pay(main = 2)
        assertEquals("it may even pay alone", gone, vm.now.selectedAccount)
    }

    @Test fun aCopyLeavesArchivedAccountsOut() = runTest {
        saved = rent(other = card.copy(status = AccountStatus.ARCHIVED))
        val vm = form(backgroundScope, duplicate = true)
        assertEquals(1L to null, vm.now.selectedAccountId to vm.now.payment)
        assertEquals("4000.00", vm.now.amountText)
        saved = rent(main = parents.copy(status = AccountStatus.ARCHIVED))
        assertEquals(2L, form(backgroundScope, duplicate = true).now.selectedAccountId)
        saved = rent()
        assertEquals(listOf(300_000L, 100_000L), form(backgroundScope, duplicate = true).parts())
    }

    @Test fun addAnotherKeepsOnlyTheMainAccount() = runTest {
        val vm = form(backgroundScope)
        vm.fill()
        vm.save(createAnother = true)
        assertEquals(1L to null, vm.now.selectedAccountId to vm.now.payment)
        assertFalse(vm.now.hasUnsavedChanges)
    }

    @Test fun oneMinorUnitIsAnOrdinaryExpense() = runTest {
        val vm = form(backgroundScope)
        vm.fill("0.01", SplitPerson(2), SplitPerson(3))
        assertTrue(vm.now.canSave)
        vm.save()
        assertEquals(Triple(1L, 1L, 0), writes.single().let { Triple(it.accountId, it.amountMinor, it.parts.size) })
    }

    @Test fun theOtherTabsAccountPaysAlone() = runTest {
        val vm = form(backgroundScope)
        vm.fill()
        vm.prefill("", 3, null, null, "", rebase = false)
        assertEquals(3L to null, vm.now.selectedAccountId to vm.now.payment)
        vm.fill()
        vm.prefill("", null, null, null, "", rebase = false)
        assertEquals(listOf(300_000L, 100_000L), vm.parts())
    }
}
