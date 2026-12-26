package com.yehor.finora.domain.capture

import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** An income or expense that is already in the app, as far as a payment can be compared with it. */
data class RecordedAmount(
    val operationId: Long,
    val kind: TransactionKind,
    /** What an account paid or got; for a payment from several accounts also the whole bill. */
    val amounts: Set<Money>,
    val occurredAt: Long,
    val note: String?,
)

/** An entry typed after midnight is still about the evening before. */
private val NEAR_MS = TimeUnit.HOURS.toMillis(6)

/**
 * Which of [payments] look as if the user had already added them by hand, or a schedule had: the same amount, the same day.
 * One entry stands for one payment, so of two coffees for the same price only the first one is found. It is a guess to
 * show, never a reason to drop a payment.
 */
fun alreadyRecorded(payments: List<PaymentSuggestion>, recorded: List<RecordedAmount>, zone: ZoneId): Map<String, RecordedAmount> {
    fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val left = recorded.toMutableList()
    return buildMap {
        payments.sortedBy { it.paidAt }.forEach { payment ->
            val match = left
                .filter { it.kind == payment.kind && payment.amount in it.amounts }
                .filter { abs(it.occurredAt - payment.paidAt) <= NEAR_MS || day(it.occurredAt) == day(payment.paidAt) }
                .minByOrNull { abs(it.occurredAt - payment.paidAt) } ?: return@forEach
            left -= match
            put(payment.id, match)
        }
    }
}
