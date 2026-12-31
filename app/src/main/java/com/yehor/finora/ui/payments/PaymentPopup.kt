package com.yehor.finora.ui.payments

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.data.capture.PaymentDuplicates
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.capture.PaymentNotifier
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.FinoraPopup
import com.yehor.finora.designsystem.component.display.newTitle
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.PaymentSuggestions
import com.yehor.finora.ui.navigation.TransactionEdit
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The screen is there first, then the popup: not one more thing that moves while the app opens. */
private const val SETTLE_MS = 800L

@HiltViewModel
class PaymentPopupViewModel @Inject constructor(
    private val inbox: PaymentInbox,
    private val notifier: PaymentNotifier,
    duplicates: PaymentDuplicates,
) : ViewModel() {

    /** Payments the app has not shown yet, newest first. */
    val fresh: StateFlow<List<PaymentSuggestion>> =
        inbox.fresh.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Entries that look like a waiting payment, by its id. */
    val recorded: StateFlow<Map<String, RecordedAmount>> =
        duplicates.found.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The popup asks the same question as the notification. */
    fun onShown(payments: List<PaymentSuggestion>) = payments.forEach { notifier.cancel(it.id) }

    fun onSeen(payments: List<PaymentSuggestion>) {
        if (payments.isEmpty()) return
        viewModelScope.launch { inbox.setSeen(payments.map { it.id }) }
    }
}

/** Where a popup does not get in the way: not over a form, and not over the list that shows the same payments. */
internal fun FinoraRoute.allowsPaymentPopup(): Boolean = showsBottomBar && this !is TransactionEdit && this != PaymentSuggestions

/**
 * New payments, shown once inside the app: after it opens, or at once when it is open. Ignored, it goes away, and the
 * payment waits as a row on Home.
 */
@Composable
internal fun PaymentPopup(
    route: FinoraRoute,
    snackbarHostState: SnackbarHostState,
    onOpen: (PaymentSuggestion) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PaymentPopupViewModel = hiltViewModel(),
) {
    val fresh by viewModel.fresh.collectAsStateWithLifecycle()
    val recorded by viewModel.recorded.collectAsStateWithLifecycle()
    val allowed = route.allowsPaymentPopup()
    var settled by remember(allowed) { mutableStateOf(false) }
    LaunchedEffect(allowed) {
        delay(SETTLE_MS)
        // They would lie on top of each other.
        snapshotFlow { snackbarHostState.currentSnackbarData == null }.first { it }
        settled = true
    }

    val visible = allowed && settled && fresh.isNotEmpty()
    // What was shown is seen, whichever way it went: closed, ignored, or left behind on another screen.
    var shown by remember { mutableStateOf(emptyList<PaymentSuggestion>()) }
    LaunchedEffect(visible, fresh, route) {
        if (visible) {
            shown = fresh
            viewModel.onShown(fresh)
        } else if (route != PaymentSuggestions) {
            // The list marks what is new in it and says itself when it was seen.
            viewModel.onSeen(shown)
        }
    }
    FinoraPopup(visible, contentKey = fresh, onDismiss = { viewModel.onSeen(fresh) }, modifier = modifier) {
        // `shown` keeps the text while the popup leaves.
        PaymentPopupContent(
            payments = fresh.ifEmpty { shown },
            recorded = recorded,
            onOpen = { payment ->
                viewModel.onSeen(fresh)
                onOpen(payment)
            },
            onOpenAll = onOpenAll,
            onClose = { viewModel.onSeen(fresh) },
        )
    }
}

/** One payment opens its form; several open the list. */
@Composable
internal fun PaymentPopupContent(
    payments: List<PaymentSuggestion>,
    onOpen: (PaymentSuggestion) -> Unit,
    onOpenAll: () -> Unit,
    onClose: () -> Unit,
    recorded: Map<String, RecordedAmount> = emptyMap(),
) {
    val payment = payments.singleOrNull()
    val close = @Composable { RoundIconButton(AppIcons.Close, stringResource(R.string.payments_popup_close), onClose, contained = false) }
    if (payment != null) {
        PaymentRow(
            payment,
            subtitle = stringResource(if (payment.kind == TransactionKind.INCOME) R.string.payments_ask_income else R.string.payments_ask_expense),
            subtitleColor = MaterialTheme.colorScheme.primary,
            onOpen = { onOpen(payment) },
            recorded = recorded[payment.id],
            new = true,
            action = close,
        )
    } else if (payments.isNotEmpty()) {
        val waiting = pluralStringResource(R.plurals.payments_waiting, payments.size, payments.size)
        ListRow(
            icon = { RoundIcon(AppIcons.Merchant, MaterialTheme.colorScheme.primary) },
            title = waiting,
            subtitle = stringResource(R.string.payments_popup_show),
            subtitleColor = MaterialTheme.colorScheme.primary,
            trailing = close,
            onClick = onOpenAll,
            titleContent = newTitle(waiting, new = true),
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
internal fun PaymentPopupLightPreview() {
    PreviewTheme(dark = false) { FinoraPopup(true, null, {}) { PaymentPopupContent(samplePayments().take(1), {}, {}, {}) } }
}

@Preview(showBackground = true, widthDp = 360, backgroundColor = 0xFF0F1412)
@Composable
private fun PaymentPopupDarkPreview() {
    PreviewTheme(dark = true) { FinoraPopup(true, null, {}) { PaymentPopupContent(samplePayments(), {}, {}, {}) } }
}
