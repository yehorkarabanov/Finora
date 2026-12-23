package com.yehor.finora.ui.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.WarningLine
import com.yehor.finora.designsystem.component.input.AmountPill
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.account.NewDebt
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.rate.CurrencyPair
import com.yehor.finora.domain.rate.RateQuote
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ResolvedShare
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.analytics.stepDateLabel
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AccountPickerModel
import com.yehor.finora.ui.common.AddPersonRow
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.common.isLargeText
import com.yehor.finora.ui.common.shortWithSymbol
import com.yehor.finora.ui.operations.DefaultKeyHeight
import com.yehor.finora.ui.operations.newPerson
import com.yehor.finora.ui.operations.rememberAmountCalculator
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.time.LocalDate

/**
 * Someone else paid the bill: [account] takes the first row, gets what nobody took and the rounding, as I do in a bill
 * of mine. I am one of the people then, by [myId].
 */
data class SplitPayer(val account: Account, val myId: Long)

/**
 * Chooses who shares a bill of [total] and how. [people] are the debts that may be ticked, in any order; [findable] ones
 * only show up when their name is typed. "Done" reports the split, or null when nobody shares the bill with its payer,
 * with the people created here; closing the sheet reports nothing. It knows nothing about the bill itself, so any bill
 * can use it: [payer] is null for one I paid, and [onlyNames] adds people without choosing a currency for their debt.
 */
@Composable
fun SplitSheet(
    total: Money,
    initial: SplitDraft?,
    people: List<PickableAccount>,
    data: AccountPickerData,
    rates: RateTable,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit,
    onDismiss: () -> Unit,
    payer: SplitPayer? = null,
    findable: List<PickableAccount> = emptyList(),
    onlyNames: Boolean = false,
) {
    // Outside of the sheet's window, so it is kept with the screen that opened it.
    val state = rememberSplitSheetState(total, initial, people, data, findable)
    FinoraSheet(onDismiss = onDismiss) {
        SplitSheetContent(state, data, rates, onDone, payer = payer, onlyNames = onlyNames)
    }
}

@Composable
internal fun rememberSplitSheetState(
    total: Money,
    initial: SplitDraft?,
    people: List<PickableAccount>,
    data: AccountPickerData,
    findable: List<PickableAccount> = emptyList(),
): SplitSheetState {
    // People by use, settled ones included; the data loads a moment after the sheet may open.
    val accounts = remember(people, data) {
        val debts = people.filter { it.account.type == AccountType.DEBT }
        val ordered = AccountPickerModel.matches(debts, data, "").map { it.account }
        ordered + people.map { it.account }.filter { it !in ordered }
    }
    val state = rememberSaveable(total, saver = SplitSheetState.saver(total, accounts)) { SplitSheetState(total, initial, accounts) }
    SideEffect {
        state.accounts = accounts
        state.findable = findable.map { it.account }
    }
    return state
}

