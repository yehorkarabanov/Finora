package com.yehor.finora.ui.operations

import com.yehor.finora.data.capture.PaymentForms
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
import com.yehor.finora.domain.capture.PaymentPrefill
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.events.noEvents
import com.yehor.finora.ui.navigation.EditorArgs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.time.LocalDateTime
import java.time.ZoneId

/** The form opened from a payment notification (#122), with the real view model. */
@OptIn(ExperimentalCoroutinesApi::class)
class SuggestedPaymentFormTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val eur = CurrencyRegistry.get("EUR")
    private val accounts = listOf(1L to pln, 2L to pln, 3L to eur)
        .map { (id, currency) -> Account(id, "a$id", currency, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0) }
    private val paidAt = LocalDateTime.of(2026, 12, 20, 18, 3).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val writes = mutableListOf<TransactionDraft>()
    private val done = mutableListOf<Triple<String, Long, Long?>>()
    private val skipped = mutableListOf<String>()
    private var prefill: PaymentPrefill? = PaymentPrefill(TransactionKind.EXPENSE, "45.20", accountId = 2, categoryId = 7, note = "Biedronka", occurredAt = paidAt)

    private val forms = object : PaymentForms {
        override suspend fun prefill(suggestionId: String) = prefill
        override suspend fun onSaved(suggestionId: String, operationId: Long, accountId: Long, categoryId: Long?) {
            assertEquals("the operation that was made from it", 9L, operationId)
            done += Triple(suggestionId, accountId, categoryId)
        }

        override suspend fun onSkipped(suggestionId: String) {
            skipped += suggestionId
        }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun form(scope: CoroutineScope, suggestionId: String? = "s"): TransactionEditViewModel {
        val accountRepository = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(accounts.map { AccountWithBalance(it, Balance.Value(Money(0, it.currency))) })
            coEvery { getAccounts() } returns accounts
            coEvery { withNewDebts<Any?>(any(), any(), any()) } coAnswers { thirdArg<suspend ((Long) -> Long) -> Any?>().invoke { it } }
        }
        val transactions = mockk<TransactionRepository> {
            coEvery { recentCategoryIds(any()) } returns emptyList()
            coEvery { defaultAccountId() } returns 1L
            coEvery { create(capture(writes), any()) } returns 9L
        }
        val tags = mockk<TagRepository> {
            every { observeAllWithUsage() } returns flowOf(emptyList())
            every { observeUsage() } returns flowOf(emptyList())
        }
        return TransactionEditViewModel(
            EditorArgs(EditorMode.EXPENSE, null, null, null, suggestionId = suggestionId),
            transactions, accountRepository, mockk<RecurringRepository>(),
            mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }, tags,
            mockk<SettingsRepository> { every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(pln, true)) },
            mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) },
            mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) },
            noEvents(),
            forms,
        ).also { it.state.onEach { }.launchIn(scope + Dispatchers.Unconfined) }
    }

    @Test
    fun `everything known is filled in, and one tap saves it`() = runTest {
        val form = form(backgroundScope)
        assertFalse("closing it asks nothing: the payment still waits", form.state.value.hasUnsavedChanges)

        form.save()

        val draft = writes.single()
        assertEquals(TransactionKind.EXPENSE, draft.kind)
        assertEquals(4_520L, draft.amountMinor)
        assertEquals(2L, draft.accountId)
        assertEquals(7L, draft.categoryId)
        assertEquals("Biedronka", draft.description)
        assertEquals(paidAt, draft.occurredAt)
        assertEquals(listOf(Triple("s", 2L, 7L as Long?)), done)
    }

    @Test
    fun `what the user corrected is what is remembered`() = runTest {
        val form = form(backgroundScope)
        form.onAccountChange(1)
        form.onCategoryChange(8)
        form.save()
        assertEquals(listOf(Triple("s", 1L, 8L as Long?)), done)
    }

    @Test
    fun `an entry added after it has nothing to do with the payment`() = runTest {
        val form = form(backgroundScope)
        form.save(createAnother = true)
        form.onAmountChange("5")
        form.onCategoryChange(8)
        form.save()
        assertEquals(2, writes.size)
        assertEquals(1, done.size)
    }

    @Test
    fun `an entry that looks the same is shown, and the payment can be turned down`() = runTest {
        val lunch = RecordedAmount(5, TransactionKind.EXPENSE, setOf(Money(4_520, pln)), paidAt, "Lunch")
        prefill = prefill!!.copy(alreadyRecorded = lunch)
        val form = form(backgroundScope)
        assertEquals(lunch, form.state.value.alreadyRecorded)

        form.onSkipSuggestion()

        assertEquals(listOf("s"), skipped)
        assertEquals("the form closes", true, form.state.value.saved)
        assertEquals("nothing is saved", 0, writes.size)
    }

    @Test
    fun `the next entry is not compared with anything`() = runTest {
        prefill = prefill!!.copy(alreadyRecorded = RecordedAmount(5, TransactionKind.EXPENSE, setOf(Money(4_520, pln)), paidAt, null))
        val form = form(backgroundScope)
        form.save(createAnother = true)
        assertNull(form.state.value.alreadyRecorded)
    }

    @Test
    fun `ten euros are not called ten zloty without a word`() = runTest {
        prefill = PaymentPrefill(TransactionKind.EXPENSE, "10.00", 3, 7, "Lidl", paidAt, paid = Money(1_000, eur), currency = eur)
        val form = form(backgroundScope)
        assertNull(form.state.value.paidInstead)

        form.onAccountChange(1)
        assertEquals(Money(1_000, eur), form.state.value.paidInstead)
        assertTrue("it is seen before the save", form.state.value.billNeedsLook)
        assertTrue("and stops nothing", form.state.value.canSave)

        form.onAmountChange("43.10")
        assertNull("the user has corrected it", form.state.value.paidInstead)
        form.onAmountChange("10.00")
        form.onAccountChange(3)
        assertNull("back to the account it is right for", form.state.value.paidInstead)
    }

    @Test
    fun `a converted amount is wrong for the payment's own currency too`() = runTest {
        prefill = PaymentPrefill(TransactionKind.EXPENSE, "43.10", 1, 7, "Lidl (10.00 EUR)", paidAt, paid = Money(1_000, eur), currency = pln)
        val form = form(backgroundScope)
        form.onAccountChange(2)
        assertNull("another account in zloty", form.state.value.paidInstead)
        form.onAccountChange(3)
        assertEquals(Money(1_000, eur), form.state.value.paidInstead)
        form.save(createAnother = true)
        assertNull("the next entry was not paid by phone", form.state.value.suggested)
    }

    @Test
    fun `without a known account the form's own default stays`() = runTest {
        prefill = prefill!!.copy(accountId = null)
        assertEquals(1L, form(backgroundScope).state.value.selectedAccountId)
    }

    @Test
    fun `a payment that is gone leaves an ordinary empty form`() = runTest {
        prefill = null
        val state = form(backgroundScope).state.value
        assertEquals("", state.amountText)
        assertEquals(1L, state.selectedAccountId)
    }
}
