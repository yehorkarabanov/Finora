package com.yehor.finora.ui.guide

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.guide.Nora
import com.yehor.finora.designsystem.component.guide.NoraVoice
import com.yehor.finora.designsystem.component.guide.SpeechBubble
import com.yehor.finora.designsystem.component.guide.SpokenText
import com.yehor.finora.designsystem.component.guide.StoryProgress
import com.yehor.finora.designsystem.component.guide.phoneFrameWidth
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.gesture.horizontalSwipe
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideStage
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.rememberGuideScene

/** The player keeps a phone's proportions on a tablet or a folded-out screen. */
private val PlayerMaxWidth = 480.dp

/** Nora beside the phone: wide enough to read her face, narrow enough to leave the phone its room. */
private val NoraWidth = 196.dp

/** Her elbow is out of the picture, so that only a hand reaches over the phone's edge. */
private val NoraOffscreen = (-22).dp

/** On a low screen (landscape, split screen) the phone stands beside the text instead of above it. */
private val SideBySideBelow = 520.dp

/** Below this the picture would only be a smudge: large text on a small phone leaves room for Nora alone. */
private val StageMinHeight = 140.dp

/** "Next" beside the button to try it: a short word next to a longer one. */
private const val NEXT_BESIDE_TRY = 0.7f

/** The words never take more than this part of the height; past it they scroll. */
private const val WORDS_MAX = 0.62f

/**
 * Plays [chapter]: the phone with its scene, Nora in front of it, and what she says. The reader moves on with the
 * button, a tap on the picture's right half or a swipe, and back the same way; nothing moves on by itself.
 *
 * [doneLabel] and [onDone] end the last step; [action] is offered beside them as a way to try the thing at once.
 */
@Composable
internal fun GuidePlayer(
    chapter: GuideChapter,
    step: Int,
    onStep: (Int) -> Unit,
    doneLabel: String,
    onDone: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    closeLabel: String = stringResource(R.string.guide_close),
    action: GuideAction? = null,
    onAction: (GuideAction) -> Unit = {},
) {
    val last = chapter.steps.lastIndex
    val next = { if (step < last) onStep(step + 1) else onDone() }
    val previous = { if (step > 0) onStep(step - 1) }
    val voice = remember { NoraVoice() }
    var skipped by remember(chapter, step) { mutableStateOf(false) }

    BoxWithConstraints(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), Alignment.TopCenter) {
        val stage: @Composable (Modifier, Boolean) -> Unit = { stageModifier, atEnd ->
            Stage(
                chapter = chapter,
                step = step,
                voice = voice,
                phoneAtEnd = atEnd,
                onPrevious = previous,
                onNext = next,
                modifier = stageModifier,
            )
        }
        val words: @Composable (Dp, Boolean) -> Unit = { maxHeight, below ->
            Words(
                chapter = chapter,
                step = step,
                voice = voice,
                skipped = skipped,
                onSkip = { skipped = true },
                maxHeight = maxHeight,
                belowNora = below,
            )
        }
        val buttons: @Composable () -> Unit = {
            val offered = action.takeIf { step == last }
            // Side by side the two labels would break into pieces at a large font scale.
            val stacked = isLargeText()
            Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                if (offered != null && stacked) TryButton(offered, onAction, Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                    RoundIconButton(AppIcons.Previous, stringResource(R.string.guide_previous), previous, enabled = step > 0)
                    if (offered != null && !stacked) TryButton(offered, onAction, Modifier.weight(1f))
                    PrimaryButton(
                        if (step < last) stringResource(R.string.guide_next) else doneLabel,
                        next,
                        Modifier.weight(if (offered != null && !stacked) NEXT_BESIDE_TRY else 1f),
                    )
                }
            }
        }
        val header: @Composable () -> Unit = {
            Row(
                Modifier.padding(start = FinoraSpacing.xl, end = FinoraSpacing.md, top = FinoraSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                    Overline(stringResource(chapter.title), heading = true)
                    StoryProgress(
                        steps = chapter.steps.size,
                        step = step,
                        description = stringResource(R.string.guide_step_of, step + 1, chapter.steps.size),
                    )
                }
                RoundIconButton(AppIcons.Close, closeLabel, onClose)
            }
        }

        if (maxHeight < SideBySideBelow && maxWidth > maxHeight) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                header()
                Row(Modifier.fillMaxSize()) {
                    stage(Modifier.weight(1f).fillMaxHeight(), false)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(end = FinoraSpacing.xl, bottom = FinoraSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg, Alignment.Bottom),
                    ) {
                        Box(Modifier.weight(1f, fill = false)) { words(this@BoxWithConstraints.maxHeight, false) }
                        buttons()
                    }
                }
            }
        } else {
            val wordsMax = this.maxHeight * WORDS_MAX
            Column(Modifier.fillMaxHeight().widthIn(max = PlayerMaxWidth), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                header()
                stage(Modifier.weight(1f).fillMaxWidth(), true)
                Column(
                    Modifier.padding(start = FinoraSpacing.xl, end = FinoraSpacing.xl, bottom = FinoraSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
                ) {
                    words(wordsMax, true)
                    buttons()
                }
            }
        }
    }
}

