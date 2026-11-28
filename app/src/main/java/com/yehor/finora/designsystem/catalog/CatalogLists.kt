package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.list.ActionTile
import com.yehor.finora.designsystem.component.list.ChipsRow
import com.yehor.finora.designsystem.component.list.RowChip
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.FinoraVerticalDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ReorderDragArea
import com.yehor.finora.designsystem.component.list.ReorderableColumn
import com.yehor.finora.designsystem.component.list.moved
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/** List furniture: the hairline dividers between rows and between figures, and the reorder list. */
@Composable
internal fun ListsSection(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Dividers", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        GroupedCard {
            ListRow(
                icon = { RoundIcon(AppIcons.Receipt, MaterialTheme.finance.expense) },
                title = "Groceries",
                subtitle = null,
                trailing = {},
                onClick = {},
            )
            FinoraDivider(start = 62.dp, end = 14.dp)
            ListRow(
                icon = { RoundIcon(AppIcons.Income, MaterialTheme.finance.income) },
                title = "Salary",
                subtitle = null,
                trailing = {},
                onClick = {},
            )
            FinoraDivider(start = 62.dp, end = 14.dp)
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
            FinoraVerticalDivider(height = 36.dp)
            DividerFigure("Earned", "2 400", Modifier.weight(1f))
            FinoraVerticalDivider(height = 36.dp)
            DividerFigure("Moved", "300", Modifier.weight(1f))
        }
        Text("Action tiles", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionTile(AppIcons.Receipt, "Categories", {}, Modifier.weight(1f))
            ActionTile(AppIcons.Income, "Income", {}, Modifier.weight(1f))
            ActionTile(AppIcons.Account, "Accounts", {}, Modifier.weight(1f))
        }
        Text("Chips rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        val tints = listOf(scheme.primary, MaterialTheme.finance.income, MaterialTheme.finance.expense)
        GroupedCard {
            ChipsRow(AppIcons.Tag, "Tags", "Any tag", emptyList(), onClick = {})
            FinoraDivider(start = 62.dp, end = 14.dp)
            ChipsRow(
                AppIcons.Account, "Accounts", "All accounts",
                listOf("Monobank", "Cash").map { RowChip(it, "Remove", {}) },
                onClick = {},
            )
            FinoraDivider(start = 62.dp, end = 14.dp)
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
            FinoraDivider(end = 14.dp)
            SwitchRow("Add another after saving", another, { another = it })
        }
        Text("Selectable rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var food by remember { mutableStateOf(true) }
        var rent by remember { mutableStateOf(false) }
        var period by remember { mutableStateOf(1) }
        var tag by remember { mutableStateOf(true) }
        GroupedCard {
            SelectableRow("Food", food, { food = !food }, icon = { RoundIcon(AppIcons.Receipt, scheme.primary) })
            FinoraDivider(end = 14.dp)
            SelectableRow("Rent", rent, { rent = !rent }, controlAtStart = true, subtitle = "Check at the start")
            FinoraDivider(end = 14.dp)
            SelectableRow(
                "All categories",
                true,
                {},
                control = RowControl.TriState(ToggleableState.Indeterminate),
            )
            FinoraDivider(end = 14.dp)
            SelectableRow("Weekly", period == 0, { period = 0 }, control = RowControl.Radio)
            FinoraDivider(end = 14.dp)
            SelectableRow("Monthly", period == 1, { period = 1 }, control = RowControl.Radio)
            FinoraDivider(end = 14.dp)
            SelectableRow("Holiday", tag, { tag = !tag }, control = RowControl.None)
            FinoraDivider(end = 14.dp)
            SelectableRow(
                "By amount",
                false,
                {},
                control = RowControl.Radio,
                enabled = false,
                disabledReason = "Needs one currency",
            )
            FinoraDivider(end = 14.dp)
            SelectableRow("Cash", true, {}, locked = true, disabledReason = "Used by an account")
        }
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
                    trailing = {
                        Box(Modifier.size(48.dp).dragHandle(), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.DragHandle, contentDescription = null, tint = scheme.onSurfaceVariant)
                        }
                    },
                )
                if (index < order.lastIndex) FinoraDivider(start = 62.dp, end = 14.dp)
            }
        }
        Text("Nested reorder", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var parents by remember { mutableStateOf(listOf("Food", "Transport")) }
        var children by remember {
            mutableStateOf(mapOf("Food" to listOf("Groceries", "Cafes"), "Transport" to listOf("Fuel", "Taxi")))
        }
        val handle = @Composable { modifier: Modifier ->
            Box(Modifier.size(48.dp).then(modifier), contentAlignment = Alignment.Center) {
                Icon(AppIcons.DragHandle, contentDescription = null, tint = scheme.onSurfaceVariant)
            }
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
                if (index > 0) FinoraDivider(start = 14.dp, end = 14.dp)
                ListRow(
                    icon = { RoundIcon(AppIcons.Receipt, scheme.primary) },
                    title = parent,
                    subtitle = null,
                    trailing = { handle(Modifier.dragHandle()) },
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
                    FinoraDivider(start = 62.dp, end = 14.dp)
                    ListRow(
                        icon = { RoundIcon(AppIcons.Receipt, scheme.secondary) },
                        title = child,
                        subtitle = null,
                        trailing = { handle(Modifier.dragHandle()) },
                        modifier = Modifier.reorderRow().padding(start = 24.dp),
                    )
                }
            }
        }
        Text("Slices", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf("Food", "Rent", "Transport").forEachIndexed { index, name ->
                val shape = sliceShape(index, 3)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(scheme.surfaceContainer, shape)
                        .border(hairline(MaterialTheme.finance.isDark), shape),
                ) {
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

@Composable
private fun DividerFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
