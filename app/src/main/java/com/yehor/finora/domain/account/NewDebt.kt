package com.yehor.finora.domain.account

import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import java.util.concurrent.atomic.AtomicLong

/** Icon key of a debt created from a typed name. */
const val DEBT_ICON = "person"

/**
 * A person typed in a transaction form. They exist only in the form until it is saved; then the debt is created
 * together with the operation. [id] is negative (see [NewDebtIds]), so it stands in for an account id in the form.
 */
data class NewDebt(val id: Long, val name: String, val currency: Currency, val color: Long) {
    /** The account the form shows meanwhile. */
    fun toAccount(): Account = Account(
        id = id,
        name = name,
        currency = currency,
        type = AccountType.DEBT,
        icon = DEBT_ICON,
        color = color,
        description = null,
        status = AccountStatus.ACTIVE,
        createdAt = 0,
    )
}

/** True for the stand-in of a [NewDebt]; stored ids start at 1. */
val Account.isUnsaved: Boolean get() = id < 0

object NewDebtIds {
    private val last = AtomicLong(-1)

    /** -2, -3, …: unique in the process, so two forms never mix up their people. -1 means "no account" elsewhere. */
    fun next(): Long = last.decrementAndGet()
}

/** Only the people the form still refers to by one of [ids]. */
fun List<NewDebt>.keepOnly(vararg ids: Long?): List<NewDebt> = filter { it.id in ids }