/** The phone and Nora, who stands in front of its corner and leans on the bubble below. */
@Composable
private fun Stage(
    chapter: GuideChapter,
    step: Int,
    voice: NoraVoice,
    phoneAtEnd: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scene = rememberGuideScene(chapter, step)
    val currentPrevious by rememberUpdatedState(onPrevious)
    val currentNext by rememberUpdatedState(onNext)
    BoxWithConstraints(
        modifier
            .horizontalSwipe(onPrevious = onPrevious, onNext = onNext, enabled = true, hasPrevious = step > 0)
            .pointerInput(Unit) {
                detectTapGestures { if (it.x < size.width / 3) currentPrevious() else currentNext() }
            },
    ) {
        val showsPhone = maxHeight >= StageMinHeight
        if (showsPhone) {
            GuideStage(
                chapter,
                scene,
                description = null,
                Modifier
                    .align(if (phoneAtEnd) Alignment.CenterEnd else Alignment.Center)
                    .padding(end = if (phoneAtEnd) FinoraSpacing.xl else 0.dp)
                    .width(minOf(phoneFrameWidth(maxHeight), maxWidth - FinoraSpacing.xl * 2))
                    .fillMaxHeight(),
            )
        }
        Nora(
            poseFor(chapter.topic, step, chapter.steps[step].mood),
            voice = voice,
            // The bubble has a margin, so her cut edge would show beside it.
            fades = true,
            modifier = Modifier
                .align(Alignment.BottomStart)
                // Her flat lower edge goes behind the bubble, past the gap and the tail.
                .offset(x = if (showsPhone) NoraOffscreen else FinoraSpacing.xl, y = FinoraSpacing.xl)
                .then(if (showsPhone) Modifier.width(NoraWidth) else Modifier.height(maxHeight)),
        )
    }
}

/**
 * The bubble. Every step's words are laid out in it, the current ones on top, so it has the height of the longest
 * step and the phone above never changes size from one step to the next.
 */
@Composable
private fun Words(
    chapter: GuideChapter,
    step: Int,
    voice: NoraVoice,
    skipped: Boolean,
    onSkip: () -> Unit,
    maxHeight: Dp,
    belowNora: Boolean,
) {
    val currentOnSkip by rememberUpdatedState(onSkip)
    SpeechBubble(
        Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { currentOnSkip() } },
        tailAt = if (belowNora) FinoraSpacing.huge else null,
    ) {
        val remarks = chapterRemarks(chapter.topic)
        val scroll = rememberScrollState()
        LaunchedEffect(step) { scroll.scrollTo(0) }
        Box(Modifier.heightIn(max = maxHeight).verticalScroll(scroll)) {
            chapter.steps.forEachIndexed { index, reserved ->
                if (index != step) StepWords(reserved, remarks.getOrNull(index), voice = null)
            }
            StepWords(chapter.steps[step], remarks.getOrNull(step), voice, skipped)
        }
    }
}

@Composable
private fun TryButton(action: GuideAction, onAction: (GuideAction) -> Unit, modifier: Modifier) =
    SecondaryButton(stringResource(action.label), { onAction(action) }, modifier)

/** The words of a step. Without a [voice] nobody says them: they only take their room, unseen. */
@Composable
private fun StepWords(step: GuideStep, remark: String?, voice: NoraVoice?, skipped: Boolean = false) {
    val title = stringResource(step.title).tidied()
    val text = withRemark(remark, step.words()).tidied()
    val style = MaterialTheme.typography.bodyMedium.forWords()
    Column(
        if (voice != null) Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite } else Modifier.clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge.forTitle(),
            color = if (voice != null) MaterialTheme.colorScheme.onSurface else Color.Transparent,
            modifier = Modifier.semantics { heading() },
        )
        if (voice != null) {
            SpokenText(
                text,
                style,
                voice,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                skipped = skipped,
            )
        } else {
            Text(text, style = style, color = Color.Transparent)
        }
    }
}
