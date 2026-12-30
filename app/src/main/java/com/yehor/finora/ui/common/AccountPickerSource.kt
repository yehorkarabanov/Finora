package com.yehor.finora.ui.common

import com.yehor.finora.data.repo.AccountRepository
import com.yehor.finora.data.repo.SettingsRepository
import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.di.DefaultDispatcher
import com.yehor.finora.domain.account.AccountLayout
import com.yehor.finora.domain.account.AccountUsage
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.RecentCurrencies
import com.yehor.finora.domain.search.NameMatcher
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** What an account picker needs besides the accounts: groups, order of people, currencies and name search. */
class AccountPickerData(
    val layout: AccountLayout = AccountLayout(),
    /** Use of each debt, by account id. */
    val usage: Map<Long, AccountUsage> = emptyMap(),
    /** For the currency of a new person. */
    val recentCurrencies: List<Currency> = emptyList(),
    val names: NameMatcher = NameMatcher(),
    /** Of every account, by its id; empty until it is known. */
    val balances: Map<Long, Balance> = emptyMap(),
) {
    fun with(layout: AccountLayout) = AccountPickerData(layout, usage, recentCurrencies, names, balances)
}

/**
 * Loads [AccountPickerData] for a form while it is open, off the main thread, so the picker opens ready. It starts with
 * an empty value: the form does not wait for it.
 */
class AccountPickerSource @Inject constructor(
    private val accounts: AccountRepository,
    private val settings: SettingsRepository,
    private val icu: IcuNameMatcher,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    fun observe(): Flow<AccountPickerData> = combine(
        accounts.observeLayout(),
        accounts.observeDebtUsage(),
        accounts.observeCurrencyUsage(),
        names(),
        accounts.observeAll().map { list -> list.associate { it.account.id to it.balance } }.distinctUntilChanged(),
    ) { layout, usage, currencies, names, balances ->
        AccountPickerData(layout, usage, RecentCurrencies.ordered(currencies, settings.regionCurrencyCode()), names, balances)
    }
        .onStart { emit(AccountPickerData()) }
        .flowOn(dispatcher)

    /** Search in one alphabet at once, across alphabets when the rules are loaded; the names are converted here. */
    private fun names(): Flow<NameMatcher> = combine(
        accounts.observeAll().map { list -> list.map { it.account.name } }.distinctUntilChanged(),
        flow {
            emit(NameMatcher())
            emit(icu.get())
        },
    ) { names, matcher -> matcher.apply { prepare(names) } }
}
