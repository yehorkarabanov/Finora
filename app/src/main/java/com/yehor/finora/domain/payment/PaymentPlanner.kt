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
    /** The debts the app put on this part, in the account's currency. */
    val split: SplitWrite?,
)

/** The part with its debts moved to the accounts that [resolve] gives. */
fun PartWrite.withDebtsOn(resolve: (Long) -> Long): PartWrite = copy(split = split?.withDebtsOn(resolve))

/** What a payment writes, or what stops it. */
sealed interface PaymentPlan {
    /** The main account first. One part is an ordinary expense. */
    data class Ready(val parts: List<PartWrite>) : PaymentPlan

    /** A debt, or what an account pays, is too small to be divided further. */
    data object DebtsDontFit : PaymentPlan

    /** Nothing is taken from the main account, and no other one has its currency to stand in for it. */
    data object MainPaysNothing : PaymentPlan
}

/**
 * The one place that decides which account pays what. Debts are taken from the whole bill; they are written on the main
 * account, and only what doesn't fit there on the next one, so that spending by account adds up to the bill. Accounts in
 * another currency come last: a share written there is converted, which the others are spared.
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
        return divide(ordered, debts?.toWrite(), currencyOf)?.let(PaymentPlan::Ready) ?: PaymentPlan.DebtsDontFit
    }

    /**
     * Puts the shares of the whole bill on [parts], the main one first, filling those in its currency, the bill's one,
     * before the others; null when one can't be divided.
     */
    fun divide(parts: List<PartWrite>, split: SplitWrite?, currencyOf: (Long) -> Currency): List<PartWrite>? {
        if (split == null) return parts
        val billCurrency = currencyOf(parts.first().accountId)
        val inBillCurrency = parts.map { it.accountId }.filter { currencyOf(it) == billCurrency }.toSet()
        val order = parts.indices.sortedByDescending { parts[it].accountId in inBillCurrency }
        val room = parts.map { it.shareMinor }.toLongArray()
        val shares = parts.map { mutableListOf<ShareWrite>() }
        split.shares.forEach { share ->
            var left = share.shareMinor
            var leftRecorded = share.recordedMinor
            for (i in order) {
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
            when {
                shares[i].isEmpty() -> part
                part.accountId in inBillCurrency -> part.copy(split = SplitWrite(room[i], split.myRule, shares[i]))
                else -> part.copy(split = part.inItsCurrency(shares[i], mine = room[i], split.myRule, currencyOf) ?: return null)
            }
        }
    }

    /**
     * [shares] of the bill and what is left of it as [mine], in the currency this part is paid in; they add up to what is
     * paid. A debt in that currency has the amount it gets as its share. Everyone keeps at least one minor unit, and I get
     * none when nothing was mine; null when there are fewer units than that.
     */
    private fun PartWrite.inItsCurrency(shares: List<ShareWrite>, mine: Long, myRule: ShareRule?, currencyOf: (Long) -> Currency): SplitWrite? {
        var left = paidMinor
        val written = shares.mapIndexed { i, share ->
            val reserved = shares.lastIndex - i + if (mine > 0) 1L else 0L
            if (left <= reserved) return null
            val wanted = if (currencyOf(share.accountId) == currencyOf(accountId)) {
                share.recordedMinor
            } else {
                (paidMinor.toBigInteger() * share.shareMinor.toBigInteger() / shareMinor.toBigInteger()).toLong()
            }
            val own = if (reserved == 0L) left else wanted.coerceIn(1, left - reserved)
            left -= own
            share.copy(shareMinor = own, billShareMinor = share.shareMinor)
        }
        return SplitWrite(left, myRule, written)
    }
}
