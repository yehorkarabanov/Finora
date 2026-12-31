package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.Overline
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.StickyBar
import com.yehor.finora.designsystem.component.list.AccentCard
import com.yehor.finora.designsystem.component.list.ActionTile
import com.yehor.finora.designsystem.component.list.ChipsRow
import com.yehor.finora.designsystem.component.list.ExpandRow
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.FinoraVerticalDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.ListSlice
import com.yehor.finora.designsystem.component.list.NavigationRow
import com.yehor.finora.designsystem.component.list.NumberedStep
import com.yehor.finora.designsystem.component.list.PartingCard
import com.yehor.finora.designsystem.component.list.ReorderDragArea
import com.yehor.finora.designsystem.component.list.ReorderHandle
import com.yehor.finora.designsystem.component.list.ReorderableColumn
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowChip
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.SheetCard
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.moved
import com.yehor.finora.designsystem.component.list.tintedCardSurface
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance

/** List furniture: the hairline dividers between rows and between figures, and the reorder list. */
@Composable
internal fun ListsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Navigation rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        GroupedCard {
            NavigationRow(AppIcons.Data, "Data", onClick = {}, subtitle = "Backup, restore, export")
            NavigationRow(AppIcons.Delete, "Delete all data", onClick = {}, tint = scheme.error)
            NavigationRow(AppIcons.Export, "Disabled", onClick = {}, enabled = false)
        }
        Text("Dividers", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        GroupedCard {
            ListRow(
                icon = { RoundIcon(AppIcons.Receipt, MaterialTheme.finance.expense) },
                title = "Groceries",
                subtitle = null,
                trailing = {},
                onClick = {},
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            ListRow(
                icon = { RoundIcon(AppIcons.Income, MaterialTheme.finance.income) },
                title = "Salary",
                subtitle = null,
                trailing = {},
                onClick = {},
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            ListRow(
                icon = { RoundIcon(AppIcons.Account, scheme.onSurfaceVariant) },
                title = "Transfer",
                subtitle = null,
                trailing = {},
                onClick = {},
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DividerFigure("Spent", "1 240", Modifier.weight(1f))
            FinoraVerticalDivider()
            DividerFigure("Earned", "2 400", Modifier.weight(1f))
            FinoraVerticalDivider()
            DividerFigure("Moved", "300", Modifier.weight(1f))
        }
        Text("Action tiles", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        EqualColumns(FinoraSpacing.md) {
            ActionTile(AppIcons.Receipt, "Categories", {})
            ActionTile(AppIcons.Income, "Income", {})
            ActionTile(AppIcons.Event, "Events", {}, badge = 2)
        }
        EqualColumns(FinoraSpacing.sm) {
            ActionTile(AppIcons.Account, "Selected", {}, selected = true)
            ActionTile(AppIcons.Income, "Option", {}, selected = false)
            ActionTile(AppIcons.Receipt, "Option", {}, selected = false)
        }
        Text("Numbered steps", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        NumberedStep(1, "Copy the text", text = "This is all the AI will see.")
        NumberedStep(2, "Paste the answer") { SecondaryButton("Paste", {}, Modifier.fillMaxWidth(), icon = AppIcons.Paste) }
        Text("Chips rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        val tints = listOf(scheme.primary, MaterialTheme.finance.income, MaterialTheme.finance.expense)
        GroupedCard {
            ChipsRow(AppIcons.Tag, "Tags", "Any tag", emptyList(), onClick = {})
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            ChipsRow(
                AppIcons.Account, "Accounts", "All accounts",
                listOf("Monobank", "Cash").map { RowChip(it, "Remove", {}) },
                onClick = {},
            )
            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            ChipsRow(
                AppIcons.Tag, "Tags", "Any tag",
                List(8) { RowChip("Tag ${it + 1}", "Remove", {}, tints[it % tints.size]) },
                onClick = {},
                supporting = "Must have all",
                maxChips = 6,
            )
        }
        Text("Switch rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var compare by remember { mutableStateOf(true) }
        var another by remember { mutableStateOf(false) }
        GroupedCard {
            SwitchRow("Compare", compare, { compare = it }, subtitle = "with the previous period")
            FinoraDivider(end = ListRowInset)
            SwitchRow("Add another after saving", another, { another = it })
        }
    }
}

@Composable
internal fun SelectionSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Selectable rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var food by remember { mutableStateOf(true) }
        var rent by remember { mutableStateOf(false) }
        var period by remember { mutableStateOf(1) }
        var tag by remember { mutableStateOf(true) }
        GroupedCard {
            SelectableRow("Food", food, { food = !food }, icon = { RoundIcon(AppIcons.Receipt, scheme.primary) })
            FinoraDivider(end = ListRowInset)
            SelectableRow("Rent", rent, { rent = !rent }, controlAtStart = true, subtitle = "Check at the start")
            FinoraDivider(end = ListRowInset)
            SelectableRow(
                "All categories",
                true,
                {},
                control = RowControl.TriState(ToggleableState.Indeterminate),
            )
            FinoraDivider(end = ListRowInset)
            SelectableRow("Weekly", period == 0, { period = 0 }, control = RowControl.Radio)
            FinoraDivider(end = ListRowInset)
            SelectableRow("Monthly", period == 1, { period = 1 }, control = RowControl.Radio)
            FinoraDivider(end = ListRowInset)
            SelectableRow("Holiday", tag, { tag = !tag }, control = RowControl.None)
            FinoraDivider(end = ListRowInset)
            SelectableRow(
                "By amount",
                false,
                {},
                control = RowControl.Radio,
                enabled = false,
                disabledReason = "Needs one currency",
            )
            FinoraDivider(end = ListRowInset)
            SelectableRow("Cash", true, {}, locked = true, disabledReason = "Used by an account")
            FinoraDivider(end = ListRowInset)
            SelectableRow(
                "Bank",
                true,
                {},
                value = { AmountText("3200.00", AmountSmallStyle, scheme.onSurface, animate = false, symbol = "zł") },
            )
        }
        Text("Expandable rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var settled by remember { mutableStateOf(false) }
        var archived by remember { mutableStateOf(true) }
        GroupedCard {
            ExpandRow({ RoundIcon(AppIcons.Check, scheme.onSurfaceVariant) }, "Settled", "3 accounts", settled, { settled = !settled })
        }
        ExpandRow(
            { RoundIcon(AppIcons.Archive, scheme.onSurfaceVariant) },
            "Archived",
            "1 account",
            archived,
            { archived = !archived },
            outlined = true,
        )
    }
}

@Composable
internal fun ReorderSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Reorder", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var order by remember { mutableStateOf(listOf("Monobank", "Cash", "Savings")) }
        GroupedCard {
            ReorderableColumn(
                items = order,
                key = { it },
                onMove = { from, to -> order = order.moved(from, to) },
                moveUpLabel = "Move up",
                moveDownLabel = "Move down",
            ) { name, index, _ ->
                ListRow(
                    icon = { RoundIcon(AppIcons.Account, scheme.primary) },
                    title = name,
                    subtitle = null,
                    trailing = { ReorderHandle(Modifier.dragHandle()) },
                )
                if (index < order.lastIndex) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
            }
        }
        Text("Nested reorder", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var parents by remember { mutableStateOf(listOf("Food", "Transport")) }
        var children by remember {
            mutableStateOf(mapOf("Food" to listOf("Groceries", "Cafes"), "Transport" to listOf("Fuel", "Taxi")))
        }
        GroupedCard {
            ReorderableColumn(
                items = parents,
                key = { it },
                onMove = { from, to -> parents = parents.moved(from, to) },
                moveUpLabel = "Move up",
                moveDownLabel = "Move down",
                dragArea = ReorderDragArea.Row,
            ) { parent, index, _ ->
                if (index > 0) FinoraDivider(start = ListRowInset, end = ListRowInset)
                ListRow(
                    icon = { RoundIcon(AppIcons.Receipt, scheme.primary) },
                    title = parent,
                    subtitle = null,
                    trailing = { ReorderHandle(Modifier.dragHandle()) },
                    modifier = Modifier.reorderRow(),
                )
                val kids = children.getValue(parent)
                // Beside the parent's row, inside its slot: the lifted parent carries its subtree.
                ReorderableColumn(
                    items = kids,
                    key = { it },
                    onMove = { from, to -> children = children + (parent to kids.moved(from, to)) },
                    moveUpLabel = "Move up",
                    moveDownLabel = "Move down",
                    dragArea = ReorderDragArea.Row,
                ) { child, _, _ ->
                    FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    ListRow(
                        icon = { RoundIcon(AppIcons.Receipt, scheme.secondary) },
                        title = child,
                        subtitle = null,
                        trailing = { ReorderHandle(Modifier.dragHandle()) },
                        modifier = Modifier.reorderRow().padding(start = 24.dp),
                    )
                }
            }
        }
        Text("Parting card", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        PartingCard(listOf("Food", "Rent", "Transport", "Home"), key = { it }, open = { it == "Rent" }) { name ->
            ListRow({ RoundIcon(AppIcons.Category, scheme.primary) }, name, if (name == "Rent") "Open" else null, {})
        }
        Text("Slices", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Column {
            StickyBar { Overline("Today", quiet = true) }
            listOf("Food", "Rent", "Transport").forEachIndexed { index, name ->
                ListSlice(index, 3, Modifier.fillMaxWidth()) {
                    ListRow(
                        icon = { RoundIcon(AppIcons.Receipt, scheme.primary) },
                        title = name,
                        subtitle = null,
                        trailing = {},
                        onClick = {},
                    )
                }
            }
        }
    }
}

/** Cards that are not a [GroupedCard]. */
@Composable
internal fun CardsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Tinted card", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Box(Modifier.fillMaxWidth().tintedCardSurface(scheme.primary).padding(16.dp)) {
            Text("Account header", color = scheme.onSurface)
        }
        Text("Sheet card", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        SheetCard(Modifier.fillMaxWidth()) {
            ListRow(icon = { RoundIcon(AppIcons.Category, scheme.primary) }, title = "Uncategorized", subtitle = null, trailing = {}, onClick = {})
        }
        Text("Accent card", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        AccentCard(Modifier.fillMaxWidth()) {
            Text("Add your first account", Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun DividerFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
