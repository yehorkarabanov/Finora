package com.yehor.finora.ui.payments

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.EmptyArt
import com.yehor.finora.designsystem.component.display.EmptyState
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.isTight
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.FactRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.nothing.dots.DotDisplay
import com.yehor.finora.designsystem.nothing.receipt.ReceiptPaper
import com.yehor.finora.designsystem.nothing.receipt.ReceiptStack
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.capture.PaymentSuggestion
import com.yehor.finora.domain.capture.RecordedAmount
import com.yehor.finora.domain.operation.TransactionKind
import com.yehor.finora.ui.navigation.shellBottomPadding
import com.yehor.finora.ui.operations.FORM_MINUS
import com.yehor.finora.ui.recurring.RecurringListLogic
import kotlinx.coroutines.delay

/**
 * The waiting payments as receipts in a stack, decided one by one, and the tick once none is left. [onButtons] is told how high the
 * buttons at the bottom are, 0 without them.
 */
@Composable
internal fun PaymentStackPage(
    payments: List<PaymentSuggestion>,
    recorded: Map<String, RecordedAmount>,
    state: PaymentStackState,
    onOpen: (PaymentSuggestion) -> Unit,
    onSkip: (PaymentSuggestion) -> Unit,
    onButtons: (height: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduce = rememberReduceMotion()
    // The tick is remembered as seen, or it would play again after an undo.
    val kept = rememberSaveableStateHolder()
    LaunchedEffect(payments.isEmpty()) { if (payments.isEmpty()) onButtons(0) }
    AnimatedContent(
        targetState = payments,
        modifier = modifier.fillMaxSize(),
        // Each part moves by itself.
        transitionSpec = { EnterTransition.None togetherWith ExitTransition.None using SizeTransform(clip = false) { _, _ -> FinoraMotion.drill() } },
        contentKey = { it.isEmpty() },
        label = "payments",
    ) { shown ->
        if (shown.isEmpty()) {
            kept.SaveableStateProvider("empty") {
                EmptyState(
                    icon = AppIcons.Success,
                    title = stringResource(R.string.payments_all_sorted),
                    body = stringResource(R.string.payments_empty_body),
                    modifier = Modifier.animateEnterExit(fadeIn(FinoraMotion.fade()), fadeOut(FinoraMotion.reducedFade())).padding(bottom = shellBottomPadding),
                    art = EmptyArt.Tick,
                )
            }
        } else {
            PaymentStack(state.order(shown), recorded, state, onOpen, onSkip, onButtons, reduce)
        }
    }
}

@Composable
private fun AnimatedVisibilityScope.PaymentStack(
    payments: List<PaymentSuggestion>,
    recorded: Map<String, RecordedAmount>,
    state: PaymentStackState,
    onOpen: (PaymentSuggestion) -> Unit,
    onSkip: (PaymentSuggestion) -> Unit,
    onButtons: (height: Int) -> Unit,
    reduce: Boolean,
) {
    val first = payments.first()
    LaunchedEffect(first.id) { state.settle(first.id) }
    val decide = rememberOneAtATime(first.id)
    val fade = fadeIn(FinoraMotion.drill()) to fadeOut(FinoraMotion.drill())
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier.weight(1f).animateEnterExit(
                enter = if (reduce) fade.first else slideInHorizontally(FinoraMotion.drill()) { -it } + fade.first,
                exit = if (reduce) fade.second else slideOutHorizontally(FinoraMotion.drill()) { -it } + fade.second,
            ),
        ) {
            val gap = FinoraSpacing.sm
            val visible = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = visible).padding(horizontal = pageMargin, vertical = gap),
                verticalArrangement = Arrangement.Center,
            ) {
                ReceiptStack(
                    items = payments,
                    key = { it.id },
                    room = visible - gap * 2,
                    said = { spoken(it, recorded[it.id]) },
                    pickLabel = stringResource(R.string.payments_bring_forward),
                    onPick = { picked -> decide { state.front = picked.id } },
                    slip = { SlipWords(it) },
                ) { payment -> PaymentReceipt(payment, recorded[payment.id]) }
            }
        }
        StackButtons(
            first,
            onAdd = { decide { onOpen(first) } },
            onSkip = { decide { onSkip(first) } },
            Modifier.animateEnterExit(fade.first, fade.second).onSizeChanged { onButtons(it.height) },
        )
    }
}

