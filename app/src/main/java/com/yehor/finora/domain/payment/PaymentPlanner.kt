package com.yehor.finora.domain.payment

import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.ShareWrite
import com.yehor.finora.domain.split.SplitWrite
import com.yehor.finora.domain.split.toWrite
import com.yehor.finora.domain.split.withDebtsOn

/** One expense of a payment, as a save writes it: [shareMinor] is in the bill's currency, [paidMinor] in the account's. */
data class PartWrite(
    val accountId: Long,
    val shareMinor: Long,
    val paidMinor: Long,
    val rule: ShareRule,
    val rate: Recorded.AtRate?,
    /** The debts the app put on this part. */
    val split: SplitWrite?,
)

/** The part with its debts moved to the accounts that [resolve] gives. */
fun PartWrite.withDebtsOn(resolve: (Long) -> Long): PartWrite = copy(split = split?.withDebtsOn(resolve))

/** What a payment writes, or what stops it. */
sealed interface PaymentPlan {
    /** The main account first. One part is an ordinary expense. */
    data class Ready(val parts: List<PartWrite>) : PaymentPlan

    /** The debts are more than the accounts in the bill's currency pay. */
    data object DebtsDontFit : PaymentPlan

    /** Nothing is taken from the main account, and no other one has its currency to stand in for it. */
    data object MainPaysNothing : PaymentPlan
}

/**
 * The one place that decides which account pays what. Debts are taken from the whole bill; they are written on the main
 * account, and only what doesn't fit there on the next one, so that spending by account adds up to the bill.
 */
object PaymentPlanner {

    /** [paid] and [debts] are the bill divided among accounts and among people, without an excess or a missing amount. */
    fun plan(mainId: Long, paid: ResolvedSplit, debts: ResolvedSplit?, currencyOf: (Long) -> Currency): PaymentPlan {
        val main = PartWrite(mainId, paid.mine.amountMinor, paid.mine.amountMinor, paid.myRule ?: ShareRule.Equal, null, null)
        val others = paid.sharing.map { PartWrite(it.accountId, it.share.amountMinor, requireNotNull(it.recorded).amountMinor, it.rule, it.rate, null) }
        val parts = (listOf(main) + others).filter { it.shareMinor > 0 }
        val inBillCurrency = parts.map { it.accountId }.filter { currencyOf(it) == paid.total.currency }
        val first = inBillCurrency.firstOrNull() ?: return PaymentPlan.MainPaysNothing
        val ordered = parts.sortedByDescending { it.accountId == first }
        return distribute(ordered, inBillCurrency.toSet(), debts?.toWrite())?.let(PaymentPlan::Ready) ?: PaymentPlan.DebtsDontFit
    }

    /** Puts the shares of the whole bill on [parts], filling them in order; null when they don't fit on those in [inBillCurrency]. */
    private fun distribute(parts: List<PartWrite>, inBillCurrency: Set<Long>, split: SplitWrite?): List<PartWrite>? {
        if (split == null) return parts
        val room = parts.map { if (it.accountId in inBillCurrency) it.shareMinor else 0 }.toLongArray()
        val shares = parts.map { mutableListOf<ShareWrite>() }
        split.shares.forEach { share ->
            var left = share.shareMinor
            var leftRecorded = share.recordedMinor
            for (i in parts.indices) {
                val piece = minOf(left, room[i])
                if (piece == 0L) continue
                // Rounded down, but never to nothing; the last piece gets what is left, so the pieces add up to what the
                // debt gets. Without a unit for each of them this account is left out.
                val recorded = if (piece == left) {
                    leftRecorded
                } else {
                    (share.recordedMinor.toBigInteger() * piece.toBigInteger() / share.shareMinor.toBigInteger()).toLong().coerceIn(1, maxOf(1, leftRecorded - 1))
                }
                if (piece < left && leftRecorded <= recorded) continue
                shares[i] += share.copy(shareMinor = piece, recordedMinor = recorded)
                room[i] -= piece
                left -= piece
                leftRecorded -= recorded
            }
            if (left > 0) return null
        }
        return parts.mapIndexed { i, part ->
            if (shares[i].isEmpty()) part
            else part.copy(split = SplitWrite(part.shareMinor - shares[i].sumOf { it.shareMinor }, split.myRule, shares[i]))
        }
    }
}
