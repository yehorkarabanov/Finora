package com.yehor.finora.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.DateRangeResult
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.RangeWheelsLogic
import com.yehor.finora.designsystem.component.sheet.RangeWheelsSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.analytics.Cell
import com.yehor.finora.domain.analytics.CurrencyScope
import com.yehor.finora.domain.analytics.Delta
import com.yehor.finora.domain.analytics.PeriodKind
import com.yehor.finora.domain.analytics.PeriodState
import com.yehor.finora.domain.analytics.ResolvedPeriod
import com.yehor.finora.domain.analytics.Share
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.ui.accounts.NotIncludedLine
import com.yehor.finora.ui.accounts.formatDate
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.compactRangeLabel
import com.yehor.finora.ui.common.dateRange
import com.yehor.finora.ui.common.unbreakable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// ---- Text helpers ----

/** "+12.00 zł", "−5.00 zł". The sign is explicit for any non-zero value. */
fun signedText(estimate: Estimate): String {
    val value = BigDecimal.valueOf(estimate.amountMinor, estimate.currency.scale)
    val sign = when {
        estimate.amountMinor > 0 -> "+"
        estimate.amountMinor < 0 -> "−"
        else -> ""
    }
    return "$sign${value.abs().toPlainString()} ${estimate.currency.symbol}"
}

/** "12.4%" from permille. */
fun formatPermille(share: Share): String = "${share.permille / 10}.${share.permille % 10}%"

/** The amount of a cell, "Unavailable" when it cannot be shown (R5, R13), "—" when there is nothing. */
@Composable
fun cellText(cell: Cell?): String {
    if (cell == null) return stringResource(R.string.analytics_none)
    val estimate = cell.estimate
    return when {
        cell.overflowed -> stringResource(R.string.valuation_unavailable)
        estimate == null ->
            stringResource(if (cell.partial) R.string.valuation_unavailable else R.string.analytics_none)
        else -> estimate.format()
    }
}

@Composable
fun deltaText(delta: Delta?): String {
    if (delta == null) return ""
    val percent = delta.percentTimesTen
    return when {
        percent != null -> "${signedText(delta.amount)}, ${formatPercentTimesTen(percent)}"
        delta.amount.amountMinor > 0 -> stringResource(R.string.analytics_delta_new)
        else -> signedText(delta.amount)
    }
}

@Composable
fun rangeLabel(period: ResolvedPeriod): String {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val from = period.fromDate.format(formatter)
    return if (period.fromDate == period.toDateInclusive) {
        from.unbreakable()
    } else {
        dateRange(from, period.toDateInclusive.format(formatter))
    }
}

/** Short human label: "Today", "3 – 9 Nov", "November 2026", "2026", or a custom range. */
@Composable
fun periodTitle(state: PeriodState, period: ResolvedPeriod): String {
    val locale = LocalConfiguration.current.locales[0]
    val from = period.fromDate
    val to = period.toDateInclusive
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
    val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return when (state.kind) {
        PeriodKind.TODAY ->
            if (state.offset == 0) stringResource(R.string.period_today) else from.format(full)
                .unbreakable()

        PeriodKind.WEEK -> dateRange(
            from.format(dayMonth),
            to.format(if (to.year == LocalDate.now().year) dayMonth else full)
        )
        PeriodKind.MONTH -> monthYearName(from, locale)
        PeriodKind.YEAR -> from.year.toString()
        PeriodKind.CUSTOM -> compactRangeLabel(from, to, locale)
    }
}

// ---- Amount ----

@Composable
fun CellAmount(
    cell: Cell?,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = AmountStyle,
    color: Color = Color.Unspecified,
    signed: Boolean = false,
) {
    val estimate = cell?.estimate
    val text = if (signed && estimate != null && cell.isShowable()) signedText(estimate) else cellText(cell)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = style, color = color, fontWeight = FontWeight.SemiBold)
        if (cell != null && cell.partial) {
            Icon(
                AppIcons.Warning,
                contentDescription = stringResource(R.string.analytics_partial_warning),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(16.dp),
            )
        }
    }
}

