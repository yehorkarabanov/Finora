package com.yehor.finora.ui.events

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.BannerTone
import com.yehor.finora.designsystem.component.display.NewMark
import com.yehor.finora.designsystem.component.display.StatusBanner
import com.yehor.finora.designsystem.component.display.WarningLine
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.HeaderAction
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.event.AnswerProblem
import com.yehor.finora.domain.event.AnswerReason
import com.yehor.finora.domain.event.EventParty
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventSplitPlanner
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.PlanProblem
import com.yehor.finora.domain.event.PlannedPurchase
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.draft
import com.yehor.finora.domain.event.isSimple
import com.yehor.finora.domain.event.key
import com.yehor.finora.domain.event.parties
import com.yehor.finora.domain.event.toggled
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.ui.analytics.InRussian
import com.yehor.finora.ui.common.CategoryPickerSheet
import com.yehor.finora.ui.common.DiscardChangesAlert
import com.yehor.finora.ui.common.FormCtaBar
import com.yehor.finora.ui.common.FormScreen
import com.yehor.finora.ui.common.SelectableMoneyRow
import com.yehor.finora.ui.common.rememberCloseGuard
import com.yehor.finora.ui.operations.CategoryShelfRow
import com.yehor.finora.ui.operations.billWarnings
import com.yehor.finora.ui.split.SplitPayer
import com.yehor.finora.ui.split.SplitSheet

/** What the page's content can ask for. */
internal class EventSplitActions(
    val onBack: () -> Unit = {},
    val onAi: () -> Unit = {},
    val onToggle: (purchaseId: Long) -> Unit = {},
    val onToggleParty: (purchaseId: Long, person: EventPerson?) -> Unit = { _, _ -> },
    val onPickPeople: (purchaseId: Long) -> Unit = {},
    val onPickCategory: (purchaseId: Long) -> Unit = {},
    /** Explains a line of the result. */
    val onExplain: (Owed) -> Unit = {},
    val onSave: () -> Unit = {},
)

/**
 * Splits an event's purchases. The page is the preview: what each purchase comes to and who will owe whom, exactly as
 * "Split" writes it. [openAi] starts with the AI sheet, [openShares] with the exact shares of that purchase.
 */
@Composable
fun EventSplitScreen(openAi: Boolean, onBack: () -> Unit, viewModel: EventSplitViewModel, openShares: Long? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.done) {
        if (!state.done) return@LaunchedEffect
        if (state.writing) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onBack()
    }
    val guard = rememberCloseGuard()
    val requestClose = { if (guard.request(state.hasUnsavedChanges)) onBack() }
    BackHandler { requestClose() }
    var ai by rememberSaveable { mutableStateOf(openAi) }
    // Kept with the page, not with the sheet: it may be closed to look something up.
    var notes by rememberSaveable { mutableStateOf("") }
    var peopleOf by rememberSaveable { mutableStateOf(openShares) }
    var categoryOf by rememberSaveable { mutableStateOf<Long?>(null) }
    var explained by rememberSaveable { mutableStateOf<String?>(null) }

    EventSplitContent(
        state,
        EventSplitActions(
            onBack = requestClose,
            onAi = { ai = true },
            onToggle = viewModel::onToggle,
            onToggleParty = viewModel::onToggleParty,
            onPickPeople = { peopleOf = it },
            onPickCategory = { categoryOf = it },
            onExplain = { explained = it.key },
            onSave = { viewModel.save() },
        ),
    )

    state.plan.owed.find { it.key == explained }?.let { line -> PlannedOwedSheet(state.plan, line, onDismiss = { explained = null }) }

    state.purchases.find { it.id == peopleOf }?.let { purchase ->
        PurchaseSplitSheet(
            state, purchase,
            onDone = { draft, typed ->
                viewModel.onSplit(purchase.id, draft, typed)
                peopleOf = null
            },
            onDismiss = { peopleOf = null },
        )
    }
    state.plan.purchases.find { it.purchase.id == categoryOf }?.let { planned ->
        CategoryPickerSheet(
            tree = remember(state.categories) { CategoryTree(state.categories) },
            type = CategoryType.EXPENSE,
            selectedId = planned.category?.id,
            onSelect = {
                viewModel.onCategory(planned.purchase.id, it)
                categoryOf = null
            },
            onDismiss = { categoryOf = null },
            // Several purchases may wait for one, and the button that asks is away from all of them.
            subject = "${planned.purchase.title()} · ${planned.purchase.total.format()}",
        )
    }
    val event = state.event
    if (ai && event != null) {
        EventAiSheet(
            state = state,
            event = event,
            notes = notes,
            onNotes = { notes = it },
            onAnswer = viewModel::onAnswer,
            onNames = viewModel::onNames,
            onForgetAnswer = viewModel::onForgetAnswer,
            onDismiss = {
                viewModel.onForgetAnswer()
                ai = false
            },
        )
        // An answer that filled the page closes the sheet; the page shows what became of it. A corrected one can follow.
        val before = remember { state.input.answersApplied }
        LaunchedEffect(state.input.answersApplied) { if (state.input.answersApplied != before) ai = false }
    }
    if (state.askMoveBalance) {
        FinoraAlert(
            title = stringResource(R.string.account_form_initial_date),
            text = stringResource(R.string.event_opening_order_body),
            onConfirm = { viewModel.save(moveOpeningBalanceBack = true) },
            onDismiss = viewModel::onDismissMoveBalance,
            confirmLabel = stringResource(R.string.action_confirm),
        )
    }
    DiscardChangesAlert(guard, onDiscard = onBack)
}

