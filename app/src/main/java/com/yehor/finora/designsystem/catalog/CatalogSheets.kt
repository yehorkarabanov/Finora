package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerContent
import com.yehor.finora.designsystem.component.sheet.DetailsSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.component.sheet.SheetScrim
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.money.CurrencyRegistry

@Composable
internal fun SheetsSection(modifier: Modifier = Modifier) {
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Sheet header", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        SheetHeader("Categories", trailing = { TextAction("Clear", onClick = {}) })
        SheetHeader("Categories")
        Text("Details sheet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        DetailsSheet(
            onDismiss = {},
            handleLabel = "Details",
            maxHeight = 420.dp,
            scroll = rememberScrollState(),
            header = {
                Row(Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Details",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Expense", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            footer = { PrimaryButton("Save", onClick = {}) },
        ) {
            GroupedCard {
                ListRow(
                    icon = { RoundIcon(AppIcons.Receipt, finance.expense) },
                    title = "Groceries",
                    subtitle = "Cash",
                    trailing = {},
                    onClick = {},
                )
                ListRow(
                    icon = { RoundIcon(AppIcons.Income, finance.income) },
                    title = "Salary",
                    subtitle = null,
                    trailing = {},
                    onClick = {},
                )
            }
        }
        Text("Currency picker", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        CurrencyPickerContent(
            selected = CurrencyRegistry.get("USD"),
            onSelect = {},
            title = "Choose currency",
            currencies = CurrencyRegistry.all.take(6),
            modifier = Modifier.height(320.dp),
        )
        Text("Sheet scrim", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Box(Modifier
            .fillMaxWidth()
            .height(120.dp)) {
            GroupedCard(Modifier.align(Alignment.Center)) {
                ListRow(
                    icon = { RoundIcon(AppIcons.Receipt, finance.expense) },
                    title = "Groceries",
                    subtitle = "Cash",
                    trailing = {},
                    onClick = {},
                )
            }
            SheetScrim(onClick = {})
        }
    }
}
