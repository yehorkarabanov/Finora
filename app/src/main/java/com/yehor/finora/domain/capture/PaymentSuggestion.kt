package com.yehor.finora.domain.capture

import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import kotlin.math.abs

/** A payment that waits for the user to add it or not. */
data class PaymentSuggestion(
    val id: String,
    /** [PaymentSource.id]. */
    val sourceId: String,
    val amount: Money,
    val shop: String,
    val card: String?,
    val kind: TransactionKind,
    val paidAt: Long,
)

private const val OTHER_SOURCE_WINDOW_MS = 15 * 60_000L
private const val REPEAT_WINDOW_MS = 60_000L

/**
 * Whether two notifications are about one payment: the bank and the wallet reporting the same amount within a quarter of
 * an hour (they name shops differently, so names are not compared), or one app repeating itself. The same amount from
 * one app some minutes later is a second purchase.
 */
fun isSamePayment(a: PaymentSuggestion, b: PaymentSuggestion): Boolean {
    if (a.amount != b.amount || a.kind != b.kind) return false
    val apart = abs(a.paidAt - b.paidAt)
    return if (a.sourceId == b.sourceId) {
        a.shop == b.shop && a.card == b.card && apart <= REPEAT_WINDOW_MS
    } else {
        apart <= OTHER_SOURCE_WINDOW_MS
    }
}

/** The fields of a new transaction, filled in from a payment. */
data class PaymentPrefill(
    val kind: TransactionKind,
    /** Empty when the account has another currency and there is no rate: nothing is guessed. */
    val amountText: String,
    val accountId: Long?,
    val categoryId: Long?,
    val note: String,
    val occurredAt: Long,
    /** An entry that looks like this very payment. */
    val alreadyRecorded: RecordedAmount? = null,
    /** What was paid, as the notification said. */
    val paid: Money? = null,
    /** What [amountText] is in: the account's currency, or that of [paid] while no account is known. */
    val currency: Currency? = null,
)

/**
 * The account is the one this card was used with last time, else the last used or first one in the payment's currency,
 * else the last used. An amount in another currency than the account's goes through [convert] and stays in the note.
 */
fun prefillFor(
    payment: PaymentSuggestion,
    accounts: List<Account>,
    rememberedAccountId: Long?,
    rememberedCategoryId: Long?,
    lastUsedAccountId: Long?,
    convert: (Money, Currency) -> Money?,
): PaymentPrefill {
    val active = accounts.filter { it.status == AccountStatus.ACTIVE }
    val own = active.filter { it.type != AccountType.DEBT }
    val sameCurrency = own.filter { it.currency == payment.amount.currency }
    val account = active.firstOrNull { it.id == rememberedAccountId }
        ?: sameCurrency.firstOrNull { it.id == lastUsedAccountId }
        ?: sameCurrency.firstOrNull()
        ?: own.firstOrNull { it.id == lastUsedAccountId }
        ?: own.singleOrNull()
    val foreign = account != null && account.currency != payment.amount.currency
    val amount = if (foreign) convert(payment.amount, account.currency) else payment.amount
    return PaymentPrefill(
        kind = payment.kind,
        amountText = amount?.toPlainString().orEmpty(),
        accountId = account?.id,
        categoryId = rememberedCategoryId,
        note = if (foreign) "${payment.shop} (${payment.amount.toPlainString()} ${payment.amount.currency.code})" else payment.shop,
        occurredAt = payment.paidAt,
        paid = payment.amount,
        currency = account?.currency ?: payment.amount.currency,
    )
}
