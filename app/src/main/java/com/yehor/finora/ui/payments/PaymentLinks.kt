package com.yehor.finora.ui.payments

import android.content.Intent
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.capture.PaymentNotifier
import com.yehor.finora.domain.capture.PaymentSuggestion
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Taps on Finora's payment notifications, from the activity to the shell. One waits while the app is locked. */
@Singleton
class PaymentLinks @Inject constructor(private val inbox: PaymentInbox) {

    private val taps = Channel<String>(Channel.CONFLATED)

    /** The suggestions to open. One that was decided meanwhile (an old notification) opens nothing. */
    val opened: Flow<PaymentSuggestion> = taps.receiveAsFlow().mapNotNull(inbox::find)
        .onEach { inbox.setSeen(listOf(it.id)) } // Back from the form, the popup must not ask about it again.

    fun onIntent(intent: Intent?) {
        intent?.getStringExtra(PaymentNotifier.EXTRA_SUGGESTION)?.let(taps::trySend)
    }
}
