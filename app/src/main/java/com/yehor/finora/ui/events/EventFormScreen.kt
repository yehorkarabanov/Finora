package com.yehor.finora.ui.events

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.AddFace
import com.yehor.finora.designsystem.component.display.AvatarStack
import com.yehor.finora.designsystem.component.display.FaceGrid
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.display.PersonFace
import com.yehor.finora.designsystem.component.input.FormTextRow
import com.yehor.finora.designsystem.component.input.InlineTextField
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.ChipsRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowChip
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.ui.analytics.InRussian
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.DiscardChangesAlert
import com.yehor.finora.ui.common.FieldNote
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.avatar
import com.yehor.finora.ui.common.errorOutline
import com.yehor.finora.ui.common.rememberCloseGuard

/** A new event, or an event's name and people. [onSaved] gets the event's id. */
@Composable
fun EventFormScreen(onBack: () -> Unit, onSaved: (Long) -> Unit, viewModel: EventFormViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedId) { state.savedId?.let(onSaved) }
    val guard = rememberCloseGuard()
    val requestClose = { if (guard.request(state.hasUnsavedChanges)) onBack() }
    BackHandler { requestClose() }
    var pickPeople by rememberSaveable { mutableStateOf(false) }

    EventFormContent(
        state, requestClose, viewModel::onName, viewModel::onToggle,
        onPickPeople = { pickPeople = true },
        onSave = viewModel::save,
        onSamePeople = viewModel::onSamePeople,
    )

    if (pickPeople) {
        EventPeopleSheet(
            candidates = state.candidates,
            selected = state.input.people,
            busy = state.busy,
            data = state.pickerData,
            currency = state.currency,
            onToggle = viewModel::onToggle,
            onAdd = viewModel::onAdd,
            onDismiss = { pickPeople = false },
        )
    }
    DiscardChangesAlert(guard, onDiscard = onBack)
}

@Composable
internal fun EventFormContent(
    state: EventFormUiState,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onRemovePerson: (Long) -> Unit,
    onPickPeople: () -> Unit,
    onSave: () -> Unit,
    onSamePeople: () -> Unit = {},
) {
    FormScreen(
        title = stringResource(if (state.isEdit) R.string.event_edit else R.string.event_new),
        onBack = onBack,
        bottomBar = {
            FormCtaBar(
                label = stringResource(
                    when {
                        state.nameMissing -> R.string.event_cta_name_missing
                        state.isEdit -> R.string.transaction_form_cta_save
                        else -> R.string.event_cta_create
                    },
                ),
                enabled = state.canSave,
                onClick = onSave,
            )
        },
    ) { EventFormFields(state, onName, onRemovePerson, onPickPeople, onSamePeople) }
}

/** The form without its bars. [peopleModifier] is for the guide's marker. */
@Composable
internal fun EventFormFields(
    state: EventFormUiState,
    onName: (String) -> Unit,
    onRemovePerson: (Long) -> Unit,
    onPickPeople: () -> Unit,
    onSamePeople: () -> Unit,
    modifier: Modifier = Modifier,
    peopleModifier: Modifier = Modifier,
) {
    if (eventsInWidgets) return EventFormWidgets(state, onName, onPickPeople, onSamePeople, modifier, peopleModifier)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg)) {
        GroupedCard(Modifier.fillMaxWidth().errorOutline(state.nameTooLong)) {
            FormTextRow(
                icon = { RoundIcon(AppIcons.Event, MaterialTheme.colorScheme.primary) },
                label = stringResource(R.string.event_name),
                value = state.input.name,
                onValueChange = onName,
                hint = stringResource(R.string.event_name_hint),
                notes = { if (state.nameTooLong) FieldNote(stringResource(R.string.event_name_long), isError = true) },
            )
        }
        GroupedCard(peopleModifier.fillMaxWidth()) {
            val remove = stringResource(R.string.action_remove)
            ChipsRow(
                icon = AppIcons.People,
                title = stringResource(R.string.event_people),
                emptyText = stringResource(R.string.event_people_empty),
                chips = state.selected.map { person ->
                    RowChip(
                        label = person.name,
                        removeLabel = "$remove ${person.name}",
                        // The sheet says why someone who paid can't be removed.
                        onRemove = { if (person.id in state.busy) onPickPeople() else onRemovePerson(person.id) },
                        color = MaterialTheme.finance.accent(ColorPalette.resolve(person.account.color, ColorPalette.ACCOUNT_DEFAULT)),
                    )
                },
                onClick = onPickPeople,
                maxChips = Int.MAX_VALUE,
            )
            state.offered?.let { last ->
                FinoraDivider(start = ListRowInset, end = ListRowInset)
                SamePeopleRow(last, onSamePeople)
            }
        }
        PeopleNote()
    }
}

