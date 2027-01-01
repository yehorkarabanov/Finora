package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.display.AvatarStack
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.EventFigures
import com.yehor.finora.designsystem.component.display.LabeledAmounts
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.PageScaffold
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.pageGap
import com.yehor.finora.designsystem.theme.pageMargin
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventTransfer
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.balances
import com.yehor.finora.domain.event.isSettled
import com.yehor.finora.domain.event.openLines
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.analytics.InRussian
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.MoneyRow
import com.yehor.finora.ui.navigation.BindShellFab
import com.yehor.finora.ui.navigation.ShellFabClearance
import com.yehor.finora.ui.navigation.shellBottomPadding

/** Where the event's page can send the user. */
class EventDetailActions(
    val onBack: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onAddMine: () -> Unit = {},
    val onAddTheirs: () -> Unit = {},
    val onOpenExpense: (TransactionItem) -> Unit = {},
    val onOpenDraft: (purchaseId: Long) -> Unit = {},
    val onOpenDebt: (accountId: Long) -> Unit = {},
    val onOpenTransfer: (operationId: Long) -> Unit = {},
    /** Opens a transfer for what is [left] of a line of mine, with [account] as my side of it. */
    val onSettle: (line: Owed, left: Money, account: Account?) -> Unit = { _, _, _ -> },
    /** Splits everything that isn't split, or one purchase: now, or again. */
    val onSplit: (purchaseId: Long?) -> Unit = {},
    val onSplitWithAi: () -> Unit = {},
    /** Sets the exact shares of one purchase that isn't split. */
    val onShares: (purchaseId: Long) -> Unit = {},
)

@Composable
fun EventDetailScreen(actions: EventDetailActions, viewModel: EventDetailViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.isMissing) { if (state.isMissing) actions.onBack() }
    EventDetailContent(state, actions, viewModel::open, viewModel::onFewestTransfers)
    EventDialogs(state, actions, viewModel)
}

@Composable
internal fun EventDetailContent(
    state: EventDetailUiState,
    actions: EventDetailActions,
    onOpen: (EventDialog) -> Unit,
    onFewestTransfers: (Boolean) -> Unit = {},
) {
    val event = state.event
    val listState = rememberLazyListState()
    if (event != null) {
        val saved = stringResource(R.string.event_add_saved)
        val theirs = stringResource(R.string.event_add_theirs)
        val mine = stringResource(R.string.event_add_mine)
        val receipt = AppIcons.Receipt
        val people = AppIcons.People
        val expense = AppIcons.Expense
        // Remembered: a new list would register the button anew on every recomposition.
        val dial = remember(actions, onOpen, saved, theirs, mine, receipt, people, expense) {
            listOf(
                SpeedDialItem(saved, receipt) { onOpen(EventDialog.Expenses) },
                SpeedDialItem(theirs, people, actions.onAddTheirs),
                SpeedDialItem(mine, expense, actions.onAddMine),
            )
        }
        BindShellFab(listState, dial, stringResource(R.string.event_purchase_new)) {}
    }
    PageScaffold(
        topBar = {
            TopBar(event?.name.orEmpty(), actions.onBack) {
                if (event != null) {
                    RoundIconButton(AppIcons.Edit, stringResource(R.string.action_edit), actions.onEdit)
                    MoreMenuButton(
                        listOf(MenuAction(stringResource(R.string.action_delete), AppIcons.Delete, { onOpen(EventDialog.Delete) }, destructive = true)),
                    )
                }
            }
        },
    ) { padding ->
        if (event == null) return@PageScaffold
        val owed = event.owed()
        val reduceMotion = rememberReduceMotion()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = PaddingValues(
                start = pageMargin, end = pageMargin, top = FinoraSpacing.sm,
                bottom = shellBottomPadding + FinoraSpacing.sm + ShellFabClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(pageGap),
        ) {
            item(key = "hero") { EventHero(event, state, actions, onOpen) }
            val unsplit = event.unsplit
            val split = event.purchases.filter { it.isSplit }
            if (event.purchases.isEmpty()) {
                item(key = "empty") { EmptyCard(stringResource(R.string.event_no_purchases), icon = AppIcons.Receipt) }
            }
            if (unsplit.isNotEmpty()) {
                item(key = "unsplit") {
                    Box(listItemMotion(reduceMotion)) {
                        PurchaseGroup(stringResource(R.string.events_open), unsplit, event.people) { onOpen(EventDialog.Purchase(it.id)) }
                    }
                }
            }
            if (owed.isNotEmpty()) {
                item(key = "owed") { Box(listItemMotion(reduceMotion)) { OwedSection(event, owed, state, onOpen, onFewestTransfers) } }
            }
            val paid = event.transfers.filter { !it.isMove && (it.from != null || it.to != null) }
            if (paid.isNotEmpty()) {
                item(key = "paid") { Box(listItemMotion(reduceMotion)) { PaidSection(paid, actions.onOpenTransfer) } }
            }
            if (split.isNotEmpty()) {
                item(key = "split") {
                    Box(listItemMotion(reduceMotion)) {
                        PurchaseGroup(stringResource(R.string.events_done), split, event.people) { onOpen(EventDialog.Purchase(it.id)) }
                    }
                }
            }
        }
    }
}

