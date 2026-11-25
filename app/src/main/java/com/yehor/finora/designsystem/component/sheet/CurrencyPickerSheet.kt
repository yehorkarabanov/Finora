package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry

/**
 * Currency chooser in a [FinoraSheet]: [SheetHeader] with [title], a [SearchField] and radio rows in
 * connected slices, with names in the app's language. Without a query, the [selected] currency comes
 * first in its own group. [onSelect] is called for the tapped currency; closing the sheet is the caller's job.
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
    val nameOf = rememberCurrencyName()
    val matches = remember(query, currencies, nameOf) { filterCurrencies(currencies, query, nameOf) }
    val current = selected?.takeIf { query.isBlank() }?.let { s -> currencies.firstOrNull { it.code == s.code } }
    val rest = if (current == null) matches else matches.filter { it.code != current.code }
    Column(modifier) {
        SheetHeader(title)
        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.account_form_currency_search),
            modifier = Modifier.padding(vertical = 12.dp),
        )
        if (matches.isEmpty()) {
            EmptyCard(stringResource(R.string.settings_currency_no_results), icon = AppIcons.SearchEmpty)
        } else {
            LazyColumn(
                Modifier.selectableGroup(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (current != null) {
                    item(key = "current") {
                        CurrencyRow(current, nameOf(current), selected = true, shape = sliceShape(0, 1), onClick = { onSelect(current) })
                    }
                    item(key = "gap") { Spacer(Modifier.height(10.dp)) }
                }
                itemsIndexed(rest, key = { _, c -> c.code }) { index, currency ->
                    CurrencyRow(
                        currency,
                        nameOf(currency),
                        selected = currency.code == selected?.code,
                        shape = sliceShape(index, rest.size),
                        onClick = { onSelect(currency) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrencyRow(currency: Currency, name: String, selected: Boolean, shape: Shape, onClick: () -> Unit) {
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        SelectableRow(
            title = "${currency.code} · $name",
            selected = selected,
            onClick = onClick,
            control = RowControl.Radio,
        )
    }
}

/**
 * Currencies whose code or name ([nameOf], the registry name by default) contains [query] (trimmed,
 * case-insensitive). A blank query keeps everything. Exact code matches come first, then code prefix
 * matches, then the rest in the original order. The registry's English name matches too.
 */
internal fun filterCurrencies(all: List<Currency>, query: String, nameOf: (Currency) -> String = { it.name }): List<Currency> {
    val q = query.trim()
    if (q.isEmpty()) return all
    val matches = all.filter {
        it.code.contains(q, ignoreCase = true) || it.name.contains(q, ignoreCase = true) || nameOf(it).contains(q, ignoreCase = true)
    }
    return matches.sortedBy {
        when {
            it.code.equals(q, ignoreCase = true) -> 0
            it.code.startsWith(q, ignoreCase = true) -> 1
            else -> 2
        }
    }
}
