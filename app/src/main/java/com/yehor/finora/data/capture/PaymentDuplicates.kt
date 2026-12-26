package com.yehor.finora.data.capture

import com.yehor.finora.data.repo.TransactionRepository
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.capture.alreadyRecorded
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Finds waiting payments that are in the app already, because the user typed them in or a schedule recorded them. */
class PaymentDuplicates @Inject constructor(private val inbox: PaymentInbox, private val transactions: TransactionRepository) {

    /** By the payment's id. An entry that was made from another payment stands for that one and is not compared. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val found: Flow<Map<String, RecordedAmount>> = combine(inbox.pending, inbox.savedOperations, ::Pair).flatMapLatest { (pending, saved) ->
        if (pending.isEmpty()) return@flatMapLatest flowOf(emptyMap())
        val from = pending.minOf { it.paidAt } - DAY_MS
        val to = pending.maxOf { it.paidAt } + DAY_MS
        transactions.observeRecorded(from, to).map { recorded ->
            alreadyRecorded(pending, recorded.filter { it.operationId !in saved }, ZoneId.systemDefault())
        }
    }.distinctUntilChanged()

    private companion object {
        val DAY_MS = TimeUnit.DAYS.toMillis(1)
    }
}
