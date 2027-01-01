package com.yehor.finora.ui.guide

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.GuideChapterRoute
import kotlinx.coroutines.delay

/** Whoever leaves the page sooner has only passed through, and gets the offer the next time. */
internal const val NOTICED_AFTER_MS = 2_000L

/** The gaps around the card under a title that does not scroll. */
private val UnderTitle: PaddingValues
    @Composable
    get() = PaddingValues(start = pageMargin, end = pageMargin, top = FinoraSpacing.sm, bottom = FinoraSpacing.xs)

private val LocalPageGuide = compositionLocalOf<@Composable (PaddingValues) -> Unit> { {} }

/** A [page] with a chapter about it: [topic]. The page itself says where the offer goes, with [PageGuide]. */
@Composable
internal fun GuidedPage(
    topic: GuideTopic,
    navigate: (FinoraRoute) -> Unit,
    viewModel: GuideViewModel = hiltViewModel(),
    page: @Composable () -> Unit,
) {
    val offers by viewModel.offers.collectAsStateWithLifecycle()
    val offersOn by viewModel.offersOn.collectAsStateWithLifecycle()
    val opened by viewModel.openedTopics.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalPageGuide provides { gaps ->
            PageOffer(
                topic,
                isNews = topic in offers,
                allowed = offersOn && topic !in opened,
                onOpen = { navigate(GuideChapterRoute(topic)) },
                onOffered = { viewModel.onOffered(topic) },
                onNever = { viewModel.onOffersChanged(false) },
                Modifier.padding(gaps),
            )
        },
        content = page,
    )
}

/**
 * The place for Nora's offer to explain this page, right under its title as on Home. Empty most of the time, and on a page
 * that is not a [GuidedPage]. The [gaps] around the card come and go with it.
 */
@Composable
internal fun PageGuide(gaps: PaddingValues = UnderTitle) = LocalPageGuide.current(gaps)

/**
 * The offer is there from the start when the page [isNews], so nothing moves under a finger. It counts as made after a
 * moment and stays for this visit, until it is closed with the cross, followed, or not [allowed] any more.
 */
@Composable
internal fun PageOffer(
    topic: GuideTopic,
    isNews: Boolean,
    allowed: Boolean,
    onOpen: () -> Unit,
    onOffered: () -> Unit,
    onNever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(isNews) }
    val visible = open && allowed
    LaunchedEffect(visible) {
        if (visible) {
            delay(NOTICED_AFTER_MS)
            onOffered()
        }
    }
    val reduceMotion = rememberReduceMotion()
    AnimatedVisibility(visible, enter = FinoraMotion.expandIn(reduceMotion), exit = FinoraMotion.collapseOut(reduceMotion)) {
        OfferCard(
            topic,
            onOpen,
            onClose = {
                open = false
                onOffered()
            },
            onNever,
            modifier,
        )
    }
}

@Composable
private fun OfferCard(topic: GuideTopic, onOpen: () -> Unit, onClose: () -> Unit, onNever: () -> Unit, modifier: Modifier = Modifier) {
    GroupedCard(modifier.fillMaxWidth()) {
        NoraSuggestion(
            title = stringResource(topic.chapter.title),
            text = NoraLine.OFFER.remark() ?: stringResource(R.string.guide_offer_text),
            closeLabel = stringResource(R.string.guide_close),
            onClose = onClose,
        ) {
            TextAction(stringResource(R.string.guide_offer_never), onNever)
            SoftButton(stringResource(R.string.guide_card_show), onOpen)
        }
    }
}

@Composable
private fun OfferCardPreviews(dark: Boolean) = PreviewTheme(dark) {
    Column(Modifier.padding(FinoraSpacing.xl)) { OfferCard(GuideTopic.HISTORY, {}, {}, {}) }
}

@Preview(name = "Page offer light", showBackground = true, widthDp = 360)
@Composable
internal fun OfferCardLightPreview() = OfferCardPreviews(dark = false)

@Preview(name = "Page offer dark", showBackground = true, backgroundColor = 0xFF121314, widthDp = 360)
@Composable
private fun OfferCardDarkPreview() = OfferCardPreviews(dark = true)
