package com.yehor.finora.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SoftButton
import com.yehor.finora.designsystem.component.guide.NoraAvatar
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.guide.FirstStep
import com.yehor.finora.domain.guide.GuideCard
import com.yehor.finora.domain.guide.GuideTopic

/** Where a card on Home can lead. */
class GuideCardActions(
    val onAddAccount: () -> Unit,
    val onAddExpense: () -> Unit,
    val onOpenGuide: () -> Unit,
    val onOpenTopic: (GuideTopic) -> Unit,
)

/** Nora's card on Home: the first steps for somebody new, later one tip at a time. It can always be closed for good. */
@Composable
internal fun GuideHomeCard(shown: HomeGuideCard, actions: GuideCardActions, onClose: (GuideCard) -> Unit, modifier: Modifier = Modifier) {
    val card = shown.card
    GroupedCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = FinoraSpacing.md, top = FinoraSpacing.md, end = FinoraSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        ) {
            NoraAvatar(size = FinoraSize.badgeLg)
            Column(
                Modifier.weight(1f).align(Alignment.CenterVertically),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            ) {
                Text(
                    stringResource(card.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(card.textRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RoundIconButton(AppIcons.Close, stringResource(R.string.guide_card_close), { onClose(card) }, contained = false)
        }
        if (card == GuideCard.FIRST_STEPS) {
            Steps(shown.doneSteps, actions, Modifier.padding(top = FinoraSpacing.sm))
        } else {
            SoftButton(
                stringResource(R.string.guide_card_show),
                onClick = { card.topic?.let(actions.onOpenTopic) ?: actions.onOpenGuide() },
                // In line with the words, past the portrait.
                Modifier.padding(start = FinoraSpacing.md + FinoraSize.badgeLg + FinoraSpacing.md, top = FinoraSpacing.xs, bottom = FinoraSpacing.sm),
            )
        }
    }
}

@Composable
private fun Steps(done: Set<FirstStep>, actions: GuideCardActions, modifier: Modifier = Modifier) {
    Column(modifier) {
        FirstStep.entries.forEachIndexed { index, step ->
            if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
            val (title, icon, onClick) = when (step) {
                FirstStep.ACCOUNT -> Triple(R.string.guide_first_account, AppIcons.Account, actions.onAddAccount)
                FirstStep.OPERATION -> Triple(R.string.guide_first_operation, AppIcons.Expense, actions.onAddExpense)
                FirstStep.GUIDE -> Triple(R.string.guide_first_guide, AppIcons.Idea, actions.onOpenGuide)
            }
            StepRow(stringResource(title), icon, step in done, onClick)
        }
    }
}

@Composable
private fun StepRow(title: String, icon: ImageVector, done: Boolean, onClick: () -> Unit) {
    val doneLabel = stringResource(R.string.guide_first_done, title)
    ListRow(
        icon = {
            RoundIcon(
                if (done) AppIcons.Check else icon,
                if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        },
        title = title,
        subtitle = null,
        trailing = {
            if (!done) Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        modifier = if (done) Modifier.semantics(mergeDescendants = true) { contentDescription = doneLabel } else Modifier,
        onClick = if (done) null else onClick,
        titleColor = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
}

private val GuideCard.titleRes: Int
    get() = when (this) {
        GuideCard.FIRST_STEPS -> R.string.guide_card_first_title
        GuideCard.INTRO -> R.string.guide_card_intro_title
        GuideCard.TIP_DEBTS -> R.string.guide_card_debts_title
        GuideCard.TIP_GESTURES -> R.string.guide_card_gestures_title
        GuideCard.TIP_BACKUP -> R.string.guide_card_backup_title
    }

private val GuideCard.textRes: Int
    get() = when (this) {
        GuideCard.FIRST_STEPS -> R.string.guide_card_first_text
        GuideCard.INTRO -> R.string.guide_card_intro_text
        GuideCard.TIP_DEBTS -> R.string.guide_card_debts_text
        GuideCard.TIP_GESTURES -> R.string.guide_card_gestures_text
        GuideCard.TIP_BACKUP -> R.string.guide_card_backup_text
    }

@Composable
private fun GuideHomeCardPreviews(dark: Boolean) = PreviewTheme(dark) {
    val none = GuideCardActions({}, {}, {}, {})
    Column(Modifier.padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        GuideHomeCard(HomeGuideCard(GuideCard.FIRST_STEPS, setOf(FirstStep.ACCOUNT)), none, {})
        GuideHomeCard(HomeGuideCard(GuideCard.TIP_DEBTS), none, {})
    }
}

@Preview(name = "Guide card light", showBackground = true)
@Composable
private fun GuideHomeCardLightPreview() = GuideHomeCardPreviews(dark = false)

@Preview(name = "Guide card dark", showBackground = true)
@Composable
private fun GuideHomeCardDarkPreview() = GuideHomeCardPreviews(dark = true)