/** What was spent together, what of it was for me, how far it has come, the two ways to split the rest, and the people. */
@Composable
internal fun EventHero(
    event: Event,
    state: EventDetailUiState,
    actions: EventDetailActions,
    onOpen: (EventDialog) -> Unit,
    modifier: Modifier = Modifier,
    splitModifier: Modifier = Modifier,
) {
    if (eventsInWidgets) {
        Column(modifier, Arrangement.spacedBy(WidgetGap)) {
            GroupedCard(Modifier.fillMaxWidth()) {
                EventSpent(event, state, Modifier.padding(start = FinoraSpacing.lg, end = FinoraSpacing.lg, top = FinoraSpacing.lg, bottom = FinoraSpacing.xs), beside = event.isOpen)
                PeopleRow(event, actions, onOpen)
            }
            SplitActions(event, actions, splitModifier)
        }
        return
    }
    GroupedCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            EventSpent(event, state)
            // Without other people a split says that everything was mine, and the event is finished.
            if (event.unsplit.isNotEmpty()) {
                PrimaryButton(pluralStringResource(R.plurals.event_split_cta, event.unsplit.size, event.unsplit.size), { actions.onSplit(null) }, splitModifier)
            }
            if (event.unsplit.isNotEmpty() && event.people.isNotEmpty()) {
                SecondaryButton(stringResource(R.string.event_split_ai), actions.onSplitWithAi, Modifier.fillMaxWidth(), icon = AppIcons.Ai)
            }
        }
        FinoraDivider()
        PeopleRow(event, actions, onOpen)
    }
}

/** To split what is not split yet, and beside it the same with an AI: a round button, its words are for a screen reader. */
@Composable
private fun SplitActions(event: Event, actions: EventDetailActions, splitModifier: Modifier) {
    if (event.unsplit.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(WidgetGap), verticalAlignment = Alignment.CenterVertically) {
        val split = pluralStringResource(R.plurals.event_split_cta, event.unsplit.size, event.unsplit.size)
        PrimaryButton(split, { actions.onSplit(null) }, splitModifier.weight(1f))
        if (event.people.isNotEmpty()) RoundIconButton(AppIcons.Ai, stringResource(R.string.event_split_ai), actions.onSplitWithAi, large = true)
    }
}