private fun Cell.isShowable(): Boolean = !overflowed && estimate != null

/** Net cash flow is green when positive and red when negative, and also carries its sign. */
@Composable
fun netColor(cell: Cell?): Color {
    val minor = cell?.estimate?.amountMinor ?: return Color.Unspecified
    return when {
        minor > 0 -> MaterialTheme.finance.income
        minor < 0 -> MaterialTheme.finance.expense
        else -> Color.Unspecified
    }
}

// ---- Period and scope ----

/**
 * A pill with the current period ("November 2026"). With [arrows] the pill also steps to the
 * previous/next period. Tapping the label opens a sheet with Today / Week / Month / Year / Custom.
 */
@Composable
fun PeriodSelector(
    state: PeriodState,
    period: ResolvedPeriod,
    onSelect: (PeriodKind) -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    arrows: Boolean = false,
    canShiftForward: Boolean = false,
    onShift: (Int) -> Unit = {},
) {
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var showPicker by rememberSaveable { mutableStateOf(false) }

    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier.heightIn(min = 44.dp),
        shape = PillShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (arrows) {
                RoundIconButton(AppIcons.Previous, stringResource(R.string.analytics_period_previous), { onShift(-1) })
            }
            Row(
                Modifier
                    .weight(1f, fill = arrows)
                    .heightIn(min = 44.dp)
                    .pressScale(interaction)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.period_sheet_title)
                    ) { showSheet = true }
                    .padding(start = if (arrows) 0.dp else 16.dp, end = if (arrows) 0.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    periodTitle(state, period),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(AppIcons.Dropdown, contentDescription = null, modifier = Modifier.size(IconSize.Medium))
            }
            if (arrows) {
                RoundIconButton(
                    AppIcons.Next,
                    stringResource(R.string.analytics_period_next),
                    { onShift(1) },
                    enabled = canShiftForward,
                )
            }
        }
    }

    if (showSheet) {
        FinoraSheet(onDismiss = { showSheet = false }) {
            SheetHeader(stringResource(R.string.period_sheet_title))
            Column(Modifier.padding(bottom = 8.dp)) {
                PeriodKind.entries.forEach { kind ->
                    val selected = state.kind == kind
                    SelectableRow(
                        title = stringResource(kind.sheetLabelRes()),
                        selected = selected,
                        onClick = {
                            showSheet = false
                            if (kind == PeriodKind.CUSTOM) showPicker = true else onSelect(kind)
                        },
                        control = RowControl.Radio,
                        controlAtStart = true,
                        subtitle = if (selected) rangeLabel(period) else null,
                    )
                }
            }
        }
    }

    if (showPicker) {
        val today = remember { LocalDate.now() }
        RangeWheelsSheet(
            initial = periodRangeInitial(state, period, today),
            today = today,
            earliest = null,
            quickOptions = emptyList(),
            onConfirm = { result ->
                showPicker = false
                // This screen keeps a single custom period, so whole months become their days.
                val days = when (result) {
                    is DateRangeResult.Months -> RangeWheelsLogic.toDays(result, today)
                    is DateRangeResult.Days -> result
                }
                onCustom(days.start, days.end)
            },
            // Cancelling goes back to the period list, like in the Transactions date sheet.
            onDismiss = {
                showPicker = false
                showSheet = true
            },
            showExactDates = true,
        )
    }
}

private fun PeriodKind.sheetLabelRes(): Int = when (this) {
    PeriodKind.TODAY -> R.string.period_today
    PeriodKind.WEEK -> R.string.period_this_week
    PeriodKind.MONTH -> R.string.period_this_month
    PeriodKind.YEAR -> R.string.period_this_year
    PeriodKind.CUSTOM -> R.string.period_custom_range
}

