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
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionDraft
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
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
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** The form opened from a payment notification (#122), with the real view model. */
@OptIn(ExperimentalCoroutinesApi::class)
class SuggestedPaymentFormTest {
    private val pln = CurrencyRegistry.get("PLN")
    private val accounts = listOf(1L, 2L).map { Account(it, "a$it", pln, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0) }
    private val paidAt = LocalDateTime.of(2026, 12, 20, 18, 3).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val writes = mutableListOf<TransactionDraft>()
    private val done = mutableListOf<Triple<String, Long, Long?>>()
    private var prefill: PaymentPrefill? = PaymentPrefill(TransactionKind.EXPENSE, "45.20", accountId = 2, categoryId = 7, note = "Biedronka", occurredAt = paidAt)

    private val forms = object : PaymentForms {
        override suspend fun prefill(suggestionId: String) = prefill
        override suspend fun onSaved(suggestionId: String, accountId: Long, categoryId: Long?) {
            done += Triple(suggestionId, accountId, categoryId)
        }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun form(scope: CoroutineScope, suggestionId: String? = "s"): TransactionEditViewModel {
        val accountRepository = mockk<AccountRepository> {
            every { observeAll() } returns flowOf(accounts.map { AccountWithBalance(it, Balance.Value(Money(0, pln))) })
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
            EditorArgs(EditorMode.EXPENSE, null, null, null, suggestionId),
            transactions, accountRepository, mockk<RecurringRepository>(),
            mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }, tags,
            mockk<SettingsRepository> { every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(pln, true)) },
            mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) },
            mockk<RateRepository> { every { observeTable() } returns flowOf(RateTable.EMPTY) },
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
