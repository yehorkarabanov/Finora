package com.yehor.finora.ui.operations

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/** The amount fields as they were before the keypad stage opened, so ✕ / Back can put them back. */
internal data class AmountSnapshot(val sent: String, val received: String?, val receivedLinked: Boolean)

internal val AmountSnapshotSaver: Saver<AmountSnapshot?, Any> = listSaver(
    save = { snapshot ->
        if (snapshot == null) emptyList() else listOf(snapshot.sent, snapshot.received.orEmpty(), snapshot.received != null, snapshot.receivedLinked)
    },
    restore = { list ->
        if (list.isEmpty()) null else AmountSnapshot(
            sent = list[0] as String,
            received = if (list[2] as Boolean) list[1] as String else null,
            receivedLinked = list[3] as Boolean,
        )
    },
)

internal fun TransactionEditUiState.amountSnapshot() = AmountSnapshot(amountText, null, false)

internal fun TransferEditUiState.amountSnapshot() = AmountSnapshot(sentText, receivedText, receivedLinked)

internal fun AmountSnapshot.restore(actions: ExpenseIncomeActions) = actions.onAmountChange(sent)

internal fun AmountSnapshot.restore(actions: TransferFormActions) {
    actions.onSentChange(sent)
    if (receivedLinked) actions.onRelinkReceived() else received?.let(actions.onReceivedChange)
}
