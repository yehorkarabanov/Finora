package com.yehor.finora.ui.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.MarkedWordmark
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.guide.NoraPortrait
import com.yehor.finora.designsystem.component.guide.NoraPose
import com.yehor.finora.designsystem.component.guide.NoraVoice
import com.yehor.finora.designsystem.component.guide.SpokenText
import com.yehor.finora.designsystem.component.layout.pageBackground
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.NoraPersonality
import com.yehor.finora.ui.guide.scenes.WelcomeChapter

/** The pages keep a phone's width on a tablet. */
private val PageMaxWidth = 480.dp

/** Nora's portrait on the first and the last page, at its largest. */
private val PortraitMaxHeight = 380.dp

/** Below this there is more hair than face: then the words have the page to themselves. */
private val PortraitMinHeight = 96.dp

/** Where the first-launch welcome is. */
private enum class WelcomePage { HELLO, WHO, STORY, START }

/** What the welcome ends with. */
internal enum class WelcomeEnd { LOOK_AROUND, ADD_ACCOUNT, RESTORE }

/**
 * The welcome over the whole app on the first launch of an empty one: Nora says hello, asks who she should be and how the app should look, shows the
 * four things to know and leads to the first account. It can be left at any moment and never comes back.
 */
@Composable
internal fun GuideWelcome(
    state: WelcomeState,
    onEnd: (WelcomeEnd) -> Unit,
    onChoosePersonality: (NoraPersonality) -> Unit,
    modifier: Modifier = Modifier,
    /** Chooses how the app looks, under who Nora is. */
    styles: @Composable () -> Unit = {},
) {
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
                .pageBackground()
                // Nothing below takes touches while the welcome is up.
                .pointerInput(Unit) {},
        ) {
            if (state != WelcomeState.UNDECIDED) WelcomePages(onEnd, onChoosePersonality, styles)
        }
    }
}

