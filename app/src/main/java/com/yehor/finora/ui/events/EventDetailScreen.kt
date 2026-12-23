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
import com.yehor.finora.designsystem.component.display.AvatarStack
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.menu.MenuAction
import com.yehor.finora.designsystem.component.menu.MoreMenuButton
import com.yehor.finora.designsystem.component.navigation.SpeedDialItem
import com.yehor.finora.designsystem.component.navigation.TopBar
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.listItemMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.event.Event
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.EventState
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.Owed
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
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
    /** Splits everything that isn't split, or one purchase again. */
    val onSplit: (purchaseId: Long?) -> Unit = {},
    val onSplitWithAi: () -> Unit = {},
)

@Composable
fun EventDetailScreen(actions: EventDetailActions, viewModel: EventDetailViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.isMissing) { if (state.isMissing) actions.onBack() }
    EventDetailContent(state, actions, viewModel::open)
    EventDialogs(state, actions, viewModel)
}

@Composable
internal fun EventDetailContent(state: EventDetailUiState, actions: EventDetailActions, onOpen: (EventDialog) -> Unit) {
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
            item(key = "hero") { EventHero(event, actions) }
            val unsplit = event.unsplit
            val split = event.purchases.filter { it.isSplit }
            if (event.purchases.isEmpty()) {
                item(key = "empty") { EmptyCard(stringResource(R.string.event_no_purchases), icon = AppIcons.Receipt) }
            }
            if (unsplit.isNotEmpty()) {
                item(key = "unsplit") {
                    Box(listItemMotion(reduceMotion)) {
                        PurchaseGroup(stringResource(R.string.events_open), unsplit) { purchase ->
                            if (purchase is MyPurchase) actions.onOpenExpense(purchase.expense) else actions.onOpenDraft(purchase.id)
                        }
                    }
                }
            }
            if (owed.isNotEmpty()) {
                item(key = "owed") { Box(listItemMotion(reduceMotion)) { OwedSection(event, owed, state, actions) } }
            }
            if (split.isNotEmpty()) {
                item(key = "split") {
                    Box(listItemMotion(reduceMotion)) {
                        PurchaseGroup(stringResource(R.string.events_done), split) { onOpen(EventDialog.Purchase(it.id)) }
                    }
                }
            }
        }
    }
}

/** What was spent together, by whom, how much of it is split, and the two ways to split the rest. */
@Composable
private fun EventHero(event: Event, actions: EventDetailActions) {
    val scheme = MaterialTheme.colorScheme
    val done = event.purchases.size - event.unsplit.size
    GroupedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(FinoraSpacing.xl), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            Overline(stringResource(R.string.event_spent_together))
            if (event.totals.isEmpty()) {
                Text(stringResource(R.string.event_state_empty), style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
            } else {
                event.totals.forEach { AmountText(it.format(), MaterialTheme.typography.headlineMedium, scheme.onSurface, Modifier.shrinkToFit()) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                AvatarStack(event.people.map { it.avatar() })
                val people = event.people.size + 1
                Text(
                    if (event.people.isEmpty()) stringResource(R.string.event_only_me)
                    else pluralStringResource(R.plurals.event_people_with_me, people, people),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (event.people.isEmpty()) {
                SecondaryButton(stringResource(R.string.event_add_people), actions.onEdit, Modifier.fillMaxWidth(), icon = AppIcons.AddPeople)
            }
            if (event.purchases.isNotEmpty()) {
                SplitBar(listOf(done.toFloat() to scheme.primary, event.unsplit.size.toFloat() to scheme.surfaceContainerHighest))
                Text(
                    if (event.state == EventState.SPLIT) stringResource(R.string.event_all_split)
                    else stringResource(R.string.event_progress, done, event.purchases.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (event.unsplit.isNotEmpty() && event.people.isNotEmpty()) {
                PrimaryButton(pluralStringResource(R.plurals.event_split_cta, event.unsplit.size, event.unsplit.size), { actions.onSplit(null) })
                SecondaryButton(stringResource(R.string.event_split_ai), actions.onSplitWithAi, Modifier.fillMaxWidth(), icon = AppIcons.Ai)
            }
        }
    }
}

@Composable
private fun PurchaseGroup(title: String, purchases: List<EventPurchase>, onOpen: (EventPurchase) -> Unit) {
    Column {
        SectionHeader(title)
        GroupedCard(Modifier.fillMaxWidth()) {
            purchases.forEachIndexed { i, purchase ->
                if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                PurchaseRow(purchase) { onOpen(purchase) }
            }
        }
    }
}

/** "Pizza / Vadym paid · 31 Dec / 120.00 zł", with my share under the amount once it is split. */
@Composable
internal fun PurchaseRow(purchase: EventPurchase, onClick: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    ListRow(
        icon = { PurchaseIcon(purchase) },
        title = purchase.title(),
        subtitle = "${purchase.paidBy()} · ${purchase.day()}",
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                AmountText(purchase.total.format(), AmountStyle, scheme.onSurface, animate = false)
                val mine = purchase.myShare
                Text(
                    when {
                        mine != null -> stringResource(R.string.split_my_share_value, mine.format())
                        purchase is MyPurchase -> stringResource(R.string.event_mark_unsplit)
                        else -> stringResource(R.string.event_draft)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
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

/** Who owes whom so far, and the text for the group chat. */
@Composable
private fun OwedSection(event: Event, owed: List<Owed>, state: EventDetailUiState, actions: EventDetailActions) {
    val context = LocalContext.current
    val text = owedText(event, owed)
    val share = stringResource(R.string.event_share_result)
    Column {
        SectionHeader(
            stringResource(R.string.event_owed_title),
            actionLabel = stringResource(R.string.event_share),
            onAction = { AiApps.shareText(context, text, share) },
        )
        OwedLists(owed, debtNow = { person -> person.account?.id?.let(state.balances::get) }, onOpenDebt = actions.onOpenDebt)
    }
}

/** The result as a message: the event's name, then a line per debt. */
@Composable
private fun owedText(event: Event, owed: List<Owed>): String =
    (listOf(event.name, "") + owed.map { "${it.text()}: ${it.amount.format()}" }).joinToString("\n")

@Composable
private fun EventDialogs(state: EventDetailUiState, actions: EventDetailActions, viewModel: EventDetailViewModel) {
    val event = state.event ?: return
    when (state.dialog) {
        null -> Unit
        is EventDialog.Purchase -> state.dialogPurchase?.let { purchase ->
            SplitPurchaseSheet(
                purchase = purchase,
                onOpenExpense = { viewModel.onDismiss(); actions.onOpenExpense(it) },
                onSplitAgain = { viewModel.onDismiss(); actions.onSplit(purchase.id) },
                onTakeBack = { viewModel.open(EventDialog.TakeBack(purchase.id)) },
                onDismiss = viewModel::onDismiss,
            )
        }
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
            val expenses by viewModel.expenses.collectAsStateWithLifecycle(emptyList())
            EventExpensesSheet(expenses, viewModel::onSearch, viewModel::addExpenses, viewModel::onDismiss)
        }
    }
}

// ---- Previews ----

@Composable
private fun EventDetailPreview(dark: Boolean, split: Boolean) = PreviewTheme(dark) {
    EventDetailContent(EventDetailUiState(previewEvent(split = split)), EventDetailActions()) {}
}

@Preview(name = "Event, not split · dark", heightDp = 900)
@Composable
private fun EventDetailDarkPreview() = EventDetailPreview(dark = true, split = false)

@Preview(name = "Event, split · light", heightDp = 1100)
@Composable
private fun EventDetailLightPreview() = EventDetailPreview(dark = false, split = true)
