package com.yehor.finora.ui.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.guide.NoraPortrait
import com.yehor.finora.designsystem.component.guide.SpokenText
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.ui.guide.scenes.WelcomeChapter

/** The pages keep a phone's width on a tablet. */
private val PageMaxWidth = 480.dp

/** Nora's portrait on the first and the last page, at its largest. */
private val PortraitMaxHeight = 380.dp

/** The portrait's share of a page's height: the words and the buttons need the rest. */
private const val PORTRAIT_SHARE = 0.46f

/** Where the first-launch welcome is. */
private enum class WelcomePage { HELLO, STORY, START }

/** What the welcome ends with. */
internal enum class WelcomeEnd { LOOK_AROUND, ADD_ACCOUNT, RESTORE }

/**
 * The welcome over the whole app on the first launch of an empty one: Nora says hello, shows the four things to know
 * and leads to the first account. It can be left at any moment and never comes back.
 */
@Composable
internal fun GuideWelcome(state: WelcomeState, onEnd: (WelcomeEnd) -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    AnimatedVisibility(
        visible = state != WelcomeState.GONE,
        modifier = modifier,
        // It is there from the first frame: Home must not flash before it.
        enter = EnterTransition.None,
        exit = fadeOut(if (reduceMotion) FinoraMotion.reducedFade() else FinoraMotion.fade()),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                // Nothing below takes touches while the welcome is up.
                .pointerInput(Unit) {},
        ) {
            if (state != WelcomeState.UNDECIDED) WelcomePages(onEnd)
        }
    }
}

@Composable
private fun WelcomePages(onEnd: (WelcomeEnd) -> Unit) {
    var page by rememberSaveable { mutableStateOf(WelcomePage.HELLO) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    val skip = { onEnd(WelcomeEnd.LOOK_AROUND) }
    BackHandler {
        when {
            page == WelcomePage.START -> page = WelcomePage.STORY
            page == WelcomePage.STORY && step > 0 -> step--
            page == WelcomePage.STORY -> page = WelcomePage.HELLO
            else -> skip()
        }
    }
    AnimatedContent(
        page,
        transitionSpec = { fadeIn(FinoraMotion.fade()) togetherWith fadeOut(FinoraMotion.reducedFade()) },
        label = "welcomePage",
    ) { shown ->
        when (shown) {
            WelcomePage.HELLO -> PortraitPage(
                title = stringResource(R.string.guide_welcome_hello_title),
                text = stringResource(R.string.guide_welcome_hello_text),
                mood = NoraMood.CALM,
            ) {
                PrimaryButton(stringResource(R.string.guide_welcome_show), { page = WelcomePage.STORY })
                TextAction(stringResource(R.string.guide_welcome_skip), skip, Modifier.align(Alignment.CenterHorizontally))
            }
            WelcomePage.STORY -> GuidePlayer(
                chapter = WelcomeChapter,
                step = step,
                onStep = { step = it },
                doneLabel = stringResource(R.string.guide_next),
                onDone = { page = WelcomePage.START },
                onClose = { page = WelcomePage.START },
                closeLabel = stringResource(R.string.guide_welcome_skip),
            )
            WelcomePage.START -> PortraitPage(
                title = stringResource(R.string.guide_welcome_start_title),
                text = stringResource(R.string.guide_welcome_start_text),
                mood = NoraMood.WINK,
            ) {
                PrimaryButton(stringResource(R.string.accounts_add), { onEnd(WelcomeEnd.ADD_ACCOUNT) })
                SecondaryButton(stringResource(R.string.guide_welcome_restore), { onEnd(WelcomeEnd.RESTORE) }, Modifier.fillMaxWidth())
                TextAction(stringResource(R.string.guide_welcome_look_around), skip, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

/** A page that is Nora herself: her portrait in the arch of the app's icon, what she says, and the [buttons]. */
@Composable
private fun PortraitPage(
    title: String,
    text: String,
    mood: NoraMood,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    var speaking by remember { mutableStateOf(true) }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), Alignment.Center) {
        val portraitHeight = minOf(maxHeight * PORTRAIT_SHARE, PortraitMaxHeight)
        Column(
            Modifier
                .widthIn(max = PageMaxWidth)
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(FinoraSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xxl, Alignment.CenterVertically),
        ) {
            NoraPortrait(mood = mood, speaking = speaking, modifier = Modifier.heightIn(max = portraitHeight))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                SpokenText(
                    text,
                    MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    onSpoken = { speaking = false },
                )
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), content = buttons)
        }
    }
}

@Preview(name = "Welcome light", showBackground = true, heightDp = 860)
@Composable
private fun WelcomeLightPreview() = PreviewTheme(dark = false) { GuideWelcome(WelcomeState.SHOWN, {}) }

@Preview(name = "Welcome dark", showBackground = true, heightDp = 860)
@Composable
private fun WelcomeDarkPreview() = PreviewTheme(dark = true) { GuideWelcome(WelcomeState.SHOWN, {}) }
