package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.EmptyCard
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.BareRows
import com.yehor.finora.designsystem.component.list.LocalBareRows
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.list.fadesBelow
import com.yehor.finora.designsystem.component.list.pickInk
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.CurrencyRegistry

/**
 * Currency chooser in a [FinoraSheet]: [SheetHeader] with [title], a [note] on what it is for, a [SearchField] and radio rows in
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
    recent: List<Currency> = emptyList(),
    title: String = stringResource(if (hasDots()) R.string.account_form_currency else R.string.account_form_currency_choose),
    note: String? = null,
) {
    FinoraSheet(onDismiss = onDismiss, modifier = modifier) {
        CurrencyPickerContent(selected, onSelect, title, currencies, Modifier.fillMaxHeight(0.9f), recent, note)
    }
}

/** One row of the list, as the guide draws it on its phone. */
@Composable
internal fun CurrencyRowPicture(currency: Currency, name: String, selected: Boolean, shape: Shape) =
    CurrencyRow(currency, name, selected, shape, onClick = {})

/** The sheet body, without the sheet, so the catalog can show it inline. */
@Composable
internal fun CurrencyPickerContent(
    selected: Currency?,
    onSelect: (Currency) -> Unit,
    title: String,
    currencies: List<Currency>,
    modifier: Modifier = Modifier,
    recent: List<Currency> = emptyList(),
    note: String? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val nameOf = rememberCurrencyName()
    val matches = remember(query, currencies, nameOf) { filterCurrencies(currencies, query, nameOf) }
    val sections = remember(query, currencies, recent, selected, nameOf) { currencySections(currencies, selected, recent, query, nameOf) }
    val current = sections.current
    val rest = sections.rest
    Column(modifier) {
        SheetHeader(title)
        if (note != null) {
            Text(
                note,
                Modifier.padding(bottom = FinoraSpacing.md),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.account_form_currency_search),
            modifier = Modifier.padding(bottom = FinoraSpacing.sm),
        )
        if (matches.isEmpty()) {
            EmptyCard(stringResource(R.string.settings_currency_no_results), icon = AppIcons.SearchEmpty)
        } else {
            val list = rememberLazyListState()
            BareRows { LazyColumn(
                Modifier.selectableGroup().fadesBelow { list.canScrollForward },
                list,
                // Every row brings the 4dp to the next one, so a title keeps the gaps it has over any other card.
                contentPadding = PaddingValues(bottom = FinoraSpacing.md),
            ) {
                if (current != null) {
                    item(key = "current") {
                        CurrencyRow(current, nameOf(current), selected = true, shape = sliceShape(0, 1), onClick = { onSelect(current) })
                    }
                    if (sections.recent.isEmpty()) item(key = "gap") { Spacer(Modifier.height(FinoraSpacing.md)) }
                }
                if (sections.recent.isNotEmpty()) {
                    item(key = "recent-header") {
                        SectionHeader(stringResource(R.string.currency_picker_recent), if (current != null) Modifier.padding(top = FinoraSpacing.xs) else Modifier)
                    }
                    itemsIndexed(sections.recent, key = { _, c -> "recent-${c.code}" }) { index, currency ->
                        CurrencyRow(
                            currency,
                            nameOf(currency),
                            selected = false,
                            shape = sliceShape(index, sections.recent.size),
                            onClick = { onSelect(currency) },
                        )
                    }
                    item(key = "all-header") { SectionHeader(stringResource(R.string.currency_picker_all), Modifier.padding(top = FinoraSpacing.xs)) }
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
            } }
        }
    }
}

@Composable
private fun CurrencyRow(currency: Currency, name: String, selected: Boolean, shape: Shape, onClick: () -> Unit) {
    if (LocalBareRows.current) {
        CurrencyLine(currency, name, selected, onClick)
        return
    }
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.xs)) {
        SelectableRow(
            title = "${currency.code} · $name",
            selected = selected,
            onClick = onClick,
            control = RowControl.Radio,
        )
    }
}

/** The code in a column of its own, as wide as the text is large, the name, and at the end the sign, where the currency has one. */
@Composable
private fun CurrencyLine(currency: Currency, name: String, selected: Boolean, onClick: () -> Unit) {
    val ink = pickInk(selected).takeOrElse { MaterialTheme.colorScheme.onSurface }
    SelectableRow(
        title = name,
        selected = selected,
        onClick = onClick,
        control = RowControl.Radio,
        icon = { Text(currency.code, Modifier.widthIn(min = with(LocalDensity.current) { Dimens.Sheet.CurrencyCodeWidth.toDp() }), style = MaterialTheme.typography.labelLarge, color = ink) },
        value = { if (currency.symbol != currency.code) Text(currency.symbol, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) },
    )
}

internal const val RECENT_CURRENCY_LIMIT = 5

/** The picker's groups: the selected [current], up to [RECENT_CURRENCY_LIMIT] [recent], and everything [rest]. */
internal data class CurrencySections(val current: Currency?, val recent: List<Currency>, val rest: List<Currency>)

/**
 * Splits [currencies] for the picker. Blank [query]: the [selected] currency (if listed), then [recent]
 * (recency order, only listed currencies, selected excluded, at most [RECENT_CURRENCY_LIMIT]), then the
 * rest with neither repeated. With a query only [filterCurrencies] results are returned, in `rest`.
 */
internal fun currencySections(
    currencies: List<Currency>,
    selected: Currency?,
    recent: List<Currency>,
    query: String,
    nameOf: (Currency) -> String = { it.name },
): CurrencySections {
    if (query.isNotBlank()) return CurrencySections(null, emptyList(), filterCurrencies(currencies, query, nameOf))
    val listed = currencies.mapTo(HashSet()) { it.code }
    val current = selected?.takeIf { it.code in listed }?.let { s -> currencies.first { it.code == s.code } }
    val shownRecent = recent.filter { it.code in listed && it.code != current?.code }.take(RECENT_CURRENCY_LIMIT)
    val used = shownRecent.mapTo(HashSet()) { it.code }.also { s -> current?.let { s += it.code } }
    return CurrencySections(current, shownRecent, currencies.filter { it.code !in used })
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
