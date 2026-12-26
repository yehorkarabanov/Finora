package com.yehor.finora.ui.guide

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.FinoraPopup
import com.yehor.finora.designsystem.component.display.PopupSurface
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.navigation.AccountDetail
import com.yehor.finora.ui.navigation.AccountsRoute
import com.yehor.finora.ui.navigation.Categories
import com.yehor.finora.ui.navigation.Data
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.PaymentSuggestions
import com.yehor.finora.ui.navigation.Recurring
import com.yehor.finora.ui.navigation.StatisticsPreset
import com.yehor.finora.ui.navigation.StatisticsRoute
import com.yehor.finora.ui.navigation.Tags
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.TransactionsRoute
import kotlinx.coroutines.delay

/** The page is there first, then the offer. Whoever only passes through never sees it, and gets it the next time. */
internal const val OFFER_AFTER_MS = 800L

/**
 * The chapter about this page. Null for Home, which has cards of its own, for pages without a chapter, and for forms:
 * whoever opens one is in the middle of something.
 */
internal fun FinoraRoute.explainedBy(isDebt: (accountId: Long) -> Boolean): GuideTopic? = when (this) {
    TransactionsRoute, is TransactionsPreset -> GuideTopic.HISTORY
    AccountsRoute -> GuideTopic.ACCOUNTS
    is AccountDetail -> GuideTopic.DEBTS.takeIf { isDebt(id) }
    StatisticsRoute, is StatisticsPreset -> GuideTopic.STATISTICS
    Categories, Tags -> GuideTopic.CATEGORIES_AND_TAGS
    Recurring -> GuideTopic.RECURRING
    PaymentSuggestions -> GuideTopic.PAYMENTS
    Data -> GuideTopic.BACKUP
    else -> null
}

/** Nora's offer to explain the page of [route] when it is opened for the first time. [free]: nothing else needs its place. */
@Composable
internal fun GuideOffer(
    route: FinoraRoute,
    free: Boolean,
    onOpen: (GuideTopic) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GuideViewModel = hiltViewModel(),
) {
    val offers by viewModel.offers.collectAsStateWithLifecycle()
    val debts by viewModel.debts.collectAsStateWithLifecycle()
    val topic = route.explainedBy(debts::contains)
    GuideOfferPopup(
        topic,
        due = topic in offers,
        free = free,
        onOpen = onOpen,
        onClosed = viewModel::onOfferClosed,
        onNever = { viewModel.onOffersChanged(false) },
        modifier,
    )
}

/**
 * Stays until it is closed: the cross or a swipe closes the offer for this page, and so does leaving the page; the second
 * button ends all offers. While its place is not [free] it steps aside.
 */
@Composable
internal fun GuideOfferPopup(
    topic: GuideTopic?,
    due: Boolean,
    free: Boolean,
    onOpen: (GuideTopic) -> Unit,
    onClosed: (GuideTopic) -> Unit,
    onNever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var settled by remember(topic) { mutableStateOf(false) }
    LaunchedEffect(topic) {
        delay(OFFER_AFTER_MS)
        settled = true
    }
    val visible = topic != null && due && settled && free
    // Also keeps the words while the popup leaves.
    var shown by remember { mutableStateOf<GuideTopic?>(null) }
    LaunchedEffect(visible, topic) {
        if (visible) shown = topic else shown?.takeIf { it != topic }?.let(onClosed)
    }
    FinoraPopup(visible, contentKey = topic, onDismiss = { topic?.let(onClosed) }, modifier, timeoutMs = null) {
        (if (visible) topic else shown)?.let { OfferContent(it, onOpen, onClosed, onNever) }
    }
}

@Composable
private fun OfferContent(topic: GuideTopic, onOpen: (GuideTopic) -> Unit, onClosed: (GuideTopic) -> Unit, onNever: () -> Unit) {
    NoraSuggestion(
        title = stringResource(topic.chapter.title),
        text = NoraLine.OFFER.remark() ?: stringResource(R.string.guide_offer_text),
        closeLabel = stringResource(R.string.guide_close),
        onClose = { onClosed(topic) },
    ) {
        SoftButton(stringResource(R.string.guide_card_show), { onOpen(topic) })
        TextAction(stringResource(R.string.guide_offer_never), onNever)
    }
}

@Composable
private fun GuideOfferPreviews(dark: Boolean) = PreviewTheme(dark) {
    Column(Modifier.padding(FinoraSpacing.md)) { PopupSurface { OfferContent(GuideTopic.HISTORY, {}, {}, {}) } }
}

@Preview(name = "Guide offer light", showBackground = true, widthDp = 360)
@Composable
private fun GuideOfferLightPreview() = GuideOfferPreviews(dark = false)

@Preview(name = "Guide offer dark", showBackground = true, backgroundColor = 0xFF121314, widthDp = 360)
@Composable
private fun GuideOfferDarkPreview() = GuideOfferPreviews(dark = true)
