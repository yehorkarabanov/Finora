package com.yehor.finora.domain.capture

import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind

/** What a notification says about a payment. */
data class ReportedPayment(
    val amount: Money,
    val shop: String,
    /** The card as the app names it, to recognize it next time; null when it does not say. */
    val card: String?,
    val kind: TransactionKind = TransactionKind.EXPENSE,
)

/**
 * An app that reports payments in its notifications.
 *
 * **To add a bank:** write an object like [GoogleWalletSource] with the texts of its notifications in a test, and put it
 * in [PaymentSources.all]. The listener, the list, the notification and the form need no change, and a payment that the
 * bank and Google Wallet both report is suggested once ([isSamePayment]).
 *
 * [PaymentText] and [MoneyReader] have what most apps share. Bank texts often have the balance too: a parser must take
 * the amount next to its own words, not just the first one.
 */
interface PaymentSource {
    /** Stored with every suggestion: never change it. */
    val id: String

    /** Notifications of any other package are dropped before their text is read. */
    val packages: Set<String>

    /** Null when the notification is not about a finished payment. */
    fun parse(title: String, text: String, money: MoneyReader): ReportedPayment?
}

object PaymentSources {
    val all: List<PaymentSource> = listOf(GoogleWalletSource)

    fun of(packageName: String): PaymentSource? = all.firstOrNull { packageName in it.packages }
}
