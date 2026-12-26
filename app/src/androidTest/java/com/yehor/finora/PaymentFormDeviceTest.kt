package com.yehor.finora

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.db.InvariantChecker
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.payment.PaymentDraft
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.TransactionEditUiState
import com.yehor.finora.ui.operations.TransactionEditViewModel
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The form over a real database: a payment is entered, reopened by any of its parts, changed and deleted. */
class PaymentFormDeviceTest {
    private val fixture = PaymentFixture()
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tags = TagRepository(fixture.db, uiScope)
    private val forms = mutableListOf<ViewModel>()

    @Before
    fun setUp() = runBlocking { fixture.setUp(); Unit }

    @After
    fun tearDown() {
        // A form keeps reading the database for a while after its last reader left; both must stop before it closes.
        forms.forEach { it.viewModelScope.cancelAndJoinBlocking() }
        uiScope.cancelAndJoinBlocking()
        val problems = InvariantChecker.check(fixture.db.openHelper.readableDatabase)
        fixture.close()
        assertEquals(emptyList<String>(), problems)
    }

    private suspend fun form(edit: Long? = null): TransactionEditViewModel = withContext(Dispatchers.Main) {
        with(fixture.base) {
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

    private suspend fun PaymentFixture.balances() = listOf(balance(parents), balance(card), balance(denys))

    private suspend fun PaymentFixture.enter() {
        form().save({
            onPaymentChange(PaymentDraft(parents, SplitDraft(ShareRule.Equal, listOf(SplitPerson(card, ShareRule.Fraction(4))))))
            onSplitChange(owes(100_000))
            onAmountChange("4000")
            onCategoryChange(rent)
            onDescriptionChange("Apartment")
        }) { it.resolvedPayment != null && it.resolvedSplit != null }
    }

    @Test
    fun theWholeLifeOfAPayment() = runBlocking {
        with(fixture) {
            enter()
            assertEquals(listOf(950_000L, 540_000L, 100_000L), balances())

            // From the card's own page: its part opens the whole bill.
            val parts = partsOf(requireNotNull(transactions.observeLastRepeatable().first()).operationId).map { it.operationId }
            form(parts.last()).save({ onAmountChange("4400") }) { it.resolvedPayment?.total?.amountMinor == 440_000L }
            assertEquals(listOf(1_250_000L - 330_000, 640_000L - 110_000, 100_000L), balances())

            val form = form(parts.first())
            assertEquals(listOf("Parents", "My card", "Denys"), form.state.value.deleteBalanceChanges.map { it.account.name })
            withContext(Dispatchers.Main) { form.onConfirmDelete() }
            form.until { it.saved }
            assertEquals(listOf(1_250_000L, 640_000L, 0L), balances())
        }
    }

    @Test
    fun onlyTheNoteOfASavedPayment() = runBlocking {
        with(fixture) {
            enter()
            accounts.setArchived(card, true)
            val id = requireNotNull(transactions.observeLastRepeatable().first()).operationId
            val before = balances()
            form(id).save({ onDescriptionChange("Flat") }) { it.description == "Flat" }
            assertEquals(before, balances())
            assertEquals("Flat", base.item(id).description)
            assertEquals(2, base.item(id).payment?.parts?.size)
        }
    }

    @Test
    fun someoneNewOwesAPartOfBothAccounts() = runBlocking {
        with(fixture) {
            form().save({
                onPaymentChange(PaymentDraft(parents, SplitDraft(ShareRule.Equal, listOf(SplitPerson(card, ShareRule.Fraction(4))))))
                onSplitChange(SplitDraft(ShareRule.Equal, listOf(SplitPerson(-77, exact(350_000)))), listOf(NewDebt(-77, "Igor", SplitFixture.PLN, 0)))
                onAmountChange("4000")
                onCategoryChange(rent)
            }) { it.paymentPlan != null && it.resolvedSplit?.people?.size == 1 }
            assertEquals(350_000L, balance(accounts.getAccounts().single { it.name == "Igor" }.id))
        }
    }

    @Test
    fun backToOneAccount() = runBlocking {
        with(fixture) {
            enter()
            val id = requireNotNull(transactions.observeLastRepeatable().first()).operationId
            form(id).save({ onPaymentChange(PaymentDraft(parents, SplitDraft(ShareRule.Equal, emptyList()))) }) { it.payment == null }
            assertEquals(listOf(850_000L, 640_000L, 100_000L), balances())
            assertNull(base.item(transactions.observeLastRepeatable().first()!!.operationId).payment)
        }
    }
}