@Composable
internal fun EventSplitContent(state: EventSplitUiState, actions: EventSplitActions) {
    val plan = state.plan
    // When a category is all that is missing, the button that says so opens the choice.
    val uncategorized = plan.purchases.takeIf { all -> all.flatMap { it.problems }.all { it == PlanProblem.CategoryMissing } }
        ?.find { it.problems.isNotEmpty() }
    FormScreen(
        title = stringResource(R.string.event_split_title),
        onBack = actions.onBack,
        bottomBar = {
            FormCtaBar(
                label = splitCta(state),
                enabled = (plan.isReady || uncategorized != null) && !state.writing,
                onClick = { if (uncategorized != null) actions.onPickCategory(uncategorized.purchase.id) else actions.onSave() },
                error = when (state.error) {
                    EventSplitError.OVERFLOW -> stringResource(R.string.event_split_overflow)
                    EventSplitError.DEBTS_DONT_FIT -> stringResource(R.string.payment_debts_dont_fit)
                    EventSplitError.CHANGED -> stringResource(R.string.event_split_changed)
                    null -> null
                },
                beside = splitAiButton(state, actions.onAi),
            )
        },
    ) { if (!state.loading) EventSplitSections(state, actions) }
}

/** The way to an AI in a look with widgets: a round button beside the one that splits. Null where the page has a row for it. */
@Composable
internal fun splitAiButton(state: EventSplitUiState, onAi: () -> Unit, modifier: Modifier = Modifier): (@Composable () -> Unit)? =
    if (!eventsInWidgets || state.isAgain) null else ({ RoundIconButton(AppIcons.Ai, stringResource(R.string.event_split_ai), onAi, modifier, large = true) })

