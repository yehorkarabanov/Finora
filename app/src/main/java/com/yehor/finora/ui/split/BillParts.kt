package com.yehor.finora.ui.split

import androidx.annotation.StringRes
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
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
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.money.Currency
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.payment.leaves
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.Recorded
import com.yehor.finora.domain.split.ResolvedShare
import com.yehor.finora.domain.split.ResolvedSplit
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.ui.analytics.stepDateLabel
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.AddPersonRow
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.common.NoMatches
import com.yehor.finora.ui.common.isLargeText
import com.yehor.finora.ui.common.shortWithSymbol
import com.yehor.finora.ui.operations.DefaultKeyHeight
import com.yehor.finora.ui.operations.rememberAmountCalculator
import com.yehor.finora.ui.payment.BalanceLeft
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.time.LocalDate

/**
 * The words of a sheet that divides a bill, as string resources. Its rows, keypad and rules are the same for every one:
 * people who share it ([SplitSheet]) or accounts that pay it (`PaymentSheet`).
 */
@Immutable
internal class BillPartsText(
    /** With the bill's amount. */
    @param:StringRes val title: Int,
    @param:StringRes val searchHint: Int,
    /** What a tap on an amount does. */
    @param:StringRes val change: Int,
    /** Over the keypad, with the name. */
    @param:StringRes val partOf: Int,
    /** Over the amount in another currency. */
    @param:StringRes val recorded: Int,
    /** What happens in that currency: with the amount, and with the amount, the rate and its date. */
    @param:StringRes val willBe: Int,
    @param:StringRes val willBeAtRate: Int,
    /** When that amount has to be typed. */
    @param:StringRes val missing: Int,
    /** With the excess. */
    @param:StringRes val tooMuch: Int,
    /** For the only part left on "Equal"; null calls it "equally" like several of them. */
    @param:StringRes val rest: Int? = null,
    /** Under the title, when it needs a word of explanation. */
    @param:StringRes val note: Int? = null,
    /** In place of the rows, while there is nobody to choose. */
    @param:StringRes val nobody: Int? = null,
)

/**
 * The body of a sheet that divides a bill: a search, the parts with their amounts, and the keypad for one of them, with
 * [footer] under them. The first row is [first], or "Me"; when somebody else has it, I may be another row, [myId]. Parts
 * that are added up have no such row, and their amounts a plus. "Done" closes the keypad, then
 * calls [onDone]; the result is in the [state]. With [onAdd] a name nobody has can be added, without a currency when they
 * are [onlyNames] so far. A part taken from one of [balances] says what is left there.
 */
