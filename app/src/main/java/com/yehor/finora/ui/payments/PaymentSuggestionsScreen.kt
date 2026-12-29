package com.yehor.finora.ui.payments

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.yehor.finora.R
import com.yehor.finora.data.capture.PaymentDuplicates
import com.yehor.finora.data.capture.PaymentInbox
import com.yehor.finora.data.capture.PaymentNotifier
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.display.FinoraSnackbarHost
import com.yehor.finora.designsystem.component.display.WarningLine
import com.yehor.finora.designsystem.component.display.newTitle
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.layout.isTight
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.di.ApplicationScope
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.ui.guide.PageGuide
import com.yehor.finora.ui.navigation.shellBottomPadding
import com.yehor.finora.ui.recurring.RecurringListLogic
import com.yehor.finora.ui.recurring.recurringSignedAmountColor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class PaymentSuggestionsViewModel @Inject constructor(
    private val inbox: PaymentInbox,
    private val notifier: PaymentNotifier,
    duplicates: PaymentDuplicates,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    /** Null until the list is read. */
    val payments: StateFlow<List<PaymentSuggestion>?> =
        inbox.pending.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Entries that look like a waiting payment, by its id. */
    val recorded: StateFlow<Map<String, RecordedAmount>> =
        duplicates.found.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val found = MutableStateFlow(emptySet<String>())

    /** Those the app had not shown before the list came to the screen this time, and those that came while it is there. */
    val new: StateFlow<Set<String>> = found.asStateFlow()

    /** Runs while the list is on the screen. What it shows is seen at once; written even if this screen is gone the next moment. */
    suspend fun watch() {
        found.value = emptySet()
        inbox.freshIds.collect { ids ->
            if (ids.isEmpty()) return@collect
            found.update { it + ids }
            appScope.launch { inbox.setSeen(ids) }
        }
    }

    fun skip(id: String) {
        notifier.cancel(id)
        viewModelScope.launch { inbox.setDecided(id) }
    }

    fun undoSkip(id: String) {
        viewModelScope.launch { inbox.setDecided(id, decided = false) }
    }
}

/** Payments from notifications that were neither added nor turned down. A tap opens the filled-in form. */
@Composable
fun PaymentSuggestionsScreen(
    onBack: () -> Unit,
    onOpen: (PaymentSuggestion) -> Unit,
    viewModel: PaymentSuggestionsViewModel = hiltViewModel(),
) {
    val payments by viewModel.payments.collectAsStateWithLifecycle()
    val recorded by viewModel.recorded.collectAsStateWithLifecycle()
    val new by viewModel.new.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() } }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val skipped = stringResource(R.string.payments_skipped)
    val undo = stringResource(R.string.action_undo)
    PaymentSuggestionsContent(
        payments = payments,
        recorded = recorded,
        new = new,
        snackbarHostState = snackbar,
        onBack = onBack,
        onOpen = onOpen,
        onSkip = { payment ->
            viewModel.skip(payment.id)
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                if (snackbar.showSnackbar(skipped, undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                    viewModel.undoSkip(payment.id)
                }
            }
        },
    )
}

