package com.yehor.finora

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehor.finora.data.repo.EventRepository
import com.yehor.finora.data.repo.RecurringRepository
import com.yehor.finora.data.repo.TagRepository
import com.yehor.finora.data.repo.TransferRepository
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import com.yehor.finora.ui.common.AccountPickerSource
import com.yehor.finora.ui.navigation.EditorArgs
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.TransactionCreateScreen
import com.yehor.finora.ui.operations.TransactionEditScreen
import com.yehor.finora.ui.operations.TransactionEditViewModel
import com.yehor.finora.ui.operations.TransferEditViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** The editor on the screen, over a real database with the December of [SplitFixture]. */
class EditorFixture {
    val base = SplitFixture()
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val models = mutableListOf<ViewModel>()

    lateinit var form: TransactionEditViewModel
        private set
    lateinit var transfer: TransferEditViewModel
        private set

    /** How often the editor said that it saved, and that it wants to be closed. */
    var saves = 0
        private set
    var closes = 0
        private set

    fun open(edit: Long? = null, amount: String? = null, category: Boolean = true, suggestion: String? = null) = runBlocking {
        with(base) {
            if (main == 0L) december()
            withContext(Dispatchers.Main) {
                val args = EditorArgs(EditorMode.EXPENSE, edit, null, main.takeIf { edit == null }, suggestionId = suggestion)
                val tags = TagRepository(db, uiScope)
                val source = AccountPickerSource(accounts, settings, IcuNameMatcher(Dispatchers.Default), Dispatchers.Default)
                val events = EventRepository(db, operations, accounts, categories, uiScope)
                val recurring = RecurringRepository(db, operations, accounts, categories, tags)
                form = TransactionEditViewModel(args, transactions, accounts, recurring, categories, tags, settings, source, rates, events)
                transfer = TransferEditViewModel(args, TransferRepository(db, operations, accounts, categories), accounts, categories, tags, settings, source, events)
                models += listOf(form, transfer)
                form.state.launchIn(uiScope)
                transfer.state.launchIn(uiScope)
            }
            withTimeout(5_000) { form.state.first { it.baseline != null && it.accounts.isNotEmpty() && it.categories.isNotEmpty() } }
            withContext(Dispatchers.Main) {
                if (amount != null) form.onAmountChange(amount)
                if (category && edit == null) form.onCategoryChange(restaurants)
            }
            withTimeout(5_000) { form.state.first { amount == null || it.amountText == amount } }
        }
        Unit
    }

    @Composable
    fun New(style: StyleId = StyleId.NOTHING, filledIn: Boolean = false) = PreviewTheme(dark = false, style) {
        TransactionCreateScreen({ closes++ }, viewModel = form, transferViewModel = transfer, onSaved = { saves++ }, filledIn = filledIn)
    }

    @Composable
    fun Existing(style: StyleId = StyleId.NOTHING) = PreviewTheme(dark = false, style) {
        TransactionEditScreen({ closes++ }, onDuplicate = { _, _ -> }, viewModel = form, transferViewModel = transfer)
    }

    fun close() {
        models.forEach { it.viewModelScope.cancelAndJoinBlocking() }
        uiScope.cancelAndJoinBlocking()
        base.close()
    }
}
