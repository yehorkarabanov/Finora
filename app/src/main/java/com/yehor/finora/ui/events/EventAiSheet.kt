package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.text.KeyboardOptions
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.ScrollableText
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.FinoraTextField
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.NumberedStep
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventAnswer
import com.yehor.finora.domain.event.EventNames
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPrompt
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.copyText
import com.yehor.finora.ui.common.pasteText
import com.yehor.finora.ui.operations.newPerson
import java.time.ZoneId

/**
 * Splitting with any AI chat: a text to take there, and a place for its answer. The app sends nothing itself. While the
 * answer has names the event doesn't know, the sheet asks who they are.
 */
@Composable
internal fun EventAiSheet(
    state: EventSplitUiState,
    event: Event,
    /** What I already know about who had what; it goes into the text. */
    notes: String,
    onNotes: (String) -> Unit,
    onAnswer: (text: String?, me: String) -> Unit,
    onNames: (people: Map<String, Long>, typed: List<NewDebt>, me: String) -> Unit,
    onForgetAnswer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val me = stringResource(R.string.split_me)
    FinoraSheet(onDismiss = onDismiss) {
        val pending = state.input.pendingAnswer
        if (pending == null) {
            val context = LocalContext.current
            AiSteps(
                notes = notes,
                onNotes = onNotes,
                prompt = eventPrompt(event, state.purchases.filter { !it.isSplit }, notes, me),
                apps = remember(context) { AiApps.installed(context) },
                error = state.input.answerError,
                onPaste = { onAnswer(pasteText(context), me) },
            )
        } else {
            UnknownNames(
                names = pending.unknownNames,
                event = event,
                me = me,
                otherDebts = state.otherDebts,
                data = state.pickerData,
                onDone = { people, typed -> onNames(people, typed, me) },
                onBack = onForgetAnswer,
            )
        }
    }
}

/** The whole text for the AI: the event's part from [EventPrompt], the wording from the resources. */
@Composable
internal fun eventPrompt(event: Event, purchases: List<EventPurchase>, notes: String, me: String): String {
    val paid = stringResource(R.string.event_ai_paid)
    val planned = stringResource(R.string.event_ai_planned)
    val parts = remember(event, purchases, me, paid, planned) {
        EventPrompt.parts(purchases, event.people, EventNames(event.people, me), { paid.format(it) }, { planned.format(it) }, ZoneId.systemDefault())
    }
    val known = notes.trim().takeIf { it.isNotEmpty() }?.let { stringResource(R.string.event_ai_notes, it) + "\n\n" }.orEmpty()
    return stringResource(R.string.event_ai_prompt, event.name, parts.people, me, parts.purchases, known, parts.example, event.code)
}

