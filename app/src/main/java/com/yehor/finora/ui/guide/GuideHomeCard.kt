package com.yehor.finora.ui.guide

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.guide.NoraAvatar
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.icon.AppIcons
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

/** Nora's card on Home: one thing at a time, with one button and a way to be rid of it for good. */
@Composable
internal fun GuideHomeCard(card: GuideCard, actions: GuideCardActions, onClose: (GuideCard) -> Unit, modifier: Modifier = Modifier) {
    val words = card.words()
    GroupedCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = FinoraSpacing.md, top = FinoraSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            NoraAvatar(size = FinoraSize.badgeLg)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                Text(
                    stringResource(words.title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(words.text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SoftButton(stringResource(words.button), {
                    val topic = card.topic
                    when {
                        topic != null -> actions.onOpenTopic(topic)
                        card == GuideCard.FIRST_EXPENSE -> actions.onAddExpense()
                        else -> actions.onOpenGuide()
                    }
                }, Modifier.padding(bottom = FinoraSpacing.xs))
            }
            RoundIconButton(
                AppIcons.Close,
                stringResource(R.string.guide_card_close),
                { onClose(card) },
                // The cross itself lines up with the title, not its larger touch target.
                Modifier.offset(y = -FinoraSpacing.md),
                contained = false,
            )
        }
    }
}

private class CardWords(@StringRes val title: Int, @StringRes val text: Int, @StringRes val button: Int)

private fun GuideCard.words(): CardWords = when (this) {
    GuideCard.FIRST_EXPENSE -> CardWords(R.string.guide_card_expense_title, R.string.guide_card_expense_text, R.string.guide_try_add_expense)
    GuideCard.SEE_MORE -> CardWords(R.string.guide_card_more_title, R.string.guide_card_more_text, R.string.guide_card_open)
    GuideCard.INTRO -> CardWords(R.string.guide_card_intro_title, R.string.guide_card_intro_text, R.string.guide_card_open)
    GuideCard.TIP_DEBTS -> CardWords(R.string.guide_card_debts_title, R.string.guide_card_debts_text, R.string.guide_card_show)
    GuideCard.TIP_GESTURES -> CardWords(R.string.guide_card_gestures_title, R.string.guide_card_gestures_text, R.string.guide_card_show)
    GuideCard.TIP_BACKUP -> CardWords(R.string.guide_card_backup_title, R.string.guide_card_backup_text, R.string.guide_card_show)
}

@Composable
private fun GuideHomeCardPreviews(dark: Boolean) = PreviewTheme(dark) {
    Column(Modifier.padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        GuideCard.entries.forEach { GuideHomeCard(it, GuideCardActions({}, {}, {}), {}) }
    }
}

@Preview(name = "Guide cards light", showBackground = true)
@Composable
private fun GuideHomeCardLightPreview() = GuideHomeCardPreviews(dark = false)

@Preview(name = "Guide cards dark", showBackground = true, backgroundColor = 0xFF121314)
@Composable
private fun GuideHomeCardDarkPreview() = GuideHomeCardPreviews(dark = true)