/** Runs what it is given, but nothing for a moment after that and after [front] has changed: a double tap decides one payment. */
@Composable
private fun rememberOneAtATime(front: String): (() -> Unit) -> Unit {
    val pause = LocalViewConfiguration.current.doubleTapTimeoutMillis
    var ready by remember { mutableStateOf(true) }
    var taps by remember { mutableIntStateOf(0) }
    val opening = remember { front }
    LaunchedEffect(front, taps) {
        if (taps == 0 && front == opening) return@LaunchedEffect
        ready = false
        delay(pause)
        ready = true
    }
    return { action ->
        if (ready) {
            ready = false
            taps++
            action()
        }
    }
}

@Composable
private fun StackButtons(payment: PaymentSuggestion, onAdd: () -> Unit, onSkip: () -> Unit, modifier: Modifier) {
    val skip = stringResource(R.string.payments_pass_named, payment.shop)
    val add = stringResource(R.string.payments_add_named, payment.shop)
    EqualColumns(
        FinoraSpacing.sm,
        // The shell's bar is under them.
        modifier.padding(bottom = shellBottomPadding).padding(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
    ) {
        SecondaryButton(stringResource(R.string.payments_pass), onSkip, Modifier.semantics { contentDescription = skip })
        PrimaryButton(stringResource(R.string.payments_add), onAdd, Modifier.semantics { contentDescription = add })
    }
}

/** A payment as the form of an operation prints it: the shop and the amount, then the card and the entry that looks the same. */
@Composable
private fun PaymentReceipt(payment: PaymentSuggestion, recorded: RecordedAmount?) {
    val scheme = MaterialTheme.colorScheme
    val head = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                RoundIcon(AppIcons.Merchant, scheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(payment.shop, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(paidOn(payment), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            DotDisplay(payment.sign, payment.amount.toShownString(), payment.amount.currency.symbol, scheme.onSurface)
        }
    }
    val card = payment.card
    val facts = @Composable {
        Column {
            if (card != null) FactRow(stringResource(R.string.payments_card), card)
            if (recorded != null) FactRow(stringResource(R.string.payments_looks_recorded), recordedEntry(recorded), icon = AppIcons.Warning)
        }
    }
    ReceiptPaper(if (card == null && recorded == null) listOf(head) else listOf(head, facts))
}

@Composable
private fun RowScope.SlipWords(payment: PaymentSuggestion) {
    Text(
        payment.shop,
        Modifier.weight(1f),
        color = LocalContentColor.current,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    val amount = @Composable { modifier: Modifier ->
        AmountText(RecurringListLogic.signedAmount(payment.kind, payment.amount), AmountSmallStyle, LocalContentColor.current, modifier, animate = false)
    }
    // A long amount leaves half of a narrow slip to the name.
    if (isTight()) Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { amount(Modifier.shrinkToFit()) } else amount(Modifier)
}

private val PaymentSuggestion.sign: String get() = if (kind == TransactionKind.INCOME) "+" else FORM_MINUS

/** The time of a payment from today, the day of any other. */
@Composable
private fun paidOn(payment: PaymentSuggestion): String = DateUtils.formatDateTime(
    LocalContext.current, payment.paidAt, if (DateUtils.isToday(payment.paidAt)) DateUtils.FORMAT_SHOW_TIME else DateUtils.FORMAT_SHOW_DATE,
)

/** The whole receipt in one sentence. */
@Composable
private fun spoken(payment: PaymentSuggestion, recorded: RecordedAmount?): String = listOfNotNull(
    payment.shop,
    RecurringListLogic.signedAmount(payment.kind, payment.amount),
    paidOn(payment),
    payment.card?.let { "${stringResource(R.string.payments_card)} $it" },
    recorded?.let { alreadyRecordedText(it) },
).joinToString(", ")