/** The page without its bars: the way to an AI, the purchases, and what comes out. The modifiers are for the guide's marker. */
@Composable
internal fun EventSplitSections(
    state: EventSplitUiState,
    actions: EventSplitActions,
    modifier: Modifier = Modifier,
    aiModifier: Modifier = Modifier,
    pillModifier: (EventPurchase, EventPerson?) -> Modifier = { _, _ -> Modifier },
) {
    val plan = state.plan
    val inWidgets = eventsInWidgets
    val gap = if (inWidgets) WidgetGap else FinoraSpacing.lg
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        if (!state.isAgain && !inWidgets) {
            GroupedCard(aiModifier.fillMaxWidth()) {
                NavigationRow(
                    AppIcons.Ai,
                    stringResource(R.string.event_split_ai),
                    actions.onAi,
                    subtitle = stringResource(R.string.event_split_ai_subtitle),
                )
            }
        }
        state.input.answerProblems?.let { AnswerBanner(it) }
        val tree = remember(state.categories) { CategoryTree(state.categories) }
        val cards = @Composable {
            state.purchases.forEach { purchase ->
                PurchaseCard(state, purchase, plan.purchases.find { it.purchase.id == purchase.id }, tree, actions) { pillModifier(purchase, it) }
            }
        }
        if (inWidgets) cards() else TitledSection(stringResource(R.string.event_split_recorded)) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) { cards() }
        }
        if (inWidgets && plan.owed.isNotEmpty()) {
            OwedResult(plan.owed, plan.reasons, actions.onExplain)
        } else if (plan.owed.isNotEmpty()) {
            TitledSection(stringResource(R.string.event_split_result)) { OwedLists(plan.owed, reasons = plan.reasons, onOpen = actions.onExplain) }
        }
        val newDebts = state.event?.people.orEmpty().filter { it.id in plan.newDebts }
        if (newDebts.isNotEmpty()) {
            Text(
                stringResource(R.string.event_new_debts, newDebts.joinToString { it.name }),
                Modifier.padding(horizontal = FinoraSpacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What the button does, or what has to be done first. */
@Composable
private fun splitCta(state: EventSplitUiState): String {
    val problems = state.plan.purchases.flatMap { it.problems }
    val count = state.plan.purchases.size
    return when {
        count == 0 -> stringResource(R.string.event_split_choose)
        problems.any { it is PlanProblem.TooMuch } -> stringResource(R.string.split_too_much_short)
        problems.any { it is PlanProblem.AmountMissing } -> stringResource(R.string.split_enter_recorded_any)
        problems.any { it is PlanProblem.DebtUnusable || it == PlanProblem.PaidFromDebt } -> stringResource(R.string.event_split_blocked)
        PlanProblem.CategoryMissing in problems -> stringResource(R.string.transaction_form_error_category_missing)
        else -> pluralStringResource(R.plurals.event_split_cta, count, count)
    }
}

/** Enough of a note to know the purchase by in a sentence. */
private const val SHORT_TITLE = 40

private fun String.shortened(): String = if (length <= SHORT_TITLE) this else take(SHORT_TITLE - 1).trimEnd() + "…"

/** What an answer filled in, and which purchases it got wrong. */
@Composable
private fun AnswerBanner(problems: List<AnswerProblem>) {
    val lines = problems.map { problem ->
        val name = problem.purchase?.let { "${it.title().shortened()}: " }.orEmpty()
        name + when (val reason = problem.reason) {
            is AnswerReason.NoSuchPurchase -> stringResource(R.string.event_answer_no_purchase, reason.id)
            AnswerReason.Repeated -> stringResource(R.string.event_answer_repeated)
            AnswerReason.Unreadable -> stringResource(R.string.event_answer_unreadable)
            is AnswerReason.WrongSum ->
                if (reason.difference.amountMinor > 0) stringResource(R.string.event_answer_too_much, reason.difference.format())
                else stringResource(R.string.event_answer_too_little, (-reason.difference).format())
        }
    }
    StatusBanner(
        (listOf(stringResource(if (problems.isEmpty()) R.string.event_answer_filled else R.string.event_answer_partly)) + lines).joinToString("\n"),
        tone = if (problems.isEmpty()) BannerTone.Neutral else BannerTone.Error,
        icon = if (problems.isEmpty()) AppIcons.Ai else AppIcons.Warning,
    )
}

/** One purchase: whether it is split now, who shares it, and what still stops it. [planned] is null when it is left out. */
@Composable
private fun PurchaseCard(
    state: EventSplitUiState,
    purchase: EventPurchase,
    planned: PlannedPurchase?,
    tree: CategoryTree,
    actions: EventSplitActions,
    pillModifier: (EventPerson?) -> Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    GroupedCard(Modifier.fillMaxWidth()) {
        SelectableMoneyRow(
            // The room is for the name; what kind of a purchase it is matters only where a category is asked for.
            icon = if (eventsInWidgets) null else ({ PurchaseIcon(purchase) }),
            title = purchase.title(),
            subtitle = if (planned == null) stringResource(R.string.event_split_later) else "${purchase.paidBy()} · ${purchase.day()}",
            amount = purchase.total.format(),
            selected = planned != null,
            onClick = { actions.onToggle(purchase.id) },
        )
        // Kept while it folds away, so the card doesn't empty before it closes.
        var last by remember { mutableStateOf(planned) }
        if (planned != null) last = planned
        AnimatedVisibility(planned != null, enter = FinoraMotion.expandIn(reduceMotion), exit = FinoraMotion.collapseOut(reduceMotion)) {
            last?.let { PlannedRows(state, it, tree, actions, pillModifier) }
        }
    }
}

@Composable
private fun PlannedRows(
    state: EventSplitUiState,
    planned: PlannedPurchase,
    tree: CategoryTree,
    actions: EventSplitActions,
    pillModifier: (EventPerson?) -> Modifier,
) {
    val purchase = planned.purchase
    val people = state.event?.people.orEmpty()
    val draft = state.draftOf(purchase)
    val inWidgets = eventsInWidgets
    Column {
        if (!inWidgets) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        PurchaseParties(
            purchase = purchase,
            parties = remember(purchase, people, draft) { purchase.parties(people, draft) },
            isSimple = draft.isSimple(),
            onToggle = { actions.onToggleParty(purchase.id, it) },
            onShares = { actions.onPickPeople(purchase.id) },
            modifier = if (inWidgets) Modifier.padding(start = ListRowInset, end = ListRowInset, bottom = FinoraSpacing.md)
            else Modifier.padding(horizontal = ListRowInset, vertical = FinoraSpacing.md),
            pillModifier = pillModifier,
            start = if (inWidgets && planned.needsCategory) ({ CategoryLink(planned.category) { actions.onPickCategory(purchase.id) } }) else null,
        )
        if (planned.needsCategory && !inWidgets) {
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            CategoryShelfRow(
                tree = tree,
                categoryType = CategoryType.EXPENSE,
                selectedCategoryId = planned.category?.id,
                showUncategorized = false,
                showError = planned.category == null,
                onClick = { actions.onPickCategory(purchase.id) },
            )
        }
        val errors = planned.problems.mapNotNull { problemText(it) }
        val me = stringResource(R.string.split_me)
        val names = remember(people, me) { people.associate { EventParty.idOf(it) to it.name } + (EventParty.ME to me) }
        val warnings = planned.split?.let { billWarnings(it, purchase.payer?.name ?: me, names) }.orEmpty()
        val converted = planned.myExpense?.recorded?.takeIf { it.currency != purchase.total.currency }
        if (errors.isNotEmpty() || warnings.isNotEmpty() || converted != null) {
            Column(
                Modifier.padding(start = if (inWidgets) ListRowInset else ListRowIconInset, end = ListRowInset, bottom = FinoraSpacing.md),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            ) {
                converted?.let { WarningLine(stringResource(R.string.split_will_record, it.format())) }
                warnings.forEach { WarningLine(it) }
                errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

/** The [category] of a purchase on the last line of its card, or that it has none yet, with a red dot. */
@Composable
private fun CategoryLink(category: Category?, onClick: () -> Unit) {
    // The button at the bottom says that one has to be chosen.
    val word = stringResource(R.string.transaction_form_category)
    if (category != null) HeaderAction(category.name, onClick, IconCatalog.get(category.icon), onClickLabel = word, atStart = true)
    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        NewMark()
        HeaderAction(word, onClick, onClickLabel = stringResource(R.string.transaction_form_error_category_missing), atStart = true)
    }
}

/** Null for what the category's row says itself. */
@Composable
private fun problemText(problem: PlanProblem): String? = when (problem) {
    PlanProblem.CategoryMissing -> null
    is PlanProblem.TooMuch -> stringResource(R.string.split_too_much, problem.excess.format())
    is PlanProblem.AmountMissing ->
        if (problem.person == null) stringResource(R.string.split_enter_recorded_any) else stringResource(R.string.split_enter_recorded_for, problem.person.name)
    is PlanProblem.DebtUnusable -> stringResource(R.string.event_debt_unusable, problem.person.name)
    PlanProblem.PaidFromDebt -> stringResource(R.string.split_from_debt)
}

/** The app's split sheet for one purchase: its payer takes the first row, and existing debts are found by typing. */
@Composable
private fun PurchaseSplitSheet(
    state: EventSplitUiState,
    purchase: EventPurchase,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit,
    onDismiss: () -> Unit,
) {
    val event = state.event ?: return
    val payer = purchase.payer
    val planner = remember(event.people, state.rates) { EventSplitPlanner(event.people, state.rates) }
    fun currencyOf(partyId: Long) = planner.currencyOf(partyId, purchase, state.plan.newDebts)
    val me = EventParty.standInForMe(stringResource(R.string.split_me), currencyOf(EventParty.ME))
    val people = event.people.filter { it.id != payer?.id }.map { EventParty.standIn(it, currencyOf(EventParty.idOf(it))) }
    SplitSheet(
        total = purchase.total,
        // "Nobody shares it" is the payer alone, not a split that was never made.
        initial = state.draftOf(purchase) ?: SplitDraft(ShareRule.Equal, emptyList()),
        people = (if (payer == null) people else listOf(me) + people).map { PickableAccount(it, false) },
        data = state.pickerData,
        rates = state.rates,
        onDone = onDone,
        onDismiss = onDismiss,
        payer = payer?.let { SplitPayer(EventParty.standIn(it, purchase.total.currency), EventParty.ME) },
        findable = state.otherDebts.map { PickableAccount(it, false) },
        onlyNames = true,
    )
}

// ---- Previews ----

@Composable
private fun EventSplitPreview(dark: Boolean, problems: List<AnswerProblem>? = null) = PreviewTheme(dark) {
    val event = previewEvent()
    val purchases = event.purchases.reversed()
    EventSplitContent(
        EventSplitUiState(
            loading = false,
            event = event,
            purchases = purchases,
            input = EventSplitInput(answerProblems = problems),
            plan = EventSplitPlanner(event.people, RateTable.EMPTY).plan(purchases),
            categories = purchases.mapNotNull { it.category }.distinct(),
        ),
        EventSplitActions(),
    )
}

@Preview(name = "Split an event · dark", heightDp = 1300)
@Composable
private fun EventSplitDarkPreview() = EventSplitPreview(true)

@Preview(name = "Split an event, answer · light", heightDp = 1300)
@Composable
internal fun EventSplitLightPreview() = EventSplitPreview(false, listOf(AnswerProblem(previewEvent().purchases.first(), AnswerReason.Repeated)))

@Preview(name = "Split an event, Russian · dark", heightDp = 900)
@Composable
private fun EventSplitRussianDarkPreview() = InRussian { EventSplitPreview(true) }

/** Max had no groceries, and nobody has said yet what kind of a purchase the pizza is. */
@Preview(name = "Split an event, somebody left out, Russian · dark", heightDp = 900)
@Composable
private fun EventSplitLeftOutDarkPreview() = InRussian {
    PreviewTheme(dark = true) {
        val event = previewEvent()
        val (auchan, pizza) = event.purchases.reversed()
        val without = auchan.toggled(event.people.last(), event.people, auchan.draft(event.people))
        val input = EventSplitInput(drafts = mapOf(auchan.id to without?.draft))
        val purchases = listOf(auchan, (pizza as TheirPurchase).copy(category = null))
        val planner = EventSplitPlanner(event.people, RateTable.EMPTY)
        EventSplitContent(
            EventSplitUiState(loading = false, event = event, purchases = purchases, input = input, plan = planner.plan(purchases, input.drafts), categories = emptyList()),
            EventSplitActions(),
        )
    }
}
