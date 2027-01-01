package com.yehor.finora.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.ReorderDragArea
import com.yehor.finora.designsystem.component.list.ReorderHandle
import com.yehor.finora.designsystem.component.list.ReorderableColumn
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.TileIconShape
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.AccountGroup
import com.yehor.finora.domain.account.AccountSection
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.titled
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.convertedMark
import com.yehor.finora.ui.common.SettledFold
import com.yehor.finora.ui.common.titleRes

/**
 * The active accounts in the owner's groups, one card each. Groups are reordered by their titles and accounts within
 * their card; a long press on either starts the mode. Titles are there only with debts, so without them this is the one
 * card it always was.
 */
@Composable
internal fun AccountGroupsList(
    state: AccountsUiState,
    onOpen: (Long) -> Unit,
    onStartReorder: () -> Unit,
    onMove: (AccountGroup, Int, Int) -> Unit,
    onMoveGroup: (Int, Int) -> Unit,
    listState: LazyListState,
    /** Accounts as squares, outside of the mode; debts are always a list. */
    squares: Boolean = false,
) {
    val reordering = state.reordering
    val moveUp = if (reordering) stringResource(R.string.reorder_move_up) else null
    val moveDown = if (reordering) stringResource(R.string.reorder_move_down) else null
    val startReorder: (Int) -> Unit = { if (!reordering) onStartReorder() }
    val titled = state.sections.titled()
    ReorderableColumn(
        items = state.sections,
        key = { it.group },
        onMove = onMoveGroup,
        handleDrag = reordering,
        moveUpLabel = moveUp,
        moveDownLabel = moveDown,
        onDragStart = startReorder,
        // The title is the group's row; the accounts' own column sits beside it.
        dragArea = ReorderDragArea.Row,
        scrollState = listState,
    ) { section, index, _ ->
        Column(if (index > 0) Modifier.padding(top = FinoraSpacing.sm) else Modifier) {
            if (titled) {
                SectionHeader(
                    stringResource(section.group.titleRes()),
                    Modifier.reorderRow().semantics { heading() },
                    trailing = {
                        when {
                            !reordering -> if (section.group == AccountGroup.DEBTS) state.debtTotals?.let { DebtTotalsText(it) }
                            state.sections.size > 1 -> ReorderHandle(Modifier.dragHandle())
                        }
                    },
                )
            }
            if (squares && !reordering && section.group != AccountGroup.DEBTS) {
                AccountSquares(section.open, state.trends, onOpen, onStartReorder.takeIf { state.canReorder })
                return@Column
            }
            // Settled debts are not shown while reordering; a group of only those keeps just its title.
            if (section.open.isNotEmpty() || !reordering) {
                GroupedCard(Modifier.fillMaxWidth()) {
                    ReorderableColumn(
                        items = section.open,
                        key = { it.account.id },
                        onMove = { from, to -> onMove(section.group, from, to) },
                        handleDrag = reordering,
                        moveUpLabel = moveUp,
                        moveDownLabel = moveDown,
                        onDragStart = startReorder,
                        scrollState = listState,
                    ) { item, index, _ ->
                        if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        if (reordering) {
                            AccountReorderRow(item, Modifier.dragHandle())
                        } else {
                            AccountRow(item, state.trends[item.account.id], onOpen, onRestore = null)
                        }
                    }
                    if (!reordering && section.settled.isNotEmpty()) SettledAccounts(section, onOpen)
                }
            }
        }
    }
}

/** "+155 · -40 zł": what is owed to me and what I owe. */
@Composable
internal fun DebtTotalsText(totals: DebtTotals) {
    val negative = MaterialTheme.finance.negative
    Text(
        buildAnnotatedString {
            // One mark for both sums.
            fun sum(part: Estimate) = shortAmount(part.amountMinor, part.currency, signed = true, converted = totals.estimated, marked = false)
            append(convertedMark(totals.estimated))
            totals.owedToMe?.let { append(sum(it)) }
            if (totals.owedToMe != null && totals.iOwe != null) append(" · ")
            totals.iOwe?.let { withStyle(SpanStyle(color = negative)) { append(sum(it)) } }
            append(" ${totals.currency.symbol}")
        },
        style = AmountSmallStyle,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
    )
}

/** The last row of the Debts card; it opens the settled debts in place: indented, smaller icons, grey text. */
@Composable
private fun SettledAccounts(section: AccountSection<AccountWithBalance>, onOpen: (Long) -> Unit) {
    if (section.open.isNotEmpty()) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
    SettledFold(section.settled.size, iconShape = TileIconShape) {
        section.settled.forEach { item ->
            val account = item.account
            val tint = accountTint(account)
            ListRow(
                icon = {
                    RoundIcon(
                        IconCatalog.get(account.icon),
                        tint,
                        size = FinoraSize.badgeSm,
                        shape = TileIconShape,
                    )
                },
                title = account.name,
                subtitle = "${stringResource(account.type.labelRes())} · ${account.currency.code}",
                trailing = {},
                onClick = { onOpen(account.id) },
                role = Role.Button,
                titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Compact edit-mode row: tile, "name · currency" and a trailing drag handle. Not clickable. */
@Composable
internal fun AccountReorderRow(item: AccountWithBalance, handleModifier: Modifier) {
    val a = item.account
    val tint = accountTint(a)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FinoraSize.row)
            .padding(start = FinoraSpacing.md, end = FinoraSpacing.xs, top = FinoraSpacing.sm, bottom = FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        RoundIcon(
            IconCatalog.get(a.icon),
            tint,
            shape = TileIconShape,
        )
        Text(
            "${a.name} · ${a.currency.code}",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        ReorderHandle(handleModifier)
    }
}