@Composable
private fun WelcomePages(onEnd: (WelcomeEnd) -> Unit, onChoosePersonality: (NoraPersonality) -> Unit, styles: @Composable () -> Unit) {
    var page by rememberSaveable { mutableStateOf(WelcomePage.HELLO) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    // The story was closed before its end: she has a word to say about that.
    var cutShort by rememberSaveable { mutableStateOf(false) }
    val skip = { onEnd(WelcomeEnd.LOOK_AROUND) }
    BackHandler {
        when {
            page == WelcomePage.START -> page = WelcomePage.STORY
            page == WelcomePage.STORY && step > 0 -> step--
            page == WelcomePage.STORY -> page = WelcomePage.WHO
            page == WelcomePage.WHO -> page = WelcomePage.HELLO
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
                pose = NoraPose.HELLO,
                above = { MarkedWordmark(Modifier.padding(bottom = FinoraSpacing.sm)) },
            ) {
                PrimaryButton(stringResource(R.string.guide_welcome_show), { page = WelcomePage.WHO })
                TextAction(stringResource(R.string.guide_welcome_skip), skip, Modifier.align(Alignment.CenterHorizontally))
            }
            WelcomePage.WHO -> PortraitPage(
                title = stringResource(R.string.nora_title),
                text = personalityIntro(),
                pose = NoraPose.HELLO,
                extra = {
                    PersonalityPills(onChoosePersonality)
                    Overline(stringResource(R.string.settings_style), Modifier.padding(top = FinoraSpacing.md))
                    styles()
                },
            ) {
                PrimaryButton(stringResource(R.string.guide_next), { page = WelcomePage.STORY })
                Text(
                    stringResource(R.string.nora_later).tidied(),
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall.forWords(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            WelcomePage.STORY -> GuidePlayer(
                chapter = WelcomeChapter,
                step = step,
                onStep = { step = it },
                doneLabel = stringResource(R.string.guide_next),
                onDone = {
                    cutShort = false
                    page = WelcomePage.START
                },
                onClose = {
                    cutShort = true
                    page = WelcomePage.START
                },
                closeLabel = stringResource(R.string.guide_welcome_skip),
            )
            WelcomePage.START -> PortraitPage(
                title = stringResource(R.string.guide_welcome_start_title),
                text = withRemark(
                    (if (cutShort) NoraLine.LEAVING else NoraLine.START).remark(),
                    stringResource(R.string.guide_welcome_start_text),
                ),
                pose = NoraPose.DONE,
            ) {
                PrimaryButton(stringResource(R.string.accounts_add), { onEnd(WelcomeEnd.ADD_ACCOUNT) })
                SecondaryButton(stringResource(R.string.guide_welcome_restore), { onEnd(WelcomeEnd.RESTORE) }, Modifier.fillMaxWidth())
                TextAction(stringResource(R.string.guide_welcome_look_around), skip, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

/**
 * A page that is Nora herself: her portrait in the arch of the app's icon, what she says, and the [buttons]. The buttons
 * always show; the words scroll above them when the text is very large, and Nora gets the room that is left.
 */
@Composable
private fun PortraitPage(
    title: String,
    text: String,
    pose: NoraPose,
    above: @Composable () -> Unit = {},
    extra: @Composable () -> Unit = {},
    buttons: @Composable ColumnScope.() -> Unit,
) {
    val voice = remember { NoraVoice() }
    val portrait = @Composable { NoraPortrait(pose, Modifier.heightIn(max = PortraitMaxHeight), voice) }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), Alignment.Center) {
        val wide = maxWidth > maxHeight
        Row(Modifier.fillMaxHeight().padding(FinoraSpacing.xl), verticalAlignment = Alignment.CenterVertically) {
            if (wide) Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) { portrait() }
            Column(
                if (wide) Modifier.weight(1f) else Modifier.widthIn(max = PageMaxWidth).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xl),
            ) {
                PortraitAndWords(if (wide) null else portrait, Modifier.weight(1f)) {
                    Words(title, text, voice, above, extra)
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), content = buttons)
            }
        }
    }
}

@Composable
private fun Words(title: String, text: String, voice: NoraVoice, above: @Composable () -> Unit, extra: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        above()
        Text(
            title.tidied(),
            style = MaterialTheme.typography.headlineLarge.forTitle(),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        SpokenText(
            text.tidied(),
            MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center).forWords(),
            voice,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        extra()
    }
}

/** The [words] in the middle of the room, scrolling when they need more of it; the [portrait] above them as large as fits. */
@Composable
private fun PortraitAndWords(portrait: (@Composable () -> Unit)?, modifier: Modifier, words: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        val room = constraints.maxHeight
        Layout(
            contents = listOf(portrait ?: {}, words),
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) { (portraits, texts), constraints ->
            val said = texts.map { it.measure(constraints.copy(minHeight = 0)) }
            val saidHeight = said.sumOf { it.height }
            val gap = FinoraSpacing.xl.roundToPx()
            val left = room - saidHeight - gap
            val her = portraits.firstOrNull()
                ?.takeIf { left >= PortraitMinHeight.roundToPx() }
                ?.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = left))
            val height = saidHeight + if (her != null) her.height + gap else 0
            layout(constraints.maxWidth, maxOf(room, height)) {
                var y = (maxOf(room, height) - height) / 2
                her?.run {
                    placeRelative((constraints.maxWidth - width) / 2, y)
                    y += this.height + gap
                }
                said.forEach { it.placeRelative(0, y) }
            }
        }
    }
}

@Preview(name = "Welcome light", showBackground = true, heightDp = 860)
@Composable
private fun WelcomeLightPreview() = PreviewTheme(dark = false) { GuideWelcome(WelcomeState.SHOWN, {}, {}, styles = {}) }

@Preview(name = "Welcome dark", showBackground = true, heightDp = 860)
@Composable
private fun WelcomeDarkPreview() = PreviewTheme(dark = true) { GuideWelcome(WelcomeState.SHOWN, {}, {}, styles = {}) }