/** The sheet's content without its window, for tests and previews. */
@Composable
internal fun SplitSheetContent(
    state: SplitSheetState,
    data: AccountPickerData,
    rates: RateTable,
    onDone: (SplitDraft?, List<NewDebt>) -> Unit,
    modifier: Modifier = Modifier,
    payer: SplitPayer? = null,
    onlyNames: Boolean = false,
) {
    val total = state.total
    // Who a row or the keypad is about; null is me.
    fun shown(id: Long?, account: Account?): Account? = when (id) {
        null -> payer?.account
        payer?.myId -> null
        else -> account
    }
    var query by rememberSaveable { mutableStateOf("") }
    val split = state.resolve(rates)
    val edit = state.edit
    val calculator = rememberAmountCalculator(edit?.accountId, edit?.target, edit?.unit, edit == null)
    val focus = LocalFocusManager.current

    BoxWithConstraints(modifier) {
        val keyHeight = keyHeightFor(maxHeight)
        val showHeader = edit == null || (maxHeight >= RoomForHeader && !isLargeText())
        Column(Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.lg)) {
            if (showHeader) SheetHeader(stringResource(R.string.split_sheet_title, shortWithSymbol(total)))
            if (edit == null) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.account_picker_search),
                    modifier = Modifier.padding(bottom = FinoraSpacing.sm),
                    capitalization = KeyboardCapitalization.Words,
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                val row: @Composable (Account?, () -> Unit) -> Unit = { account, onToggle ->
                    ShareRow(
                        account = shown(account?.id, account),
                        ticked = state.isTicked(account?.id),
                        rule = if (account == null) split.myRule else state.ruleOf(account.id),
                        share = split.people.find { it.accountId == account?.id },
                        amount = split.people.find { it.accountId == account?.id }?.share ?: split.mine,
                        stale = account == null && split.mineStale,
                        edited = edit != null && edit.accountId == account?.id,
                        onToggle = onToggle,
                        onEdit = {
                            focus.clearFocus()
                            state.open(account?.id)
                        },
                    )
                }
                GroupedCard(Modifier.fillMaxWidth()) {
                    if (query.isBlank() || edit != null) {
                        row(null) { state.toggle(null) }
                        state.rows.forEach { account ->
                            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                            row(account) { state.toggle(account.id) }
                        }
                    } else {
                        val found = remember(state.rows, state.findable, data, query) {
                            val match = data.names.search(query)
                            (state.rows + state.findable).distinctBy { it.id }.filter { match(it.name) }
                        }
                        // The payer has the first row, so they are found there and not offered as someone new.
                        val payerFound = remember(payer, data, query) { payer != null && data.names.search(query)(payer.account.name) }
                        if (payerFound) {
                            row(null) {
                                state.toggle(null)
                                query = ""
                            }
                            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        }
                        found.forEach { account ->
                            row(account) {
                                if (state.isTicked(account.id)) state.toggle(account.id) else state.tickFound(account.id)
                                query = ""
                            }
                            FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                        }
                        val add = NewDebtOption(total.currency, onlyNames) { name, currency ->
                            state.add(newPerson(name, currency, state.rows))
                            query = ""
                        }
                        AddPersonRow(query.trim(), add, data.recentCurrencies)
                    }
                }
            }
            split.excess?.let {
                Text(
                    stringResource(R.string.split_too_much, it.format()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = FinoraSpacing.xs, top = FinoraSpacing.sm),
                )
            }
            if (edit != null) {
                Column(Modifier.padding(top = FinoraSpacing.sm)) {
                    val account = state.rows.find { it.id == edit.accountId }
                    val whose = shown(edit.accountId, account)?.let { stringResource(R.string.split_share_of, it.name) }
                    ShareKeypad(state, edit, account, whose ?: stringResource(R.string.split_my_share), rates, calculator, keyHeight)
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                ) {
                    Text(
                        stringResource(R.string.split_my_share),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val mine = if (payer == null) split.mine else split.people.find { it.accountId == payer.myId }?.share ?: Money.zero(total.currency)
                    AmountText(mine.format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
                }
            }
            PrimaryButton(
                stringResource(R.string.transaction_form_tags_done),
                onClick = {
                    if (edit != null) {
                        state.close()
                    } else {
                        val result = state.result(rates)
                        onDone(result, state.newDebts.filter { new -> result?.people.orEmpty().any { it.accountId == new.id } })
                    }
                },
                enabled = !calculator.hasError && split.excess == null && split.missingAmount == null,
                modifier = Modifier.padding(top = if (edit != null) FinoraSpacing.sm else 0.dp),
            )
        }
    }
}

/** Above this room the title stays while the keypad is open. */
private val RoomForHeader = 600.dp

/** What the keypad half needs besides its four rows of keys, with one row of the list. */
private val RoomBesideKeys = 380.dp

/** Keys as tall as the editor's when there is room, never below the touch target. */
private fun keyHeightFor(available: Dp): Dp = ((available - RoomBesideKeys) / 4).coerceIn(FinoraSize.touch, DefaultKeyHeight)

/** One person ([account] is null for me): how the share was set, the amount to tap, and what to look at. */
@Composable
private fun ShareRow(
    account: Account?,
    ticked: Boolean,
    rule: ShareRule?,
    share: ResolvedShare?,
    amount: Money,
    stale: Boolean,
    edited: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(edited) {
        if (!edited) return@LaunchedEffect
        // Once the keypad has taken its room.
        withFrameNanos { }
        requester.bringIntoView()
    }
    val largeText = isLargeText()
    val pill: @Composable (Modifier) -> Unit = {
        AmountPill(amount.format(), selected = edited, onClick = onEdit, modifier = it, onClickLabel = stringResource(R.string.split_change_share))
    }
    Column(Modifier.bringIntoViewRequester(requester)) {
        SelectableRow(
            title = account?.name ?: stringResource(R.string.split_me),
            selected = ticked,
            onClick = onToggle,
            icon = {
                if (account == null) RoundIcon(IconCatalog.get(DEBT_ICON), scheme.primary)
                else IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT)
            },
            subtitle = if (ticked && rule != null) ruleLabel(rule) else null,
            subtitleColor = if (rule == null || rule == ShareRule.Equal) Color.Unspecified else scheme.primary,
            value = if (ticked && !largeText) ({ pill(Modifier) }) else null,
        )
        val warnings = if (ticked) shareWarnings(share, stale) else emptyList()
        if ((ticked && largeText) || warnings.isNotEmpty()) {
            Column(
                Modifier.padding(start = ListRowIconInset, end = ListRowInset, bottom = FinoraSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
            ) {
                if (ticked && largeText) pill(Modifier)
                warnings.forEach { WarningLine(it) }
            }
        }
    }
}