/** The form as widgets: the name in large letters, the people as faces, and the people of the last event on a card of their own. */
@Composable
private fun EventFormWidgets(
    state: EventFormUiState,
    onName: (String) -> Unit,
    onPickPeople: () -> Unit,
    onSamePeople: () -> Unit,
    modifier: Modifier,
    peopleModifier: Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
    GroupedCard(Modifier.fillMaxWidth().errorOutline(state.nameTooLong)) {
        Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Overline(stringResource(R.string.event_name), quiet = true)
            InlineTextField(
                state.input.name, onName, stringResource(R.string.event_name_hint), Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.headlineSmall,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            if (state.nameTooLong) FieldNote(stringResource(R.string.event_name_long), isError = true)
        }
    }
    GroupedCard(peopleModifier.fillMaxWidth()) {
        Column(Modifier.padding(FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Overline(stringResource(R.string.event_people), quiet = true)
                val all = state.selected.size + 1
                if (all > 1) Overline(pluralStringResource(R.plurals.event_people_with_me, all, all), quiet = true)
            }
            FaceGrid {
                state.selected.forEach { PersonFace(it.account.avatar(), onPickPeople) }
                AddFace(stringResource(if (state.selected.isEmpty()) R.string.fab_add else R.string.event_people_add), onPickPeople)
            }
        }
    }
    state.offered?.let { GroupedCard(Modifier.fillMaxWidth()) { SamePeopleRow(it, onSamePeople) } }
    if (state.selected.isEmpty()) PeopleNote()
}

/** Everybody who was in the [last] event, at a tap. */
@Composable
private fun SamePeopleRow(last: Event, onSamePeople: () -> Unit) = ListRow(
    icon = {
        // The names are read from the line under the title.
        if (isLargeText()) RoundIcon(AppIcons.People, MaterialTheme.colorScheme.primary)
        else AvatarStack(last.people.map { it.avatar() }, max = 4, description = "")
    },
    title = stringResource(R.string.event_people_same, last.name),
    subtitle = last.people.joinToString { it.name },
    trailing = { Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
    onClick = onSamePeople,
    role = Role.Button,
)

@Composable
private fun PeopleNote() = Text(
    stringResource(R.string.event_people_note),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = FinoraSpacing.xs),
)

// ---- Previews ----

@Composable
private fun EventFormPreview(dark: Boolean) = PreviewTheme(dark) {
    val base = EventFormUiState()
    EventFormContent(
        state = base.copy(
            loading = false,
            input = EventFormInput("New Year", previewPeople.map { EventParty.idOf(it) }),
            candidates = eventCandidates(previewPeople, emptyList(), emptyList(), base.currency),
        ),
        {}, {}, {}, {}, {},
    )
}

@Preview(name = "Event form · light", heightDp = 640)
@Composable
internal fun EventFormLightPreview() = EventFormPreview(false)

@Preview(name = "Event form · dark", heightDp = 640)
@Composable
private fun EventFormDarkPreview() = EventFormPreview(true)

@Preview(name = "Event form, Russian · dark", heightDp = 640)
@Composable
private fun EventFormRussianDarkPreview() = InRussian { EventFormPreview(true) }

@Preview(name = "Event form, nobody yet, Russian · dark", heightDp = 640)
@Composable
private fun EventFormEmptyDarkPreview() = InRussian {
    PreviewTheme(dark = true) {
        EventFormContent(EventFormUiState(loading = false, lastEvent = previewEvent().copy(name = "Дача", people = previewPeople.take(2))), {}, {}, {}, {}, {})
    }
}