/** What was spent together and how far it is divided; [beside] puts the progress on the line of the label. */
@Composable
private fun EventSpent(event: Event, state: EventDetailUiState, modifier: Modifier = Modifier, beside: Boolean = false) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
        val spent = stringResource(R.string.event_spent_together)
        val myPart = event.myPart
        if (event.totals.isEmpty()) {
            Overline(spent)
            Text(stringResource(R.string.event_no_purchases_yet), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            EventFigures(
                total = LabeledAmounts(spent, event.totals.map { it.format() }),
                share = myPart.takeIf { it.isNotEmpty() }?.let { part ->
                    LabeledAmounts(stringResource(if (event.isOpen) R.string.event_my_share_so_far else R.string.split_my_share), part.map { it.format() })
                },
                done = event.purchases.size - event.unsplit.size,
                all = event.purchases.size,
                progress = event.progressText(state.balances::get),
                beside = beside,
            )
        }
    }
}

/** "1 of 3 split", then "Everything is split · you get 216.00 zł", then that nothing is left to do. */
@Composable
private fun Event.progressText(debtOf: (accountId: Long) -> Money?): String = when {
    isOpen -> stringResource(R.string.event_progress, purchases.size - unsplit.size, purchases.size)
    // Alone, there was nobody to pay anything back.
    isSettled(debtOf) -> stringResource(if (people.isEmpty()) R.string.event_all_split else R.string.event_all_settled)
    else -> listOfNotNull(stringResource(R.string.event_all_split), moneyText(debtOf)).joinToString(" · ")
}

