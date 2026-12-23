package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPersonDraft
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountSearchColumn
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.common.SelectedMark

/**
 * Someone who can be chosen for an event: one of its people, an existing debt, or a name typed just now. [account] is
 * what the app's pickers show, with an id of its own kind for each of the three; [draft] is what a save needs.
 */
data class EventCandidate(val account: Account, val draft: EventPersonDraft) {
    val id: Long get() = account.id
    val name: String get() = account.name
    val inEvent: Boolean get() = draft.id != null
}

/** The event's [people] in their order, then the [debts] of others, then those who were [typed]. */
internal fun eventCandidates(people: List<EventPerson>, debts: List<Account>, typed: List<NewDebt>, currency: Currency): List<EventCandidate> {
    val linked = people.mapNotNull { it.account?.id }.toSet()
    return people.map { person ->
        val standIn = EventParty.standIn(person, person.account?.currency ?: currency).let { it.copy(icon = person.account?.icon ?: it.icon) }
        EventCandidate(standIn, person.toDraft())
    } + debts.filter { it.type == AccountType.DEBT && it.status == AccountStatus.ACTIVE && it.id !in linked }.map { debt ->
        EventCandidate(debt, EventPersonDraft(null, debt.name, debt.color ?: ColorPalette.ACCOUNT_DEFAULT, debt.id))
    } + typed.map { EventCandidate(it.toAccount(), EventPersonDraft(null, it.name, it.color, null)) }
}

internal fun EventPerson.toDraft() = EventPersonDraft(id, name, color ?: ColorPalette.ACCOUNT_DEFAULT, account?.id)

/** These candidates for a picker. */
internal fun List<EventCandidate>.pickable(): List<PickableAccount> = map { PickableAccount(it.account, isArchivedOriginal = false) }

/** [AccountPickerData] that lists only the event's own people; everybody else is found by typing. */
internal fun AccountPickerData.listingOnly(shown: Set<Long>, all: List<EventCandidate>): AccountPickerData =
    AccountPickerData(layout.copy(settledIds = all.map { it.id }.toSet() - shown), usage, recentCurrencies, names)

/** "PLN", or that there is no debt yet. */
@Composable
private fun EventCandidate.subtitle(): String =
    if (draft.accountId == null) stringResource(R.string.event_person_only_name) else account.currency.code

/** Ticks who takes part. [busy] people can't be left out: a purchase needs them. */
@Composable
internal fun EventPeopleSheet(
    candidates: List<EventCandidate>,
    selected: List<Long>,
    busy: Set<Long>,
    data: AccountPickerData,
    currency: Currency,
    onToggle: (Long) -> Unit,
    onAdd: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.event_people))
        val byId = remember(candidates) { candidates.associateBy { it.id } }
        AccountSearchColumn(
            accounts = candidates.pickable(),
            data = data,
            selectedId = null,
            newDebt = NewDebtOption(currency, onlyName = true) { name, _ -> onAdd(name) },
            modifier = Modifier.weight(1f, fill = false),
        ) { item, _ ->
            val candidate = byId.getValue(item.account.id)
            SelectableRow(
                title = candidate.name,
                selected = candidate.id in selected,
                onClick = { onToggle(candidate.id) },
                icon = { IconBadge(candidate.account.icon, candidate.account.color, ColorPalette.ACCOUNT_DEFAULT) },
                subtitle = candidate.subtitle(),
                locked = candidate.id in busy,
                disabledReason = stringResource(R.string.event_person_busy),
            )
        }
        PrimaryButton(
            stringResource(R.string.transaction_form_tags_done),
            onDismiss,
            Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.lg),
        )
    }
}

/** Chooses one person: who paid, or whom an unknown name means. The event's people are listed, others are found by typing. */
@Composable
internal fun EventPersonSheet(
    title: String,
    candidates: List<EventCandidate>,
    selectedId: Long?,
    data: AccountPickerData,
    currency: Currency,
    onSelect: (Long) -> Unit,
    onAdd: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(title)
        val byId = remember(candidates) { candidates.associateBy { it.id } }
        val listed = candidates.filter { it.inEvent || it.id == EventParty.ME || it.id == selectedId || it.id < 0 }.map { it.id }.toSet()
        AccountSearchColumn(
            accounts = candidates.pickable(),
            data = data.listingOnly(listed, candidates),
            selectedId = selectedId,
            newDebt = NewDebtOption(currency, onlyName = true) { name, _ -> onAdd(name) },
            modifier = Modifier.padding(bottom = FinoraSpacing.lg),
        ) { item, _ ->
            val candidate = byId.getValue(item.account.id)
            val isSelected = candidate.id == selectedId
            ListRow(
                icon = { IconBadge(candidate.account.icon, candidate.account.color, ColorPalette.ACCOUNT_DEFAULT) },
                title = candidate.name,
                subtitle = if (candidate.id == EventParty.ME) null else candidate.subtitle(),
                trailing = { if (isSelected) SelectedMark() },
                onClick = { onSelect(candidate.id) },
                modifier = Modifier.semantics { this.selected = isSelected },
            )
        }
    }
}
