package com.yehor.finora

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.SplitFixture.Companion.EUR
import com.yehor.finora.SplitFixture.Companion.PLN
import com.yehor.finora.SplitFixture.Companion.pln
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.TransactionEditUiState
import com.yehor.finora.ui.operations.TransactionEditViewModel
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The form over a real database: what is typed is what every account gets. */
class SplitFormDeviceTest {
    private val fixture = SplitFixture()
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tags = TagRepository(fixture.db, uiScope)

    /** A form keeps reading the database for a while after its last reader left; both must stop before it closes. */
    private val forms = mutableListOf<ViewModel>()

    @Before
    fun setUp() = runBlocking { fixture.december(); Unit }

    @After
    fun tearDown() {
        forms.forEach { it.viewModelScope.cancelAndJoinBlocking() }
        uiScope.cancelAndJoinBlocking()
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private suspend fun form(edit: Long? = null): TransactionEditViewModel = withContext(Dispatchers.Main) {
        with(fixture) {
            val source = AccountPickerSource(accounts, settings, IcuNameMatcher(Dispatchers.Default), Dispatchers.Default)
            val recurring = RecurringRepository(db, operations, accounts, categories, tags)
            val events = EventRepository(db, operations, accounts, categories, uiScope)
            TransactionEditViewModel(EditorArgs(EditorMode.EXPENSE, edit, null, null), transactions, accounts, recurring, categories, tags, settings, source, rates, events)
                .also {
                    forms += it
                    it.state.launchIn(uiScope)
                }
        }
    }.also { it.until { s -> s.baseline != null && s.accounts.isNotEmpty() } }

    private suspend fun TransactionEditViewModel.until(done: (TransactionEditUiState) -> Boolean) = withTimeout(5_000) { state.first(done) }

    private suspend fun TransactionEditViewModel.save(edit: TransactionEditViewModel.() -> Unit, ready: (TransactionEditUiState) -> Boolean) {
        withContext(Dispatchers.Main) { edit() }
        until { it.canSave && ready(it) }
        withContext(Dispatchers.Main) { save() }
        until { it.saved }
    }

    @Test
    fun aBillWithANewPerson() = runBlocking {
        with(fixture) {
            form().save({
                onAmountChange("180")
                onCategoryChange(restaurants)
                onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys), SplitPerson(-77))), listOf(NewDebt(-77, "Igor", PLN, 0)))
            }) { it.resolvedSplit?.people?.size == 2 }
            val igor = accounts.getAccounts().single { it.name == "Igor" }
            assertEquals("DEBT", igor.type.name)
            assertEquals(listOf(262_500L, 9_500L, 6_000L), listOf(balance(main), balance(denys), balance(igor.id)))
        }
    }

    @Test
    fun aNewTotalOfASavedBill() = runBlocking {
        with(fixture) {
            form(restaurant).save({
                onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys, ShareRule.exact("80", pln(18_000))), SplitPerson(anna))))
                onAmountChange("210")
            }) { it.resolvedSplit?.total?.amountMinor == 21_000L }
            assertEquals(listOf(277_500L, 5_500L, 6_500L), listOf(balance(main), balance(denys), balance(anna)))
            assertEquals(pln(6_500), item(restaurant).split?.mine)
        }
    }

    @Test
    fun aConvertedShareKeepsItsRate() = runBlocking {
        with(fixture) {
            rate("EUR", "PLN", "4.27")
            val revolut = account("Revolut", currency = "EUR", type = "BANK")
            val before = balance(denys)
            form().save({
                onAccountChange(revolut)
                onAmountChange("40")
                onCategoryChange(restaurants)
                onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(denys))))
            }) { it.resolvedSplit?.people?.singleOrNull()?.recorded == pln(8_540) }
            assertEquals(before + 8_540, balance(denys))
            val id = requireNotNull(transactions.observeLastRepeatable().first()).operationId

            rate("EUR", "PLN", "4.5", LocalDate.of(2027, 1, 2).toString())
            assertEquals(before + 8_540, balance(denys))
            form(id).save({ onDescriptionChange("note") }) { it.description == "note" }
            assertEquals(before + 8_540, balance(denys))
            form(id).save({ onAmountChange("50") }) { it.resolvedSplit?.total == Money(5_000, EUR) }
            assertEquals(before + 10_675, balance(denys))
        }
    }
}