/** The people of the event. Once something is split, a tap says who paid and who had what; before, it is about who they are. */
@Composable
private fun PeopleRow(event: Event, actions: EventDetailActions, onOpen: (EventDialog) -> Unit) {
    val hasBalances = event.people.isNotEmpty() && event.purchases.any { it.isSplit }
    val people = event.people.size + 1
    ListRow(
        icon = {
            when {
                event.people.isEmpty() -> RoundIcon(AppIcons.AddPeople, MaterialTheme.colorScheme.primary)
                // Beside a large text the circles would leave it no room.
                isLargeText() -> RoundIcon(AppIcons.People, MaterialTheme.colorScheme.primary)
                else -> AvatarStack(event.people.map { it.avatar() }, max = 4)
            }
        },
        title = when {
            event.people.isEmpty() -> stringResource(R.string.event_add_people)
            // Counted as on the card of the list, in one line.
            eventsInWidgets -> pluralStringResource(R.plurals.event_people_count, people, people)
            else -> pluralStringResource(R.plurals.event_people_with_me, people, people)
        },
        subtitle = when {
            event.people.isEmpty() -> stringResource(R.string.event_only_me)
            hasBalances -> stringResource(R.string.event_who_paid_what)
            else -> null
        },
        trailing = { Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = { if (hasBalances) onOpen(EventDialog.Balances) else actions.onEdit() },
        role = Role.Button,
    )
}

@Composable
internal fun PurchaseGroup(title: String, purchases: List<EventPurchase>, people: List<EventPerson>, onOpen: (EventPurchase) -> Unit) {
    TitledSection(title) {
        GroupedCard(Modifier.fillMaxWidth()) {
            purchases.forEachIndexed { i, purchase ->
                if (i > 0) EventDivider()
                PurchaseRow(purchase, people) { onOpen(purchase) }
            }
        }
    }
}

/** "Pizza / Vadym paid · 31 Dec / 120.00 zł", with my share under the amount once it is split, or for how many it is. */
@Composable
internal fun PurchaseRow(purchase: EventPurchase, people: List<EventPerson>, onClick: (() -> Unit)?) {
    val mine = purchase.myShare
    MoneyRow(
        icon = { PurchaseIcon(purchase) },
        title = purchase.title(),
        subtitle = "${purchase.paidBy()} · ${purchase.day()}",
        amounts = listOf(purchase.total.format()),
        note = when {
            mine != null -> stringResource(R.string.split_my_share_value, mine.format())
            else -> purchase.plannedText(people) ?: stringResource(if (purchase is MyPurchase) R.string.event_mark_unsplit else R.string.event_draft)
        },
        onClick = onClick,
        titleWeight = FontWeight.SemiBold,
    )
}

@Composable
internal fun PurchaseIcon(purchase: EventPurchase) {
    val category = purchase.category
    if (category == null) RoundIcon(AppIcons.Receipt, MaterialTheme.colorScheme.onSurfaceVariant)
    else IconBadge(category.icon, category.color, ColorPalette.defaultFor(category.type))
}

/** What the guide's marker can be told apart by in [OwedSection]. */
internal class OwedModifiers(val line: (Owed) -> Modifier = { Modifier }, val fewest: Modifier = Modifier, val share: Modifier = Modifier)

/** Who owes whom so far, the switch that folds the debts, and the text for the group chat. */
@Composable
internal fun OwedSection(
    event: Event,
    owed: List<Owed>,
    state: EventDetailUiState,
    onOpen: (EventDialog) -> Unit,
    onFewestTransfers: (Boolean) -> Unit,
    modifiers: OwedModifiers = OwedModifiers(),
) {
    val context = LocalContext.current
    val text = owedText(event, event.openLines(state.balances::get) + owed.filterNot { it.isMine })
    val share = stringResource(R.string.event_share_result)
    TitledSection(stringResource(R.string.event_owed_title)) {
        OwedLists(owed, debtNow = { person -> person.account?.id?.let(state.balances::get) }, onOpen = { onOpen(EventDialog.Line(it)) }, rowModifier = modifiers.line)
        if (event.fewestTransfers || state.fewest != null) {
            GroupedCard(modifiers.fewest.fillMaxWidth().padding(top = FinoraSpacing.sm)) {
                SwitchRow(
                    title = stringResource(R.string.event_fewest),
                    checked = event.fewestTransfers,
                    onCheckedChange = onFewestTransfers,
                    subtitle = state.fewest?.takeIf { !event.fewestTransfers }?.let { (now, folded) -> stringResource(R.string.event_fewest_offer, folded, now) }
                        ?: stringResource(if (event.transfers.any { it.isMove }) R.string.event_fewest_on else R.string.event_fewest_none),
                )
            }
            Text(
                stringResource(R.string.event_fewest_note),
                Modifier.padding(horizontal = FinoraSpacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SecondaryButton(
            share,
            onClick = { AiApps.shareText(context, text, share) },
            modifier = modifiers.share.fillMaxWidth().padding(top = FinoraSpacing.sm),
            icon = AppIcons.Share,
        )
    }
}

/** The money that has come back so far, or that I gave back, the latest first. */
@Composable
internal fun PaidSection(paid: List<EventTransfer>, onOpen: (operationId: Long) -> Unit) {
    TitledSection(stringResource(R.string.event_paid_title)) {
        GroupedCard(Modifier.fillMaxWidth()) {
            paid.asReversed().forEachIndexed { i, transfer ->
                if (i > 0) EventDivider()
                val person = requireNotNull(transfer.from ?: transfer.to)
                val line = Owed(transfer.from, transfer.to, transfer.sent)
                MoneyRow(
                    icon = { Avatar(person.avatar()) },
                    title = line.text(),
                    titleContent = { line.OwesTitle(maxLines = 2) },
                    subtitle = eventDay(transfer.occurredAt),
                    amounts = listOf((if (transfer.from != null) transfer.sent else transfer.received).format()),
                    amountColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { onOpen(transfer.operationId) },
                )
            }
        }
    }
}

/** The result as a message: the event's name, then a line per debt. */
@Composable
internal fun owedText(event: Event, owed: List<Owed>): String =
    (listOf(event.name, "") + owed.map { "${it.text()}: ${it.amount.format()}" }).joinToString("\n")

@Composable
private fun EventDialogs(state: EventDetailUiState, actions: EventDetailActions, viewModel: EventDetailViewModel) {
    val event = state.event ?: return
    when (state.dialog) {
        null -> Unit
        is EventDialog.Purchase -> state.dialogPurchase?.let { purchase ->
            val split = { viewModel.onDismiss(); actions.onSplit(purchase.id) }
            if (purchase.isSplit) {
                SplitPurchaseSheet(
                    purchase = purchase,
                    onOpenExpense = { viewModel.onDismiss(); actions.onOpenExpense(it) },
                    onSplitAgain = split,
                    onTakeBack = { viewModel.open(EventDialog.TakeBack(purchase.id)) },
                    onDismiss = viewModel::onDismiss,
                )
            } else {
                UnsplitPurchaseSheet(
                    purchase = purchase,
                    people = event.people,
                    onToggleParty = { viewModel.onToggleParty(purchase, it) },
                    onSplit = split,
                    onShares = { viewModel.onDismiss(); actions.onShares(purchase.id) },
                    onEdit = {
                        viewModel.onDismiss()
                        if (purchase is MyPurchase) actions.onOpenExpense(purchase.expense) else actions.onOpenDraft(purchase.id)
                    },
                    onDismiss = viewModel::onDismiss,
                )
            }
        }
        is EventDialog.Line -> state.dialogLine?.let { line ->
            val account = line.person?.account
            val debt = account?.id?.let(state.balances::get)
            OwedSheet(
                event, line, debt,
                OwedActions(
                    onSettle = { viewModel.onDismiss(); actions.onSettle(line, line.open(debt), state.accountFor(line)) },
                    onOpenDebt = { viewModel.onDismiss(); account?.let { actions.onOpenDebt(it.id) } },
                    onDismiss = viewModel::onDismiss,
                ),
            )
        }
        EventDialog.Balances -> EventBalancesSheet(remember(event) { event.balances() }, viewModel::onDismiss)
        is EventDialog.TakeBack -> state.dialogPurchase?.let { purchase ->
            FinoraAlert(
                title = stringResource(R.string.event_take_back_title),
                text = stringResource(if (purchase is MyPurchase) R.string.event_take_back_mine else R.string.event_take_back_theirs),
                onConfirm = viewModel::onConfirmTakeBack,
                onDismiss = viewModel::onDismiss,
                confirmLabel = stringResource(R.string.event_take_back),
            )
        }
        EventDialog.Delete -> {
            val drafts = event.unsplit.count { it !is MyPurchase }
            val kept = stringResource(R.string.event_delete_body)
            FinoraAlert(
                title = stringResource(R.string.event_delete_title, event.name),
                text = if (drafts == 0) kept else pluralStringResource(R.plurals.event_delete_drafts, drafts, drafts) + " " + kept,
                onConfirm = viewModel::onConfirmDelete,
                onDismiss = viewModel::onDismiss,
                confirmLabel = stringResource(R.string.action_delete),
                destructive = true,
            )
        }
        EventDialog.Expenses -> {
            val expenses by viewModel.expenses.collectAsStateWithLifecycle(null)
            EventExpensesSheet(expenses, viewModel::onSearch, viewModel::addExpenses, viewModel::onDismiss)
        }
    }
}

// ---- Previews ----

@Composable
private fun EventDetailPreview(dark: Boolean, split: Boolean) = PreviewTheme(dark) {
    EventDetailContent(EventDetailUiState(previewEvent(split = split)), EventDetailActions(), {})
}

@Preview(name = "Event, not split · dark", heightDp = 900)
@Composable
private fun EventDetailDarkPreview() = EventDetailPreview(dark = true, split = false)

@Preview(name = "Event, split · light", heightDp = 1100)
@Composable
internal fun EventDetailLightPreview() = EventDetailPreview(dark = false, split = true)

@Preview(name = "Event, Russian · dark", heightDp = 780)
@Composable
private fun EventDetailRussianDarkPreview() = InRussian { EventDetailPreview(dark = true, split = false) }

@Preview(name = "Event, split, Russian · dark", heightDp = 780)
@Composable
private fun EventDetailSplitRussianDarkPreview() = InRussian { EventDetailPreview(dark = true, split = true) }
