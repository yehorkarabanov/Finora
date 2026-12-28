package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.LinePart
import com.yehor.finora.designsystem.chart.PartsLine
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.display.AvatarPerson
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.event.EventPerson
import com.yehor.finora.domain.event.EventPurchase
import com.yehor.finora.domain.event.MyPurchase
import com.yehor.finora.domain.event.TheirPurchase
import com.yehor.finora.domain.event.draft
import com.yehor.finora.domain.event.isSimple
import com.yehor.finora.domain.event.parties
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.ui.analytics.stepDateLabel
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.MoneyRow
import com.yehor.finora.ui.common.SelectableMoneyRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The purchase a sheet is about: what it was, who paid, when and how much. */
@Composable
private fun PurchaseTitle(purchase: EventPurchase) {
    Text(purchase.title(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    Text(
        "${purchase.paidBy()} · ${purchase.day()} · ${purchase.total.format()}",
        Modifier.padding(bottom = FinoraSpacing.md),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Who shares a [purchase] that isn't split yet. What is chosen here is kept at once and touches no account. */
@Composable
internal fun UnsplitPurchaseSheet(
    purchase: EventPurchase,
    people: List<EventPerson>,
    onToggleParty: (EventPerson?) -> Unit,
    onSplit: () -> Unit,
    onShares: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.event_purchase_edit))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            PurchaseTitle(purchase)
            if (people.isNotEmpty()) {
                PartiesCard {
                    val draft = purchase.draft(people)
                    PurchaseParties(purchase, purchase.parties(people, draft), draft.isSimple(), onToggleParty, onShares)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.lg), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
            PrimaryButton(stringResource(R.string.event_split_this), onSplit)
            SecondaryButton(stringResource(R.string.action_edit), onEdit, Modifier.fillMaxWidth(), icon = AppIcons.Edit)
        }
    }
}

/** Who had what of a split [purchase], and what can still be done with it. */
@Composable
internal fun SplitPurchaseSheet(
    purchase: EventPurchase,
    onOpenExpense: (TransactionItem) -> Unit,
    onSplitAgain: () -> Unit,
    onTakeBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.event_purchase_edit))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            // Scrolls with the shares: a long note must not push the actions off the sheet.
            PurchaseTitle(purchase)
            val shares = shares(purchase)
            val me = MaterialTheme.colorScheme.onSurface
            PartsLine(
                shares.mapIndexed { i, (person, share) -> LinePart(i, share.amountMinor.toDouble(), if (person == myAvatar()) me else person.color) },
                Modifier.padding(horizontal = FinoraSpacing.xs).padding(bottom = FinoraSpacing.md),
                play = true,
            )
            GroupedCard(Modifier.fillMaxWidth()) {
                shares.forEachIndexed { i, (person, share) ->
                    if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    MoneyRow({ Avatar(person) }, person.name, null, listOf(share.format()), amountStyle = AmountSmallStyle)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val expense = when (purchase) {
                is MyPurchase -> purchase.expense
                is TheirPurchase -> purchase.expense
            }
            if (expense != null) SecondaryButton(stringResource(R.string.event_open_expense), { onOpenExpense(expense) }, Modifier.fillMaxWidth())
            // My own expense is split again in its form, where everything else about it is.
            if (purchase is TheirPurchase) SecondaryButton(stringResource(R.string.event_split_again), onSplitAgain, Modifier.fillMaxWidth())
            TextAction(stringResource(R.string.event_take_back), onTakeBack)
        }
    }
}

@Composable
private fun shares(purchase: EventPurchase): List<Pair<AvatarPerson, Money>> {
    val mine = purchase.myShare?.takeIf { it.amountMinor > 0 }?.let { myAvatar() to it }
    return listOfNotNull(mine) + when (purchase) {
        is MyPurchase -> purchase.expense.split?.shares.orEmpty().map { EventPerson.outside(it.account).avatar() to it.share }
        is TheirPurchase -> purchase.split?.shares.orEmpty().map { it.person.avatar() to it.share }
    }
}

/** My latest [expenses] that are in no event yet, to put several into this one at once. */
@Composable
internal fun EventExpensesSheet(
    /** Null until loaded. */
    expenses: List<TransactionItem>?,
    onSearch: (String) -> Unit,
    onAdd: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    FinoraSheet(onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.event_add_saved))
        SearchField(
            query = query,
            onQueryChange = {
                query = it
                onSearch(it)
            },
            placeholder = stringResource(R.string.action_search),
            modifier = Modifier.padding(bottom = FinoraSpacing.sm),
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (expenses == null) return@Column
            if (expenses.isEmpty()) {
                EmptyCard(stringResource(if (query.isBlank()) R.string.event_no_expenses else R.string.picker_no_results), icon = AppIcons.Receipt)
            } else {
                GroupedCard(Modifier.fillMaxWidth()) {
                    expenses.forEachIndexed { i, item ->
                        if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        ExpenseChoice(item, item.id in chosen) { chosen = if (item.id in chosen) chosen - item.id else chosen + item.id }
                    }
                }
            }
        }
        PrimaryButton(
            if (chosen.isEmpty()) stringResource(R.string.event_choose_expenses)
            else pluralStringResource(R.plurals.event_add_expenses, chosen.size, chosen.size),
            onClick = { onAdd(chosen.toSet()) },
            enabled = chosen.isNotEmpty(),
            modifier = Modifier.padding(vertical = FinoraSpacing.lg),
        )
    }
}

@Composable
private fun ExpenseChoice(item: TransactionItem, chosen: Boolean, onToggle: () -> Unit) {
    val category = item.category
    val day = Instant.ofEpochMilli(item.occurredAt).atZone(ZoneId.systemDefault()).toLocalDate()
    SelectableMoneyRow(
        icon = { IconBadge(category?.icon, category?.color, ColorPalette.ACCOUNT_DEFAULT) },
        title = item.description?.takeIf { it.isNotBlank() } ?: category?.name ?: stringResource(R.string.picker_uncategorized),
        subtitle = "${stepDateLabel(day, LocalDate.now())} · ${item.payer.account.name}",
        amount = item.total.format(),
        selected = chosen,
        onClick = onToggle,
        amountStyle = AmountSmallStyle,
    )
}
