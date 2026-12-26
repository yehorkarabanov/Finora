package com.yehor.finora.ui.common

import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.accounts.shortAmount

/** "180": the amount without empty decimals, for a line that names several. */
internal fun shortNumber(money: Money): String = shortAmount(money.amountMinor, money.currency, signed = false)

/** "180 zł". */
internal fun shortWithSymbol(money: Money): String = shortNumber(money) + " " + money.currency.symbol
