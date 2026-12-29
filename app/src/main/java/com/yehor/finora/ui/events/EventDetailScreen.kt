package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.yehor.finora.designsystem.chart.SplitBar
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.dialog.FinoraAlert
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.display.AvatarStack
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.LabeledFigure
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.TitledSection
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventTransfer
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.event.balances
import com.yehor.finora.domain.event.isFolded
import com.yehor.finora.domain.event.isSettled
import com.yehor.finora.domain.event.openLines
import com.yehor.finora.domain.event.owed
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.MoneyRow
import com.yehor.finora.ui.common.isLargeText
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
        // Remembered: a new list would register the button anew on every recomposition.
        val dial = remember(actions, onOpen, saved, theirs, mine) {
            listOf(
                SpeedDialItem(saved, AppIcons.Receipt) { onOpen(EventDialog.Expenses) },
                SpeedDialItem(theirs, AppIcons.People, actions.onAddTheirs),
                SpeedDialItem(mine, AppIcons.Expense, actions.onAddMine),
            )
        }
        BindShellFab(listState, dial, stringResource(R.string.event_purchase_new)) {}
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
        if (event == null) return@Scaffold
        val owed = event.owed()
        val reduceMotion = rememberReduceMotion()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = PaddingValues(
                start = FinoraSpacing.xl, end = FinoraSpacing.xl, top = FinoraSpacing.sm,
                bottom = shellBottomPadding + FinoraSpacing.sm + ShellFabClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.lg),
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
    GroupedCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            val spent = stringResource(R.string.event_spent_together)
            val myPart = event.myPart
            when {
                event.totals.isEmpty() -> {
                    Overline(spent)
                    Text(stringResource(R.string.event_no_purchases_yet), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                myPart.isEmpty() -> HeroFigure(spent, event.totals)
                else -> EqualColumns(FinoraSpacing.lg, Modifier.fillMaxWidth()) {
                    HeroFigure(spent, event.totals)
                    HeroFigure(stringResource(if (event.isOpen) R.string.event_my_share_so_far else R.string.split_my_share), myPart)
                }
            }
            if (event.purchases.isNotEmpty()) EventProgress(event, state)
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

/** Money of the event, one line per currency. */
@Composable
private fun HeroFigure(label: String, amounts: List<Money>) = LabeledFigure(
    label,
    value = {
        Column {
            amounts.forEach { AmountText(it.format(), MaterialTheme.typography.headlineMedium, MaterialTheme.colorScheme.onSurface, Modifier.shrinkToFit()) }
        }
    },
    alignment = Alignment.Start,
)

/** "1 of 3 split", then "Everything is split · you get 216.00 zł", then that nothing is left to do. */
@Composable
private fun EventProgress(event: Event, state: EventDetailUiState) {
    val scheme = MaterialTheme.colorScheme
    val done = event.purchases.size - event.unsplit.size
    SplitBar(listOf(done.toFloat() to scheme.primary, event.unsplit.size.toFloat() to scheme.surfaceContainerHighest))
    Text(
        when {
            event.isOpen -> stringResource(R.string.event_progress, done, event.purchases.size)
            // Alone, there was nobody to pay anything back.
            event.isSettled(state.balances::get) -> stringResource(if (event.people.isEmpty()) R.string.event_all_split else R.string.event_all_settled)
            else -> listOfNotNull(stringResource(R.string.event_all_split), event.moneyText(state.balances::get)).joinToString(" · ")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
    )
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
        title = if (event.people.isEmpty()) stringResource(R.string.event_add_people) else pluralStringResource(R.plurals.event_people_with_me, people, people),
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
                if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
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
internal class OwedModifiers(
    val line: (Owed) -> Modifier = { Modifier },
    val routes: Modifier = Modifier,
    val fewest: Modifier = Modifier,
    val share: Modifier = Modifier,
)

/** Who owes whom so far, who settles through whom, the switch that folds the debts, and the text for the group chat. */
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
        // Between two people there is nobody else to settle through.
        if (event.people.size > 1 || !event.routes.isEmpty) {
            GroupedCard(modifiers.routes.fillMaxWidth().padding(top = FinoraSpacing.sm)) {
                NavigationRow(
                    AppIcons.People,
                    stringResource(R.string.debt_transfer),
                    { onOpen(EventDialog.Routes) },
                    subtitle = routesText(event) ?: stringResource(R.string.event_routes_offer),
                )
            }
        }
        if (event.fewestTransfers || state.fewest != null) {
            GroupedCard(modifiers.fewest.fillMaxWidth()) {
                SwitchRow(
                    title = stringResource(R.string.event_fewest),
                    checked = event.fewestTransfers,
                    onCheckedChange = onFewestTransfers,
                    subtitle = state.fewest?.takeIf { !event.fewestTransfers }?.let { (now, folded) -> stringResource(R.string.event_fewest_offer, folded, now) }
                        ?: stringResource(if (event.isFolded(state.balances::get)) R.string.event_fewest_on else R.string.event_fewest_none),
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
                if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                val person = requireNotNull(transfer.from ?: transfer.to)
                MoneyRow(
                    icon = { Avatar(person.avatar()) },
                    title = Owed(transfer.from, transfer.to, transfer.sent).text(),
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
                    onTransferDebt = { viewModel.open(EventDialog.Routes) },
                    onDismiss = viewModel::onDismiss,
                ),
            )
        }
        EventDialog.Balances -> EventBalancesSheet(remember(event) { event.balances() }, viewModel::onDismiss)
        EventDialog.Routes -> SettleRoutesSheet(event, state.balances::get, viewModel::onRoutes, viewModel::onDismiss)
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
private fun EventDetailLightPreview() = EventDetailPreview(dark = false, split = true)