@Composable
private fun AiSteps(
    notes: String,
    onNotes: (String) -> Unit,
    prompt: String,
    apps: List<AiApp>,
    error: EventAnswer?,
    onPaste: () -> Unit,
) {
    val context = LocalContext.current
    val label = stringResource(R.string.event_split_ai)
    var copied by remember(prompt) { mutableStateOf(false) }
    val copy = {
        copyText(context, label, prompt)
        copied = true
    }
    SheetHeader(label)
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xl),
    ) {
        NumberedStep(1, stringResource(R.string.event_ai_step_notes), text = stringResource(R.string.event_ai_step_notes_text)) {
            FinoraTextField(
                value = notes,
                onValueChange = onNotes,
                label = stringResource(R.string.event_ai_step_notes),
                placeholder = stringResource(R.string.event_ai_notes_hint),
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        NumberedStep(2, stringResource(R.string.event_ai_step_send), text = stringResource(R.string.event_ai_step_send_text)) {
            ScrollableText(prompt)
            PrimaryButton(stringResource(if (copied) R.string.event_ai_copied else R.string.event_ai_copy), { copy() })
            GroupedCard(Modifier.fillMaxWidth()) {
                apps.forEach { app ->
                    // Copied as well: an app that drops the shared text only needs a paste.
                    NavigationRow(
                        AppIcons.Ai,
                        stringResource(R.string.event_ai_open, app.label),
                        onClick = {
                            copy()
                            AiApps.open(context, app, prompt)
                        },
                        trailingIcon = AppIcons.OpenExternal,
                    )
                }
                NavigationRow(
                    AppIcons.Share,
                    stringResource(if (apps.isEmpty()) R.string.event_ai_any_app else R.string.event_ai_other_app),
                    onClick = {
                        copy()
                        AiApps.shareText(context, prompt, label)
                    },
                    trailingIcon = AppIcons.OpenExternal,
                )
            }
        }
        NumberedStep(3, stringResource(R.string.event_ai_step_paste), text = stringResource(R.string.event_ai_step_paste_text)) {
            if (error != null) {
                StatusBanner(
                    stringResource(
                        when (error) {
                            EventAnswer.Prompt -> R.string.event_ai_error_prompt
                            EventAnswer.OtherEvent -> R.string.event_ai_error_other
                            else -> R.string.event_ai_error_missing
                        },
                    ),
                    tone = BannerTone.Error,
                    icon = AppIcons.Warning,
                )
            }
            SecondaryButton(stringResource(R.string.event_ai_paste), onPaste, Modifier.fillMaxWidth(), icon = AppIcons.Paste)
        }
    }
}

/** Stands for "a new person" among the choices of [UnknownNames]; no id of a person or a debt is negative. */
private const val NEW_PERSON = -1L

/** Who each unknown name of an answer is: someone of the event, an existing debt that sounds the same, or a new person. */
@Composable
private fun UnknownNames(
    names: List<String>,
    event: Event,
    me: String,
    otherDebts: List<Account>,
    data: AccountPickerData,
    onDone: (Map<String, Long>, List<NewDebt>) -> Unit,
    onBack: () -> Unit,
) {
    val people = listOf(EventParty.ME to me) + event.people.map { EventParty.idOf(it) to it.name }
    // Only what was tapped is kept: the user may leave to ask who somebody is.
    var tapped by rememberSaveable(names) { mutableStateOf<Map<String, Long>>(emptyMap()) }
    // "Денис" is most likely Denys, but it is still the owner who says so.
    val chosen = names.associateWith { name -> tapped[name] ?: people.filter { data.names.search(name)(it.second) }.singleOrNull()?.first }
    SheetHeader(stringResource(R.string.event_names_title))
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = FinoraSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Text(
            stringResource(R.string.event_names_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        names.forEach { name ->
            GroupedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(FinoraSpacing.lg)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    val debts = remember(name, data, otherDebts) { otherDebts.filter { data.names.search(name)(it.name) }.map { it.id to it.name } }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
                        val choose = { id: Long -> tapped = tapped + (name to id) }
                        FilterPill(
                            stringResource(R.string.event_new_person),
                            active = chosen[name] == NEW_PERSON,
                            onClick = { choose(NEW_PERSON) },
                            leadingIcon = AppIcons.Add,
                        )
                        (people + debts).forEach { (id, label) -> FilterPill(label, active = chosen[name] == id, onClick = { choose(id) }) }
                    }
                }
            }
        }
        PrimaryButton(
            stringResource(R.string.event_names_use),
            onClick = {
                val accounts = (event.people.mapNotNull { it.account } + otherDebts).toMutableList()
                val added = names.filter { chosen[it] == NEW_PERSON }.associateWith { name ->
                    newPerson(name, event.totals.first().currency, accounts).also { accounts += it.toAccount() }
                }
                onDone(names.associateWith { added[it]?.id ?: chosen.getValue(it)!! }, added.values.toList())
            },
            enabled = chosen.values.none { it == null },
        )
        SecondaryButton(stringResource(R.string.navigate_back), onBack, Modifier.fillMaxWidth())
    }
}

// ---- Previews ----

@Composable
private fun AiStepsPreview(dark: Boolean) = PreviewTheme(dark) {
    val event = previewEvent()
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(FinoraSpacing.xl)) {
            AiSteps("Anna and Max didn't drink", {}, eventPrompt(event, event.purchases, "Anna and Max didn't drink", "Me"), AiApp.entries, EventAnswer.Prompt) {}
        }
    }
}

@Preview(name = "Split with AI · light", heightDp = 1100)
@Composable
internal fun AiStepsLightPreview() = AiStepsPreview(false)

@Preview(name = "Split with AI · dark", heightDp = 1100)
@Composable
private fun AiStepsDarkPreview() = AiStepsPreview(true)

@Preview(name = "Unknown names · dark", heightDp = 640)
@Composable
internal fun UnknownNamesPreview() = PreviewTheme(true) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(FinoraSpacing.xl)) {
            UnknownNames(listOf("Денис", "Kate"), previewEvent(), "Me", emptyList(), AccountPickerData(), { _, _ -> }, {})
        }
    }
}
