package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry

/**
 * Currency chooser in a [FinoraSheet]: [SheetHeader] with [title], a [SearchField] and one list of
 * radio rows. [onSelect] is called for the tapped currency; closing the sheet is the caller's job.
 */
@Composable
fun CurrencyPickerSheet(
    selected: Currency?,
    onSelect: (Currency) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    currencies: List<Currency> = CurrencyRegistry.all,
    title: String = stringResource(R.string.account_form_currency_choose),
) {
    FinoraSheet(onDismiss = onDismiss, modifier = modifier) {
        CurrencyPickerContent(selected, onSelect, title, currencies, Modifier.fillMaxHeight(0.9f))
    }
}

/** The sheet body, without the sheet, so the catalog can show it inline. */
@Composable
internal fun CurrencyPickerContent(
    selected: Currency?,
    onSelect: (Currency) -> Unit,
    title: String,
    currencies: List<Currency>,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, currencies) { filterCurrencies(currencies, query) }
    Column(modifier) {
        SheetHeader(title)
        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.account_form_currency_search),
            modifier = Modifier.padding(vertical = 12.dp),
        )
        if (matches.isEmpty()) {
            Text(
                stringResource(R.string.settings_currency_no_results),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            // One list; sections (e.g. most used) can be added above the results later.
            LazyColumn(Modifier.selectableGroup()) {
                items(matches, key = { it.code }) { currency ->
                    SelectableRow(
                        title = "${currency.code} · ${currency.name}",
                        selected = currency.code == selected?.code,
                        onClick = { onSelect(currency) },
                        control = RowControl.Radio,
                    )
                }
            }
        }
    }
}

/**
 * Currencies whose code or name contains [query] (trimmed, case-insensitive). A blank query keeps
 * everything. Exact code matches come first, then code prefix matches, then the rest in the
 * original order.
 */
internal fun filterCurrencies(all: List<Currency>, query: String): List<Currency> {
    val q = query.trim()
    if (q.isEmpty()) return all
    val matches = all.filter { it.code.contains(q, ignoreCase = true) || it.name.contains(q, ignoreCase = true) }
    return matches.sortedBy {
        when {
            it.code.equals(q, ignoreCase = true) -> 0
            it.code.startsWith(q, ignoreCase = true) -> 1
            else -> 2
        }
    }
}
