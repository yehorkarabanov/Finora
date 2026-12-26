package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.layout.PillFlow
import com.yehor.finora.designsystem.component.list.HeaderAction
import com.yehor.finora.designsystem.component.list.TitleRow
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.PartyShare
import com.yehor.finora.domain.event.isEverybody
import com.yehor.finora.domain.event.parties
import com.yehor.finora.ui.operations.NamedPart
import com.yehor.finora.ui.operations.partText

/** One person who may have a part in a purchase, as a pill. */
@Immutable
internal data class PartyPill(val person: AvatarPerson, val label: String, val takesPart: Boolean, val modifier: Modifier = Modifier, val onClick: () -> Unit)

/**
 * "For whom": a pill per person, and a tap takes somebody in or out. Under them stands a [note] ("60 each"), with
 * [action] at its end when there is more to set than who.
 */
@Composable
internal fun PartyPills(pills: List<PartyPill>, note: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        PillFlow {
            pills.forEach { pill -> FilterPill(pill.label, pill.takesPart, pill.onClick, pill.modifier, person = pill.person) }
        }
        TitleRow(title = { Text(note, it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }) {
            action?.invoke()
        }
    }
}

/**
 * Who shares [purchase], which isn't split yet. While everybody who takes part gets the same, a tap on a pill changes who
 * they are ([onToggle], null is me); once shares were set one by one the pills show them, and a tap opens them instead of
 * throwing them away ([onShares]).
 */
@Composable
internal fun PurchaseParties(
    purchase: EventPurchase,
    parties: List<PartyShare>,
    isSimple: Boolean,
    onToggle: (EventPerson?) -> Unit,
    onShares: () -> Unit,
    modifier: Modifier = Modifier,
    pillModifier: (EventPerson?) -> Modifier = { Modifier },
) {
    val me = stringResource(R.string.split_me)
    PartyPills(
        pills = parties.map { party ->
            val name = party.person?.name ?: me
            val share = party.share
            PartyPill(
                person = avatarOf(party.person),
                label = if (isSimple || share == null) name else partText(NamedPart(name, share)),
                takesPart = party.takesPart,
                modifier = pillModifier(party.person),
                onClick = { if (isSimple) onToggle(party.person) else onShares() },
            )
        },
        note = partiesNote(purchase, parties, isSimple),
        modifier = modifier,
        action = { HeaderAction(stringResource(R.string.event_exact_shares), onShares) },
    )
}

/** "60.00 zł each", "only mine", or my share when they differ. */
@Composable
private fun partiesNote(purchase: EventPurchase, parties: List<PartyShare>, isSimple: Boolean): String {
    val shares = parties.mapNotNull { it.share }
    val mine = parties.first { it.person == null }.share
    return when {
        shares.size == 1 -> purchase.payer?.let { stringResource(R.string.event_only_person, it.name) } ?: stringResource(R.string.event_only_mine)
        // The payer's share may be a few hundredths larger, by what the rounding leaves.
        isSimple -> stringResource(R.string.event_each, shares.minBy { it.amountMinor }.format())
        mine == null -> stringResource(R.string.split_my_share_value, purchase.total.let { it - it }.format())
        else -> stringResource(R.string.split_my_share_value, mine.format())
    }
}

/** "for 3 of 5" for a row, once somebody was left out; null while it is for everybody. */
@Composable
internal fun EventPurchase.plannedText(people: List<EventPerson>): String? {
    if (plan == null || isSplit) return null
    val parties = parties(people)
    if (parties.isEverybody()) return null
    return stringResource(R.string.event_planned_count, parties.count { it.takesPart }, parties.size)
}

// ---- Previews ----

@Composable
private fun PurchasePartiesPreview(dark: Boolean) = PreviewTheme(dark) {
    val purchase = previewEvent().purchases.first()
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        PurchaseParties(purchase, purchase.parties(previewPeople), isSimple = true, {}, {}, Modifier.padding(FinoraSpacing.lg))
    }
}

@Preview(name = "For whom · light", widthDp = 380)
@Composable
private fun PurchasePartiesLightPreview() = PurchasePartiesPreview(false)

@Preview(name = "For whom · dark", widthDp = 380)
@Composable
private fun PurchasePartiesDarkPreview() = PurchasePartiesPreview(true)
