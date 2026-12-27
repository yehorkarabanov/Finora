package com.yehor.finora.ui.operations

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.data.repo.TransferRepository
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.settings.ResolvedDisplayCurrency
import com.yehor.finora.domain.tag.Tag
import com.yehor.finora.domain.tag.TagUsage
import com.yehor.finora.domain.tag.TagWithUsage
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.events.noEvents
import com.yehor.finora.ui.navigation.EditorArgs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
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
import org.junit.Before
import org.junit.Test

/** The tag chips in the forms are ranked by usage for the picked account, re-ranked in memory on a change. */
@OptIn(ExperimentalCoroutinesApi::class)
class TagSuggestionsWiringTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val usd = CurrencyRegistry.get("USD")
    private val account = Account(1, "Main", usd, AccountType.BANK, null, null, null, AccountStatus.ACTIVE, 0)
    private val other = account.copy(id = 2, name = "Other")

    private val tags = mockk<TagRepository> {
        every { observeAllWithUsage() } returns flowOf(
            listOf(
                TagWithUsage(Tag(1, "alpha", null, 0), 0),
                TagWithUsage(Tag(2, "zulu", null, 0), 1),
            ),
        )
        every { observeUsage() } returns flowOf(listOf(TagUsage(2, null, 1, 100)))
    }
    private val accounts = mockk<AccountRepository> {
        every { observeAll() } returns flowOf(emptyList())
        coEvery { getAccounts() } returns listOf(account, other)
    }
    private val categories = mockk<CategoryRepository> { every { observeAll() } returns flowOf(emptyList()) }
    private val settings = mockk<SettingsRepository> {
        every { displayCurrency } returns flowOf(ResolvedDisplayCurrency(usd, true))
    }

    private val picker = mockk<AccountPickerSource> { every { observe() } returns flowOf(AccountPickerData()) }

    private fun TransactionEditViewModel.names() = state.value.allTags.map { it.name }

    private fun TransferEditViewModel.names() = state.value.allTags.map { it.name }

    private fun expenseVm(scope: CoroutineScope): TransactionEditViewModel {
        val transactions = mockk<TransactionRepository> {
            coEvery { recentCategoryIds(any()) } returns emptyList()
            coEvery { defaultAccountId() } returns 1L
        }
        return TransactionEditViewModel(
            EditorArgs(EditorMode.EXPENSE, null, null, null),
            transactions, accounts, mockk<RecurringRepository>(), categories, tags, settings, picker,
            mockk<com.yehor.finora.data.repo.RateRepository> { every { observeTable() } returns flowOf(com.yehor.finora.domain.rate.RateTable.EMPTY) },
            noEvents(),
        ).also { it.state.onEach { }.launchIn(scope + Dispatchers.Unconfined) }
    }

    @Test fun expenseFormRanksTagsForSelectedAccount() = runTest {
        val vm = expenseVm(backgroundScope)
        assertEquals(listOf("zulu", "alpha"), vm.names())
    }

    @Test fun changingAccountReRanksWithoutRequery() = runTest {
        val vm = expenseVm(backgroundScope)
        vm.onAccountChange(2)
        assertEquals(listOf("alpha", "zulu"), vm.names())
        vm.onAccountChange(1)
        assertEquals(listOf("zulu", "alpha"), vm.names())
        verify(exactly = 1) { tags.observeUsage() }
    }

    @Test fun transferFormRanksBySourceAccount() = runTest {
        val transfers = mockk<TransferRepository> { coEvery { recentCategoryIds(any()) } returns emptyList() }
        val transferVm = TransferEditViewModel(
            EditorArgs(EditorMode.TRANSFER, null, null, null), transfers, accounts, categories, tags, settings, picker, noEvents(),
        )
        transferVm.state.onEach { }.launchIn(backgroundScope + Dispatchers.Unconfined)

        transferVm.onSourceChange(1)
        assertEquals(listOf("zulu", "alpha"), transferVm.names())
        transferVm.onSourceChange(2)
        assertEquals(listOf("alpha", "zulu"), transferVm.names())
    }
}
