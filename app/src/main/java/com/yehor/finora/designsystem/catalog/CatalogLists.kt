package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.list.ActionTile
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.FinoraVerticalDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance

/** List furniture: the hairline dividers between rows and between figures. */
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
        Text("Switch rows", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        var compare by remember { mutableStateOf(true) }
        var another by remember { mutableStateOf(false) }
        GroupedCard {
            SwitchRow("Compare", compare, { compare = it }, subtitle = "with the previous period")
            FinoraDivider(end = 14.dp)
            SwitchRow("Add another after saving", another, { another = it })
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
