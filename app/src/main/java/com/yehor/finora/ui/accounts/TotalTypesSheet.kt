package com.yehor.finora.ui.accounts

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.SecondaryButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.layout.EqualColumns
import com.yehor.finora.designsystem.component.layout.isLargeText
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.RowControl
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.component.sheet.FinoraSheet
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.DEBT_ICON
import com.yehor.finora.domain.money.AmountSigns
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.shownAmount
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge

/** The type's name for all of its accounts together: "Debts", "Investments". */
@StringRes
internal fun AccountType.totalLabelRes(): Int = when (this) {
    AccountType.INVESTMENT -> R.string.account_type_investment_many
    AccountType.DEBT -> R.string.account_type_debt_many
    else -> labelRes()
}

/** The key of the icon that stands for the type. */
internal val AccountType.iconKey: String
    get() = when (this) {
        AccountType.BANK -> "bank"
        AccountType.CASH -> "cash"
        AccountType.SAVINGS -> "savings"
        AccountType.INVESTMENT -> "investments"
        AccountType.DEBT -> DEBT_ICON
        AccountType.OTHER -> "other"
    }

/**
 * "What counts in the total": the types in use with their sums. [onShowNow] applies the ticked ones until the owner
 * leaves the tab, [onByDefault] saves them; closing the sheet changes nothing.
 */
@Composable
internal fun TotalTypesSheet(
    types: List<TypeTotal>,
    onShowNow: (Set<AccountType>) -> Unit,
    onByDefault: (Set<AccountType>) -> Unit,
    onDismiss: () -> Unit,
) {
    FinoraSheet(onDismiss) { TotalTypesContent(types, onShowNow, onByDefault) }
}

@Composable
internal fun TotalTypesContent(
    types: List<TypeTotal>,
    onShowNow: (Set<AccountType>) -> Unit,
    onByDefault: (Set<AccountType>) -> Unit,
) {
    var chosenNames by rememberSaveable { mutableStateOf(types.filter { it.counted }.map { it.type.name }) }
    val largeText = isLargeText()
    val listed = types.map { it.type }
    val chosen = listed.filterTo(LinkedHashSet()) { it.name in chosenNames }
    val all = when (chosen.size) {
        listed.size -> ToggleableState.On
        0 -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }
    SheetHeader(stringResource(R.string.total_sheet_title))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        GroupedCard(Modifier.fillMaxWidth()) {
            SelectableRow(
                title = stringResource(R.string.total_all_types),
                selected = all == ToggleableState.On,
                onClick = { chosenNames = if (all == ToggleableState.On) emptyList() else listed.map { it.name } },
                control = RowControl.TriState(all),
                icon = { RoundIcon(AppIcons.Account, MaterialTheme.colorScheme.primary) },
                value = if (hasDots() && !largeText) ({ ChosenCount(chosen.size, listed.size) }) else null,
            )
            FinoraDivider(start = ListRowInset, end = ListRowInset)
            types.forEach { item ->
                val name = item.type.name
                SelectableRow(
                    title = stringResource(item.type.totalLabelRes()),
                    selected = item.type in chosen,
                    onClick = { chosenNames = if (item.type in chosen) chosenNames - name else chosenNames + name },
                    icon = { IconBadge(item.type.iconKey, ColorPalette.forType(item.type), ColorPalette.ACCOUNT_DEFAULT) },
                    subtitle = listOfNotNull(
                        // Beside the name there is no room for it.
                        if (largeText) typeAmountText(item)?.let { "$it ${item.total?.currency?.symbol}" } ?: "—" else null,
                        if (item.excluded.isEmpty()) {
                            null
                        } else {
                            stringResource(R.string.valuation_not_included, item.excluded.joinToString(", ") { it.code })
                        },
                    ).joinToString(" · ").ifEmpty { null },
                    value = if (largeText) null else ({ TypeAmount(item, counted = item.type in chosen) }),
                )
            }
        }
        EqualColumns(FinoraSpacing.md, Modifier.padding(top = FinoraSpacing.lg, bottom = FinoraSpacing.lg)) {
            SecondaryButton(
                stringResource(R.string.total_by_default),
                onClick = { onByDefault(chosen) },
                enabled = chosen.isNotEmpty(),
            )
            PrimaryButton(stringResource(R.string.total_show_now), onClick = { onShowNow(chosen) }, enabled = chosen.isNotEmpty())
        }
    }
}

/** "3 200.00"; a debt keeps its sign, a converted sum its "≈"; null when nothing could be converted. */
private fun typeAmountText(item: TypeTotal): String? = item.total?.let { total ->
    val signs = if (item.type == AccountType.DEBT) AmountSigns.Both else AmountSigns.Minus
    shownAmount(total.amountMinor, total.currency, signs, converted = total.basis.usesConversion, symbol = false)
}

/** "3/5" in dots over the sums. A screen reader hears it from the ticks. */
@Composable
private fun ChosenCount(chosen: Int, all: Int) = Box(Modifier.clearAndSetSemantics {}) {
    MainFigure("$chosen/$all", FigureSize.Pair, AmountSmallStyle, MaterialTheme.colorScheme.onSurface)
}

/** In dots the sums that count are brighter than the rest. */
@Composable
private fun TypeAmount(item: TypeTotal, counted: Boolean) {
    AmountText(
        typeAmountText(item) ?: "—",
        AmountSmallStyle,
        if (counted && hasDots()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animate = false,
        symbol = item.total?.currency?.symbol,
    )
}

// ---- Previews ----

@Composable
private fun TotalTypesPreview(dark: Boolean) = PreviewTheme(dark) {
    val pln = CurrencyRegistry.get("PLN")
    fun type(type: AccountType, minor: Long, counted: Boolean, converted: Boolean = false) = TypeTotal(
        type, Estimate(minor, pln, EstimateBasis(converted, hasOutdatedRate = false)),
        if (converted) listOf(CurrencyRegistry.get("JPY")) else emptyList(), hasBalance = true, counted,
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(FinoraSpacing.xl)) {
            TotalTypesContent(
                listOf(
                    type(AccountType.BANK, 320_000, true),
                    type(AccountType.CASH, 30_000, true),
                    type(AccountType.SAVINGS, 100_000, true),
                    type(AccountType.INVESTMENT, 1_200_000, false, converted = true),
                    type(AccountType.DEBT, 11_500, false),
                ),
                onShowNow = {},
                onByDefault = {},
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 640)
@Composable
internal fun TotalTypesLightPreview() = TotalTypesPreview(dark = false)

@Preview(showBackground = true, backgroundColor = 0xFF0F1412, heightDp = 640)
@Composable
private fun TotalTypesDarkPreview() = TotalTypesPreview(dark = true)
