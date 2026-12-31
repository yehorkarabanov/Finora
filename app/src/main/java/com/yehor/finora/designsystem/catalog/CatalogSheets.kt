package com.yehor.finora.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.CurrencyPickerContent
import com.yehor.finora.designsystem.component.sheet.DateRangeResult
import com.yehor.finora.designsystem.component.sheet.DateTimeContent
import com.yehor.finora.designsystem.component.sheet.DetailsSheet
import com.yehor.finora.designsystem.component.sheet.FinoraSheetBody
import com.yehor.finora.designsystem.component.sheet.FinoraSheetShape
import com.yehor.finora.designsystem.component.sheet.QuickRange
import com.yehor.finora.designsystem.component.sheet.RangeWheelsContent
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.component.sheet.SheetScrim
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.money.CurrencyRegistry
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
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
        Text("Sheet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = FinoraSheetShape) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                BottomSheetDefaults.DragHandle()
                FinoraSheetBody {
                    SheetHeader("Period", trailing = { TextAction("Done", onClick = {}) })
                    SelectableRow("This month", selected = true, onClick = {}, control = RowControl.Radio)
                    SelectableRow("Last 3 months", selected = false, onClick = {}, control = RowControl.Radio)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
internal fun SheetWheelsSection(modifier: Modifier = Modifier) {
    val finance = MaterialTheme.finance
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Range wheels", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        RangeWheelsContent(
            initial = DateRangeResult.Months(YearMonth.of(2025, 11), YearMonth.of(2026, 2)),
            today = LocalDate.of(2026, 11, 10),
            earliest = LocalDate.of(2026, 11, 10).minusYears(3),
            quickOptions = listOf(
                QuickRange("This month", DateRangeResult.Months(YearMonth.of(2026, 11), YearMonth.of(2026, 11))) {},
                QuickRange("Last 3 months", DateRangeResult.Months(YearMonth.of(2026, 9), YearMonth.of(2026, 11))) {},
            ),
            onConfirm = {},
            showExactDates = true,
        )
        Text("Date and time", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        DateTimeContent(
            date = LocalDate.of(2026, 11, 24),
            time = LocalTime.of(9, 30),
            maxDate = LocalDate.of(2026, 11, 25),
            now = LocalDateTime.of(2026, 11, 25, 14, 0),
            onConfirm = { _, _ -> },
        )
        Text("Currency picker", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        CurrencyPickerContent(
            selected = CurrencyRegistry.get("USD"),
            onSelect = {},
            title = "Choose currency",
            currencies = CurrencyRegistry.all.filter { it.code in setOf("USD", "EUR", "PLN", "GBP", "CHF", "UAH") },
            recent = listOf("EUR", "PLN").map(CurrencyRegistry::get),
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