@Composable
internal fun BillPartsContent(
    state: SplitSheetState,
    text: BillPartsText,
    footer: @Composable (ResolvedSplit) -> Unit,
    data: AccountPickerData,
    rates: RateTable,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    first: Account? = null,
    myId: Long? = null,
    balances: Map<Long, Money> = emptyMap(),
    onlyNames: Boolean = false,
    onAdd: ((name: String, currency: Currency) -> Unit)? = null,
) {
    val total = state.total
    var query by rememberSaveable { mutableStateOf("") }
    val split = state.resolve(rates)
    val edit = state.edit
    val calculator = rememberAmountCalculator(edit?.accountId, edit?.target, edit?.unit, edit == null)
    val focus = LocalFocusManager.current
    // Who a row or the keypad is about; null is me.
    fun shown(account: Account?): Account? = if (account == null) first else account.takeIf { it.id != myId }

    BoxWithConstraints(modifier) {
        val keyHeight = keyHeightFor(maxHeight)
        val showHeader = edit == null || (maxHeight >= RoomForHeader && !isLargeText())
        Column(Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.lg)) {
            if (showHeader) {
                SheetHeader(stringResource(text.title, shortWithSymbol(total)))
                if (text.note != null && edit == null && !isLargeText()) {
                    Text(
                        stringResource(text.note),
                        Modifier.padding(bottom = FinoraSpacing.md),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (edit == null) {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(text.searchHint),
                    modifier = Modifier.padding(bottom = FinoraSpacing.sm),
                    capitalization = if (onAdd != null) KeyboardCapitalization.Words else KeyboardCapitalization.Unspecified,
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                val equalParts = split.people.count { it.rule == ShareRule.Equal } + if (split.myRule == ShareRule.Equal) 1 else 0
                val row: @Composable (Account?, () -> Unit) -> Unit = { account, onToggle ->
                    ShareRow(
                        account = shown(account),
                        text = text,
                        isRest = equalParts == 1,
                        ticked = state.isTicked(account?.id),
                        rule = if (account == null) split.myRule else state.ruleOf(account.id),
                        share = split.people.find { it.accountId == account?.id },
                        amount = split.people.find { it.accountId == account?.id }?.share ?: split.mine,
                        added = state.addsUp,
                        stale = account == null && split.mineStale,
                        left = split.leaves(account?.id, balances[(account ?: first)?.id]),
                        edited = edit != null && edit.accountId == account?.id,
                        onToggle = onToggle,
                        onEdit = {
                            focus.clearFocus()
                            state.open(account?.id)
                        },
                    )
                }
                val isEmpty = state.addsUp && state.rows.isEmpty() && query.isBlank()
                if (isEmpty && text.nobody != null) {
                    Text(stringResource(text.nobody), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else GroupedCard(Modifier.fillMaxWidth()) {
                    if (query.isBlank() || edit != null) {
                        if (!state.addsUp) row(null) { state.toggle(null) }
                        state.rows.forEachIndexed { i, account ->
                            if (i > 0 || !state.addsUp) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                            row(account) { state.toggle(account.id) }
                        }
                    } else {
                        val found = remember(state.rows, state.findable, data, query) {
                            val match = data.names.search(query)
                            (state.rows + state.findable).distinctBy { it.id }.filter { match(it.name) }
                        }
                        val firstFound = remember(first, data, query) { first != null && data.names.search(query)(first.name) }
                        if (firstFound) {
                            row(null) {
                                state.toggle(null)
                                query = ""
                            }
                        }
                        found.forEachIndexed { i, account ->
                            if (i > 0 || firstFound) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                            row(account) {
                                if (state.isTicked(account.id)) state.toggle(account.id) else state.tickFound(account.id)
                                query = ""
                            }
                        }
                        val nobody = found.isEmpty() && !firstFound
                        if (onAdd != null) {
                            if (!nobody) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                            val add = NewDebtOption(total.currency, onlyNames) { name, currency ->
                                onAdd(name, currency)
                                query = ""
                            }
                            AddPersonRow(query.trim(), add, data.recentCurrencies)
                        } else if (nobody) {
                            NoMatches()
                        }
                    }
                }
            }
            split.excess?.let {
                Text(
                    stringResource(text.tooMuch, it.format()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = FinoraSpacing.xs, top = FinoraSpacing.sm),
                )
            }
            if (edit != null) {
                Column(Modifier.padding(top = FinoraSpacing.sm)) {
                    val account = if (edit.accountId == null) first else state.rows.find { it.id == edit.accountId }
                    val caption = account?.takeIf { it.id != myId }?.let { stringResource(text.partOf, it.name) } ?: stringResource(R.string.split_my_share)
                    ShareKeypad(state, edit, account, caption, stringResource(text.recorded), rates, calculator, keyHeight)
                }
            } else {
                footer(split)
            }
            PrimaryButton(
                stringResource(R.string.transaction_form_tags_done),
                onClick = { if (edit != null) state.close() else onDone() },
                enabled = !calculator.hasError && split.excess == null && split.missingAmount == null,
                modifier = Modifier.padding(top = if (edit != null) FinoraSpacing.sm else 0.dp),
            )
        }
    }
}

/** Under the parts: a [label] and an [amount]. One that isn't the last leaves the gap to the button to the next. */
@Composable
internal fun BillFooter(label: String, amount: Money, isLast: Boolean = true) {
    Row(
        Modifier.fillMaxWidth()
            .padding(start = FinoraSpacing.xs, end = FinoraSpacing.xs, top = FinoraSpacing.md, bottom = if (isLast) FinoraSpacing.lg else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText(amount.format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
    }
}

/** Above this room the title stays while the keypad is open. */
private val RoomForHeader = 600.dp

/** What the keypad half needs besides its four rows of keys, with one row of the list. */
private val RoomBesideKeys = 380.dp

/** Keys as tall as the editor's when there is room, never below the touch target. */
private fun keyHeightFor(available: Dp): Dp = ((available - RoomBesideKeys) / 4).coerceIn(FinoraSize.touch, DefaultKeyHeight)

/** One part ([account] is null for me): how it was set, the amount to tap, and what to look at. */
@Composable
internal fun ShareRow(
    account: Account?,
    text: BillPartsText,
    /** The only part that gets what the others leave. */
    isRest: Boolean,
    ticked: Boolean,
    rule: ShareRule?,
    share: ResolvedShare?,
    amount: Money,
    /** It comes on top of the bill instead of being a part of it. */
    added: Boolean,
    stale: Boolean,
    /** What the part leaves on [account]; null when that is not of interest. */
    left: Money?,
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
    val pill: @Composable () -> Unit = {
        AmountPill(if (added) "+${amount.format()}" else amount.format(), selected = edited, onClick = onEdit, onClickLabel = stringResource(text.change))
    }
    val warnings = if (ticked) shareWarnings(share, stale, text) else emptyList()
    SelectableRow(
        title = account?.name ?: stringResource(R.string.split_me),
        selected = ticked,
        onClick = onToggle,
        modifier = Modifier.bringIntoViewRequester(requester),
        icon = {
            if (account == null) RoundIcon(IconCatalog.get(DEBT_ICON), scheme.primary)
            else IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT)
        },
        subtitle = if (ticked && rule != null && !added) ruleLabel(rule, text.rest.takeIf { isRest }) else null,
        subtitleColor = if (rule == null || rule == ShareRule.Equal) Color.Unspecified else scheme.primary,
        value = if (ticked && !largeText) pill else null,
        below = if ((ticked && largeText) || warnings.isNotEmpty() || left != null) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                    if (ticked && largeText) pill()
                    warnings.forEach { WarningLine(it) }
                    if (left != null) BalanceLeft(left)
                }
            }
        } else {
            null
        },
    )
}

/** "equally" or the word for the [rest], "½", "25%" or "exact amount". */
@Composable
private fun ruleLabel(rule: ShareRule, @StringRes rest: Int?): String = when (rule) {
    ShareRule.Equal -> stringResource(rest ?: R.string.split_rule_equal)
    is ShareRule.Exact -> stringResource(R.string.split_rule_exact)
    is ShareRule.Fraction -> rule.label()
    is ShareRule.Percent -> rule.label()
}

internal fun ShareRule.Fraction.label(): String = fractionGlyph(parts)

internal fun ShareRule.Percent.label(): String = value.toPlainString().replace('.', DecimalFormatSymbols.getInstance().decimalSeparator) + "%"

/** What deserves a look: a typed amount the bill has left behind, and what an account in another currency gets or pays. */
@Composable
private fun shareWarnings(share: ResolvedShare?, mineStale: Boolean, text: BillPartsText): List<String> = buildList {
    if (mineStale || share?.shareStale == true) add(stringResource(R.string.split_not_recalculated_short))
    if (share == null || share.share.amountMinor == 0L || share.recorded?.currency == share.share.currency) return@buildList
    val recorded = share.recorded
    val rate = share.rate
    when {
        recorded == null -> add(stringResource(text.missing))
        rate != null -> add(
            stringResource(
                text.willBeAtRate,
                recorded.format(),
                rate.shortRate(),
                rate.day(),
            ),
        )
        else -> add(stringResource(text.willBe, recorded.format()))
    }
    if (share.recordedStale && recorded != null) add(stringResource(R.string.split_not_recalculated_amount, recorded.format()))
}

/** "0.92004", the rate of a converted share as a line of text has it. */
internal fun Recorded.AtRate.shortRate(): String = rate.round(RateDigits).stripTrailingZeros().toPlainString()

/** "25 Dec", the day the rate is from. */
@Composable
internal fun Recorded.AtRate.day(): String = stepDateLabel(date, LocalDate.now(), LocalConfiguration.current.locales[0])

/** Significant digits of a shown rate. */
private val RateDigits = MathContext(5, RoundingMode.HALF_UP)
