package com.yehor.finora.ui.operations

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.NewDebtIds
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.ui.common.ColorPalette

/** The person typed as [name] in a form that already shows [accounts]. */
internal fun newPerson(name: String, currency: Currency, accounts: List<Account>): NewDebt {
    val trimmed = name.trim()
    return NewDebt(NewDebtIds.next(), trimmed, currency, ColorPalette.forNewPerson(trimmed, accounts.map { it.color }))
}

/** This list with [others] added, each person once. */
internal fun List<NewDebt>.with(others: List<NewDebt>): List<NewDebt> = (this + others).distinctBy { it.id }
