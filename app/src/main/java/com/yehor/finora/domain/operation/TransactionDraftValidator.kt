package com.yehor.finora.domain.operation

import com.yehor.finora.domain.money.AmountParseResult
import com.yehor.finora.domain.money.AmountParser
import com.yehor.finora.domain.money.Currency

enum class TransactionDraftError {
    AMOUNT_EMPTY,
    AMOUNT_INVALID,
    AMOUNT_TOO_PRECISE,
    AMOUNT_OUT_OF_RANGE,
    AMOUNT_NOT_POSITIVE,
    ACCOUNT_MISSING,
    CATEGORY_MISSING,
    DESCRIPTION_TOO_LONG,
    DATE_IN_FUTURE,

    /** The shares are more than the amount. */
    SPLIT_TOO_MUCH,

    /** There is no rate for a debt in another currency, so its amount has to be typed. */
    SPLIT_AMOUNT_MISSING,

    /** The accounts would pay more than the amount. */
    PAYMENT_TOO_MUCH,

    /** There is no rate for an account in another currency, so what it pays has to be typed. */
    PAYMENT_AMOUNT_MISSING,

    /** The debts are more than the accounts in the expense's currency pay. */
    DEBTS_DONT_FIT,

    /** Nothing is taken from the main account, though the expense is in its currency only. */
    MAIN_PAYS_NOTHING,

    /** What a debt paid for is not my purchase, so it can't be one of an event. */
    EVENT_FROM_DEBT,
}

object TransactionDraftValidator {
    const val DESCRIPTION_MAX = 500

    fun validate(
        amountText: String,
        accountId: Long?,
        categoryId: Long?,
        occurredAt: Long,
        description: String?,
        currency: Currency,
        now: Long = System.currentTimeMillis(),
        isEdit: Boolean = false,
        hadCategoryBefore: Boolean = true,
        /** Nothing, or 0, is an amount as well: it is only a part of what is written down. */
        mayBeZero: Boolean = false,
    ): Set<TransactionDraftError> {
        val errors = mutableSetOf<TransactionDraftError>()

        when (val parse = AmountParser.parse(amountText, currency)) {
            is AmountParseResult.Empty -> if (!mayBeZero) errors += TransactionDraftError.AMOUNT_EMPTY
            is AmountParseResult.InvalidFormat -> errors += TransactionDraftError.AMOUNT_INVALID
            is AmountParseResult.TooPrecise -> errors += TransactionDraftError.AMOUNT_TOO_PRECISE
            is AmountParseResult.OutOfRange -> errors += TransactionDraftError.AMOUNT_OUT_OF_RANGE
            is AmountParseResult.Value -> {
                if (parse.minor < 0 || (parse.minor == 0L && !mayBeZero)) {
                    errors += TransactionDraftError.AMOUNT_NOT_POSITIVE
                }
            }
        }

        if (accountId == null) {
            errors += TransactionDraftError.ACCOUNT_MISSING
        }

        if (categoryId == null) {
            if (!isEdit || hadCategoryBefore) {
                errors += TransactionDraftError.CATEGORY_MISSING
            }
        }

        if ((description?.trim()?.length ?: 0) > DESCRIPTION_MAX) {
            errors += TransactionDraftError.DESCRIPTION_TOO_LONG
        }

        if (occurredAt > now) {
            errors += TransactionDraftError.DATE_IN_FUTURE
        }

        return errors
    }
}
