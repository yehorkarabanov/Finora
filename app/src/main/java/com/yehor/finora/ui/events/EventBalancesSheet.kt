package com.yehor.finora.ui.events

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.chart.DifferenceLine
import com.yehor.finora.designsystem.component.display.Avatar
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.event.EventBalance
import com.yehor.finora.domain.event.balances
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.ui.analytics.signedMoney
import com.yehor.finora.ui.common.MoneyRow
import kotlin.math.abs

/** Everybody's part in what is split: what they paid, what they had, and the difference that "who owes whom" settles. */
@Composable
internal fun EventBalancesSheet(balances: List<EventBalance>, onDismiss: () -> Unit) {
    FinoraSheet(onDismiss = onDismiss) { EventBalancesContent(balances) }
}

@Composable
internal fun EventBalancesContent(balances: List<EventBalance>, modifier: Modifier = Modifier) {
    Column(modifier) {
        SheetHeader(stringResource(R.string.event_balances_title))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            val largest = remember(balances) { balances.largest() }
            GroupedCard(Modifier.fillMaxWidth()) {
                balances.forEachIndexed { i, balance ->
                    if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    val person = avatarOf(balance.person)
                    val difference = balance.difference
                    val paid = stringResource(R.string.event_balance_paid, balance.paid.format())
                    val had = stringResource(R.string.event_balance_had, balance.had.format())
                    // A large text has a line for each, so that no amount is cut.
                    val large = isLargeText()
                    MoneyRow(
                        icon = { Avatar(person) },
                        title = person.name,
                        subtitle = if (large) paid else "$paid · $had",
                        note = had.takeIf { large },
                        amounts = listOf(signedMoney(difference)),
                        // Getting my own money back is no income, and what others owe is not my minus.
                        amountColor = when {
                            difference.amountMinor == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                            difference.amountMinor < 0 && balance.person == null -> MaterialTheme.finance.negative
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                    DifferenceLine(
                        difference.amountMinor,
                        largest.getValue(balance.currency),
                        if (balance.person == null) MaterialTheme.colorScheme.onSurface else person.color,
                        Modifier.padding(start = ListRowInset, end = ListRowInset, bottom = FinoraSpacing.md),
                    )
                }
            }
            Text(
                stringResource(R.string.event_balances_note),
                Modifier.padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, top = FinoraSpacing.sm, bottom = FinoraSpacing.lg),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The largest difference of each currency, to measure the others against: 100 zł and 100 € are not the same. */
internal fun List<EventBalance>.largest(): Map<Currency, Long> =
    groupBy { it.currency }.mapValues { (_, all) -> all.maxOf { abs(it.difference.amountMinor) } }

// ---- Previews ----

@Composable
private fun EventBalancesPreview(dark: Boolean) = PreviewTheme(dark) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        EventBalancesContent(previewEvent(split = true).balances(), Modifier.padding(horizontal = FinoraSpacing.xl))
    }
}

@Preview(name = "Who paid and who had what · light", widthDp = 380)
@Composable
internal fun EventBalancesLightPreview() = EventBalancesPreview(false)

@Preview(name = "Who paid and who had what · dark", widthDp = 380)
@Composable
private fun EventBalancesDarkPreview() = EventBalancesPreview(true)