/** "equally", "½", "25%" or "exact amount". */
@Composable
private fun ruleLabel(rule: ShareRule): String = when (rule) {
    ShareRule.Equal -> stringResource(R.string.split_rule_equal)
    is ShareRule.Fraction -> fractionGlyph(rule.parts)
    is ShareRule.Percent -> rule.value.toPlainString().replace('.', DecimalFormatSymbols.getInstance().decimalSeparator) + "%"
    is ShareRule.Exact -> stringResource(R.string.split_rule_exact)
}

/** What deserves a look: a typed amount the bill has left behind, and what a debt in another currency gets. */
@Composable
private fun shareWarnings(share: ResolvedShare?, mineStale: Boolean): List<String> = buildList {
    if (mineStale || share?.shareStale == true) add(stringResource(R.string.split_not_recalculated_short))
    if (share == null || share.share.amountMinor == 0L || share.recorded?.currency == share.share.currency) return@buildList
    val recorded = share.recorded
    val rate = share.rate
    when {
        recorded == null -> add(stringResource(R.string.split_enter_recorded_any))
        rate != null -> add(
            stringResource(
                R.string.split_will_record_at_rate,
                recorded.format(),
                rate.rate.round(RateDigits).stripTrailingZeros().toPlainString(),
                stepDateLabel(rate.date, LocalDate.now(), LocalConfiguration.current.locales[0]),
            ),
        )
        else -> add(stringResource(R.string.split_will_record, recorded.format()))
    }
    if (share.recordedStale && recorded != null) add(stringResource(R.string.split_not_recalculated_amount, recorded.format()))
}

/** Significant digits of a shown rate. */
private val RateDigits = MathContext(5, RoundingMode.HALF_UP)

// ---- Previews ----

@Composable
private fun SplitPreview(dark: Boolean, euro: Boolean = false, editing: Long? = null, draft: SplitDraft? = null) = PreviewTheme(dark) {
    val pln = CurrencyRegistry.get("PLN")
    val eur = CurrencyRegistry.get("EUR")
    val people = listOf("Denys" to 0xFFEA6A0C, "Anna" to 0xFFDB2777, "Vadym" to 0xFF4F46E5).mapIndexed { i, (name, color) ->
        PickableAccount(Account(i + 1L, name, pln, AccountType.DEBT, DEBT_ICON, color, null, AccountStatus.ACTIVE, 0), false)
    }
    val total = if (euro) Money(6_000, eur) else Money(18_000, pln)
    val initial = draft ?: SplitDraft(ShareRule.Equal, listOf(SplitPerson(1), SplitPerson(2)))
    val state = remember { SplitSheetState(total, initial, people.map { it.account }).apply { if (editing != null) open(editing) } }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        SplitSheetContent(
            state = state,
            data = AccountPickerData(),
            rates = RateTable(mapOf(CurrencyPair(eur, pln) to RateQuote("4.27".toBigDecimal(), LocalDate.of(2026, 12, 23), 0))),
            onDone = { _, _ -> },
            modifier = Modifier.padding(FinoraSpacing.xl),
        )
    }
}

@Preview(name = "Split · light", widthDp = 380, heightDp = 760)
@Composable
private fun SplitLightPreview() = SplitPreview(dark = false)

@Preview(name = "Split, keypad · dark", widthDp = 380, heightDp = 760)
@Composable
private fun SplitKeypadDarkPreview() = SplitPreview(dark = true, editing = 1)

@Preview(name = "Split, other currency · dark", widthDp = 380, heightDp = 760)
@Composable
private fun SplitEuroDarkPreview() = SplitPreview(dark = true, euro = true, editing = 1)

@Preview(name = "Split, other currency · light", widthDp = 380, heightDp = 760)
@Composable
private fun SplitEuroLightPreview() = SplitPreview(dark = false, euro = true)