@Composable
internal fun PaymentSuggestionsContent(
    payments: List<PaymentSuggestion>?,
    recorded: Map<String, RecordedAmount>,
    new: Set<String>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpen: (PaymentSuggestion) -> Unit,
    onSkip: (PaymentSuggestion) -> Unit,
) {
    PageScaffold(
        topBar = {
            Column {
                TopBar(stringResource(R.string.payments_title), onBack)
                PageGuide()
            }
        },
        snackbarHost = { FinoraSnackbarHost(snackbarHostState, Modifier.padding(bottom = shellBottomPadding)) },
    ) { padding ->
        when {
            payments == null -> Unit
            payments.isEmpty() -> EmptyState(
                icon = AppIcons.Success,
                title = stringResource(R.string.payments_empty_title),
                body = stringResource(R.string.payments_empty_body),
                modifier = Modifier.padding(padding).padding(bottom = shellBottomPadding),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(
                    start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm, bottom = shellBottomPadding + FinoraSpacing.lg,
                ),
            ) {
                item {
                    GroupedCard(Modifier.fillMaxWidth()) {
                        payments.forEach { payment ->
                            PaymentRow(payment, paidWith(payment), onOpen = { onOpen(payment) }, recorded = recorded[payment.id], new = payment.id in new) {
                                RoundIconButton(AppIcons.Close, stringResource(R.string.payments_skip), { onSkip(payment) }, contained = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun paidWith(payment: PaymentSuggestion): String {
    val paidAt = DateUtils.formatDateTime(
        LocalContext.current, payment.paidAt,
        // Most are from today, and the card needs the room.
        if (DateUtils.isToday(payment.paidAt)) DateUtils.FORMAT_SHOW_TIME else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
    )
    return listOfNotNull(paidAt, payment.card).joinToString(" · ")
}

/** "Looks already added: Lunch, 12:10". */
@Composable
internal fun alreadyRecordedText(recorded: RecordedAmount): String {
    val time = DateUtils.formatDateTime(LocalContext.current, recorded.occurredAt, DateUtils.FORMAT_SHOW_TIME)
    return stringResource(R.string.payments_already_recorded, listOfNotNull(recorded.note, time).joinToString(", "))
}

/**
 * A payment in the list and in the popup: shop, [subtitle], amount and [action], and under them the entry that looks like
 * the same payment.
 */
@Composable
internal fun PaymentRow(
    payment: PaymentSuggestion,
    subtitle: String,
    onOpen: () -> Unit,
    subtitleColor: Color = Color.Unspecified,
    recorded: RecordedAmount? = null,
    /** The app has not shown it before. */
    new: Boolean = false,
    action: @Composable () -> Unit,
) {
    val tight = isTight()
    val amount = @Composable {
        AmountText(
            RecurringListLogic.signedAmount(payment.kind, payment.amount),
            AmountStyle,
            recurringSignedAmountColor(payment.kind),
            animate = false,
        )
    }
    ListRow(
        icon = { RoundIcon(AppIcons.Merchant, MaterialTheme.colorScheme.primary) },
        title = payment.shop,
        subtitle = subtitle,
        subtitleColor = subtitleColor,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!tight) amount()
                action()
            }
        },
        onClick = onOpen,
        onClickLabel = stringResource(R.string.payments_add),
        titleWeight = FontWeight.SemiBold,
        titleContent = newTitle(payment.shop, new),
        below = if (tight || recorded != null) {
            {
                if (tight) amount()
                if (recorded != null) WarningLine(alreadyRecordedText(recorded), Modifier.padding(top = FinoraSpacing.xs))
            }
        } else {
            null
        },
    )
}

@Preview(showBackground = true)
@Composable
internal fun PaymentSuggestionsLightPreview() = PaymentSuggestionsPreview(dark = false, samplePayments())

@Preview(showBackground = true, backgroundColor = 0xFF0F1412)
@Composable
private fun PaymentSuggestionsDarkPreview() = PaymentSuggestionsPreview(dark = true, samplePayments())

@Preview(showBackground = true)
@Composable
internal fun PaymentSuggestionsEmptyPreview() = PaymentSuggestionsPreview(dark = false, emptyList())

internal fun samplePayments(): List<PaymentSuggestion> {
    val pln = CurrencyRegistry.get("PLN")
    return listOf(
        PaymentSuggestion("1", "google_wallet", Money(4_520, pln), "Biedronka", "Visa ••1234", TransactionKind.EXPENSE, 1_766_588_400_000),
        PaymentSuggestion("2", "google_wallet", Money(9_900, pln), "Zara", "Revolut Mastercard ••1413", TransactionKind.INCOME, 1_766_500_000_000),
    )
}

private fun sampleRecorded(payments: List<PaymentSuggestion>): Map<String, RecordedAmount> =
    payments.take(1).associate { it.id to RecordedAmount(1, it.kind, setOf(it.amount), it.paidAt, "Groceries") }

@Composable
private fun PaymentSuggestionsPreview(dark: Boolean, payments: List<PaymentSuggestion>) {
    PreviewTheme(dark = dark) {
        PaymentSuggestionsContent(payments, sampleRecorded(payments), new = setOf("1"), remember { SnackbarHostState() }, {}, {}, {})
    }
}
