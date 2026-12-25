package com.yehor.finora.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.guide.LocalNoraPersonality
import com.yehor.finora.designsystem.component.guide.NoraAvatar
import com.yehor.finora.designsystem.component.guide.NoraPortrait
import com.yehor.finora.designsystem.component.guide.NoraPose
import com.yehor.finora.designsystem.component.guide.SpokenText
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.guide.NoraPersonality

/** Nora in the sheet that changes her: the names and what she says need the rest of it. */
private val SheetPortraitHeight = 220.dp

/** One pill per personality. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonalityPills(onChoose: (NoraPersonality) -> Unit, modifier: Modifier = Modifier) {
    val chosen = LocalNoraPersonality.current
    FlowRow(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm, Alignment.CenterHorizontally),
    ) {
        NoraPersonality.entries.forEach { personality ->
            val isChosen = personality == chosen
            FilterPill(
                stringResource(personality.nameRes),
                active = isChosen,
                onClick = { onChoose(personality) },
                modifier = Modifier.semantics { selected = isChosen },
            )
        }
    }
}

/** What the chosen Nora says for herself. */
@Composable
internal fun personalityIntro(): String =
    stringResource(NoraLine.PICK.textFor(LocalNoraPersonality.current) ?: R.string.nora_classic_pick)

/** The row in the guide that leads to [PersonalitySheet]. */
@Composable
internal fun PersonalityRow(onChoose: (NoraPersonality) -> Unit) {
    var open by remember { mutableStateOf(false) }
    GroupedCard(Modifier.fillMaxWidth()) {
        ListRow(
            icon = { NoraAvatar() },
            title = stringResource(R.string.nora_row),
            subtitle = stringResource(LocalNoraPersonality.current.nameRes),
            trailing = { Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            onClick = { open = true },
        )
    }
    if (open) PersonalitySheet(onChoose, onDismiss = { open = false })
}

/** Changes who Nora is. She changes at once, so the reader sees and hears whom they are getting. */
@Composable
private fun PersonalitySheet(onChoose: (NoraPersonality) -> Unit, onDismiss: () -> Unit) {
    var speaking by remember { mutableStateOf(true) }
    FinoraSheet(onDismiss) {
        SheetHeader(stringResource(R.string.nora_title))
        Column(
            Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
        ) {
            NoraPortrait(NoraPose.HELLO, Modifier.heightIn(max = SheetPortraitHeight), speaking)
            SpokenText(
                personalityIntro(),
                MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                onSpoken = { speaking = false },
            )
            PersonalityPills(onChoose = { speaking = true; onChoose(it) })
            PrimaryButton(stringResource(R.string.guide_done), onDismiss)
        }
    }
}
