package com.yehor.finora.ui.guide

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.guide.NoraAvatar
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.widget.ActionPill
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.GuideCard
import com.yehor.finora.domain.guide.GuideTopic

/** Where a card on Home can lead. */
class GuideCardActions(
    val onAddExpense: () -> Unit,
    val onOpenGuide: () -> Unit,
    val onOpenTopic: (GuideTopic) -> Unit,
)

/**
 * What Home shows of the guide for [card]: Nora's card with the gap to what follows, or, without an account, a line that
 * leads to the guide. It opens and closes in place.
 */
@Composable
internal fun GuideHomeSlot(card: GuideCard?, actions: GuideCardActions, onClose: (GuideCard) -> Unit) {
    if (card == GuideCard.NO_ACCOUNT) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { TextAction(stringResource(R.string.guide_home_empty), actions.onOpenGuide) }
        return
    }
    val reduceMotion = rememberReduceMotion()
    // The card that is leaving keeps its words until it is gone.
    var last by remember { mutableStateOf(card) }
    if (card != null) last = card
    AnimatedVisibility(card != null, enter = FinoraMotion.expandIn(reduceMotion), exit = FinoraMotion.collapseOut(reduceMotion)) {
        last?.let { GuideHomeCard(it, actions, onClose, Modifier.padding(bottom = FinoraSpacing.md)) }
    }
}

/** Marks the row below when the guide itself draws the More sheet, so its marker can find the row. */
internal val LocalGuideRowMark = compositionLocalOf<Modifier> { Modifier }

/** The guide's row in the More sheet: Nora's face instead of an icon. */
@Composable
internal fun GuideMoreRow(onClick: () -> Unit) {
    ListRow(
        icon = { NoraAvatar() },
        title = stringResource(R.string.guide_title),
        subtitle = stringResource(R.string.guide_more_subtitle),
        trailing = { Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = LocalGuideRowMark.current,
        onClick = onClick,
        role = Role.Button,
    )
}

/** The same row as a pill, for the look with widgets. */
@Composable
internal fun GuideMorePill(onClick: () -> Unit) =
    ActionPill({ NoraAvatar() }, stringResource(R.string.guide_title), onClick, LocalGuideRowMark.current, primary = false)

/** Nora's card on Home: one thing at a time, with one button and a way to be rid of it for good. */
@Composable
internal fun GuideHomeCard(card: GuideCard, actions: GuideCardActions, onClose: (GuideCard) -> Unit, modifier: Modifier = Modifier) {
    val words = card.words()
    GroupedCard(modifier.fillMaxWidth()) {
        NoraSuggestion(
            title = stringResource(words.title),
            text = card.says(stringResource(words.text)),
            closeLabel = stringResource(R.string.guide_card_close),
            onClose = { onClose(card) },
        ) {
            SoftButton(stringResource(words.button), {
                val topic = card.topic
                when {
                    topic != null -> actions.onOpenTopic(topic)
                    card == GuideCard.FIRST_EXPENSE -> actions.onAddExpense()
                    else -> actions.onOpenGuide()
                }
            })
        }
    }
}

/** What is on a card with a suggestion of Nora's: her face, her words and a cross, the [buttons] below at the end. */
@Composable
internal fun NoraSuggestion(title: String, text: String, closeLabel: String, onClose: () -> Unit, buttons: @Composable FlowRowScope.() -> Unit) {
    Column(Modifier.padding(start = FinoraSpacing.md, top = FinoraSpacing.md, bottom = FinoraSpacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            NoraAvatar(size = FinoraSize.badgeLg)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                Text(
                    title.tidied(),
                    style = MaterialTheme.typography.titleMedium.forTitle(),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(text.tidied(), style = MaterialTheme.typography.bodyMedium.forWords(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RoundIconButton(
                AppIcons.Close,
                closeLabel,
                onClose,
                // The cross itself lines up with the title, not its larger touch target.
                Modifier.offset(y = -FinoraSpacing.md),
                contained = false,
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(end = FinoraSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs, Alignment.End),
            itemVerticalAlignment = Alignment.CenterVertically,
            content = buttons,
        )
    }
}

/**
 * What Nora says on the card. Where the button says enough, a personality speaks for itself. The tips keep their [words],
 * which carry the news. The introduction is for people who have not met her, let alone chosen a personality.
 */
@Composable
private fun GuideCard.says(words: String): String = when (this) {
    GuideCard.FIRST_EXPENSE -> NoraLine.EXPENSE.remark() ?: words
    GuideCard.SEE_MORE -> NoraLine.FIRST_EXPENSE.remark() ?: words
    GuideCard.TIP_DEBTS -> withRemark(NoraLine.TIP_DEBTS.remark(), words)
    GuideCard.TIP_GESTURES -> withRemark(NoraLine.TIP_GESTURES.remark(), words)
    GuideCard.NO_ACCOUNT, GuideCard.INTRO -> words
}

private class CardWords(@StringRes val title: Int, @StringRes val text: Int, @StringRes val button: Int)

private fun GuideCard.words(): CardWords = when (this) {
    GuideCard.NO_ACCOUNT -> error("A line, not a card")
    GuideCard.FIRST_EXPENSE -> CardWords(R.string.guide_card_expense_title, R.string.guide_card_expense_text, R.string.guide_try_add_expense)
    GuideCard.SEE_MORE -> CardWords(R.string.guide_card_more_title, R.string.guide_card_more_text, R.string.guide_card_open)
    GuideCard.INTRO -> CardWords(R.string.guide_card_intro_title, R.string.guide_card_intro_text, R.string.guide_card_open)
    GuideCard.TIP_DEBTS -> CardWords(R.string.guide_card_debts_title, R.string.guide_card_debts_text, R.string.guide_card_show)
    GuideCard.TIP_GESTURES -> CardWords(R.string.guide_card_gestures_title, R.string.guide_card_gestures_text, R.string.guide_card_show)
}

@Composable
private fun GuideHomeCardPreviews(dark: Boolean) = PreviewTheme(dark) {
    Column(Modifier.padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        (GuideCard.entries - GuideCard.NO_ACCOUNT).forEach { GuideHomeCard(it, GuideCardActions({}, {}, {}), {}) }
    }
}

@Preview(name = "Guide cards light", showBackground = true)
@Composable
internal fun GuideHomeCardLightPreview() = GuideHomeCardPreviews(dark = false)

@Preview(name = "Guide cards dark", showBackground = true, backgroundColor = 0xFF121314)
@Composable
private fun GuideHomeCardDarkPreview() = GuideHomeCardPreviews(dark = true)
