package com.yehor.finora.ui.payments

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.yehor.finora.domain.capture.PaymentSuggestion

/** "1 of 3": the payment in front and how many there are with those that were decided on this visit. */
internal data class StackCount(val number: Int, val total: Int)

/** [seen] with those [waiting] now. When none of these was there before, everything had been decided and it starts anew. */
internal fun seenNow(seen: Set<String>, waiting: List<String>): Set<String> =
    if (waiting.isNotEmpty() && waiting.none { it in seen }) waiting.toSet() else seen + waiting

/** Null when there is nothing to count: a single payment, or none. */
internal fun stackCount(seen: Set<String>, waiting: List<String>): StackCount? {
    val all = seenNow(seen, waiting)
    return if (waiting.isEmpty() || all.size < 2) null else StackCount(all.size - waiting.size + 1, all.size)
}

/** The payment called [front] first, the others in their order. As they are when it does not wait any more. */
internal fun stackOrder(payments: List<PaymentSuggestion>, front: String?): List<PaymentSuggestion> =
    payments.sortedByDescending { it.id == front }

/** What the stack of payments remembers while its page is open, also under the form of a payment. */
@Stable
internal class PaymentStackState(front: String? = null, seen: Set<String> = emptySet()) {
    /** The payment that lies in front stays there when a newer one comes: nobody decides about another one than they see. */
    var front: String? by mutableStateOf(front)

    /** An undone payment, until it waits again: then it lies in front, wherever it stood. */
    var returning: String? by mutableStateOf(null)

    /** All that waited on this visit. */
    var seen: Set<String> by mutableStateOf(seen)
        private set

    fun order(payments: List<PaymentSuggestion>): List<PaymentSuggestion> =
        stackOrder(payments, returning.takeIf { id -> payments.any { it.id == id } } ?: front)

    /** [first] is the one that is in front now. */
    fun settle(first: String) {
        front = first
        if (returning == first) returning = null
    }

    fun show(waiting: List<String>) {
        seen = seenNow(seen, waiting)
    }

    companion object {
        val Saver = listSaver<PaymentStackState, String>({ listOf(it.front.orEmpty()) + it.seen }, { PaymentStackState(it.first().ifEmpty { null }, it.drop(1).toSet()) })
    }
}

@Composable
internal fun rememberPaymentStackState(): PaymentStackState = rememberSaveable(saver = PaymentStackState.Saver) { PaymentStackState() }