/** A compact pill with the selected accounts' icons; tapping it opens a multi-select sheet. */
@Composable
fun AccountSelector(
    accounts: List<Account>,
    selectedAccountIds: Set<Long>,
    onToggleAccount: (Long) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (accounts.isEmpty()) return
    var showSheet by rememberSaveable { mutableStateOf(false) }
    val selected = accounts.filter { it.id in selectedAccountIds }

    val label = when {
        selected.isEmpty() -> stringResource(R.string.filter_all_accounts)
        selected.size == 1 -> selected.single().name
        else -> pluralStringResource(R.plurals.analytics_accounts_selected, selected.size, selected.size)
    }

    // Obsidian chip: quiet pill with a hairline; with a selection it takes the mint tint of an active filter.
    val scheme = MaterialTheme.colorScheme
    val active = selected.isNotEmpty()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { showSheet = true },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .pressScale(interaction)
                .clip(PillShape)
                .background(
                    if (active) scheme.primary.copy(alpha = 0.12f) else scheme.surfaceContainerHigh,
                    PillShape
                )
                .border(
                    if (active) BorderStroke(1.dp, scheme.primary.copy(alpha = 0.4f)) else hairline(
                        MaterialTheme.finance.isDark
                    ),
                    PillShape,
                )
                .indication(interaction, LocalIndication.current)
                .heightIn(min = 36.dp)
                .padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val content = if (active) scheme.primary else scheme.onSurface
            if (selected.isEmpty()) {
                Icon(AppIcons.Account, contentDescription = null, tint = content, modifier = Modifier.size(IconSize.Small))
            } else {
                StackedBadges(selected)
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .widthIn(max = 104.dp),
            )
            Icon(AppIcons.Dropdown, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(IconSize.Medium))
        }
    }

    if (showSheet) {
        FinoraSheet(onDismiss = { showSheet = false }) {
            SheetHeader(
                title = stringResource(R.string.filter_accounts),
                trailing = { TextAction(stringResource(R.string.selector_done), onClick = { showSheet = false }) },
            )
            Column(Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp)) {
                SelectableRow(
                    title = stringResource(R.string.filter_all_accounts_selected),
                    selected = selectedAccountIds.isEmpty(),
                    onClick = onClearSelection,
                    icon = { RoundIcon(AppIcons.Account, scheme.primary, size = 36.dp) },
                )
                FinoraDivider(start = 16.dp, end = 16.dp)
                accounts.forEach { account ->
                    SelectableRow(
                        title = account.name,
                        selected = account.id in selectedAccountIds,
                        onClick = { onToggleAccount(account.id) },
                        icon = { IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT, size = 36) },
                        subtitle = account.currency.code,
                    )
                }
            }
        }
    }
}

/** Up to three overlapping account badges. */
@Composable
private fun StackedBadges(accounts: List<Account>) {
    val shown = accounts.take(3)
    Box(Modifier.size(width = (22 + (shown.size - 1) * 12).dp, height = 22.dp)) {
        shown.forEachIndexed { index, account ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.offset(x = (index * 12).dp),
            ) {
                IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT, size = 22)
            }
        }
    }
}

/** R5, R6, R9 and the native-scope note. */
@Composable
fun ConversionNote(info: ConversionInfo, scope: CurrencyScope, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        when (scope) {
            is CurrencyScope.Native ->
                Text(
                    stringResource(R.string.analytics_note_native, scope.currency.code),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            is CurrencyScope.Display -> {
                if (info.converted) {
                    Text(
                        stringResource(R.string.analytics_note_converted, formatDate(info.oldestFetchedAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (info.outdated) {
                    Text(
                        stringResource(R.string.valuation_outdated, formatDate(info.oldestFetchedAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                NotIncludedLine(info.excluded)
            }
        }
        if (info.overflowed) {
            Text(
                stringResource(R.string.analytics_note_overflow),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
