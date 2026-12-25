package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.input.AmountPill
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRow
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.SectionHeader
import com.yehor.finora.designsystem.component.list.SelectableRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.IconSize
import com.yehor.finora.designsystem.theme.AmountSmallStyle
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.common.ColorPalette
import com.yehor.finora.ui.common.IconBadge
import com.yehor.finora.ui.common.SelectedMark
import com.yehor.finora.ui.common.shortWithSymbol
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.split.FractionRow
import com.yehor.finora.ui.split.SplitSheetState

private const val SEVERAL = "several"
private const val CASH_ROW = "cash"
private const val CASH_AMOUNT = "cashAmount"

private const val STEP_SEVERAL = 0
private const val STEP_PARTS = 1
private const val STEP_ONE_LINE = 2

/** The bill, what is on the two accounts before it, and what is typed for the cash. */
private const val BILL = "4000"
private const val ON_CARD = "5200"
private const val IN_CASH = "1150"
private const val CASH_PART = "1000"

/** The two accounts after the bill: 5200 − 3000 and 1150 − 1000. */
private const val CARD_LEFT = "2200"
private const val CASH_LEFT = "150"

/** Both accounts this month: about level, then the rent. */
private val CardAfterRent = AccountTrend(listOf(50, 52, 51, 53, 52, 22), -290_000)
private val CashAfterRent = AccountTrend(listOf(13, 12, 12, 11, 12, 2), -104_000)

/**
 * One bill that two accounts pay: the way in, the parts, and what lists and accounts show afterwards.
 *
 * Belongs to pull request #125 (`feat/split-accounts`). When it merges:
 * - replace every `guide_soon_*` label here with the app's own (the end of strings_guide.xml says which) and delete them;
 * - [AccountChoice]: use `AccountPickerContent(several = SeveralAccountsOption(...))`, or give the title's action its icon
 *   `AppIcons.Linked`;
 * - [PaymentParts]: use `BillPartsContent` with the text of `PaymentSheet`; the state here is already the app's own, so the
 *   numbers stay the same;
 * - [rentPaid]: give the entry its `payment` with the two parts, delete [PaymentLines] and the `underFirst` slot of
 *   [HistoryTab]: the row draws the lines and the link mark itself;
 * - check that the word "Several" is still beside the title of the accounts, that a newly ticked account still takes an equal
 *   part, and that every account still says what is left on it.
 */
internal val SeveralAccountsChapter = GuideChapter(
    topic = GuideTopic.SEVERAL_ACCOUNTS,
    title = R.string.guide_several_title,
    summary = R.string.guide_several_summary,
    icon = AppIcons.Account,
    steps = listOf(
        GuideStep(
            R.string.guide_several_1_title,
            R.string.guide_several_1_text,
            beats = listOf(tap(EDITOR_ACCOUNT_ANCHOR), wait(1_100), tap(SEVERAL)),
        ),
        GuideStep(
            R.string.guide_several_2_title,
            R.string.guide_several_2_text,
            beats = listOf(tap(CASH_ROW), tap(CASH_AMOUNT)) + keys(CASH_PART),
        ),
        GuideStep(
            R.string.guide_several_3_title,
            R.string.guide_several_3_text,
            beats = listOf(wait(2_200), tap(tabAnchor(Tab.ACCOUNTS))),
        ),
    ),
    action = GuideAction.ADD_EXPENSE,
    picture = { SeveralAccountsPicture() },
)

@Composable
private fun GuideScene.SeveralAccountsPicture() {
    val accounts = sampleAccounts()
    if (step == STEP_ONE_LINE) {
        HistoryTab(listOf(rentPaid(accounts)) + sampleRecent(accounts), underFirst = { PaymentLines(accounts) })
        Over(reached(STEP_ONE_LINE, 2)) {
            AccountsTab(
                listOf(accounts.card to CARD_LEFT, accounts.cash to CASH_LEFT),
                total = "2350",
                trend = { account, _ -> if (account == accounts.card) CardAfterRent else CashAfterRent },
            )
        }
    } else {
        AmountStage(EditorMode.EXPENSE, BILL, accounts.card, money(ON_CARD))
    }
    SceneSheet(open = during(STEP_SEVERAL, 1) && !reached(STEP_SEVERAL, 3)) { AccountChoice(accounts) }
    SceneSheet(
        open = step == STEP_PARTS || during(STEP_SEVERAL, 3),
        title = stringResource(R.string.guide_soon_payment_title, shortWithSymbol(money(BILL))),
    ) { PaymentParts(accounts) }
}

/** The account picker of an expense, with the way to more than one account beside the title. */
@Composable
private fun GuideScene.AccountChoice(accounts: SampleAccounts) {
    SearchField("", {}, stringResource(R.string.account_picker_search))
    Column {
        SectionHeader(
            stringResource(R.string.account_group_accounts),
            trailing = {
                TextAction(
                    stringResource(R.string.guide_soon_payment_several),
                    {},
                    // Past its own inner padding, so the word ends where the card does.
                    Modifier.offset(x = FinoraSpacing.lg).anchor(SEVERAL),
                )
            },
        )
        GroupedCard(Modifier.fillMaxWidth()) {
            listOf(accounts.card, accounts.cash).forEachIndexed { index, account ->
                if (index > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                ListRow(
                    icon = { IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT) },
                    title = account.name,
                    subtitle = account.currency.code,
                    trailing = { if (account == accounts.card) SelectedMark() },
                )
            }
        }
    }
}

/** What each account pays. The app's own state of a divided bill does the sums: the first account gets what the others leave. */
@Composable
private fun GuideScene.PaymentParts(accounts: SampleAccounts) {
    val ticked = reached(STEP_PARTS, 1)
    val typing = reached(STEP_PARTS, 2)
    val typed = if (typing) CASH_PART.take(beat - 2) else ""
    val state = remember(accounts.cash.id, ticked, typing, typed) {
        val rule = if (typed.isEmpty()) ShareRule.Equal else ShareRule.exact(typed, money(BILL))
        val paying = if (ticked) listOf(SplitPerson(accounts.cash.id, rule)) else emptyList()
        SplitSheetState(money(BILL), SplitDraft(ShareRule.Equal, paying), listOf(accounts.cash)).apply { if (typing) open(accounts.cash.id) }
    }
    val parts = state.resolve(RateTable.EMPTY)
    val cash = parts.people.firstOrNull()
    val equally = stringResource(R.string.split_rule_equal)
    // The keypad takes the room of the search, as in the app.
    if (!typing) SearchField("", {}, stringResource(R.string.action_search))
    GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        val alone = cash == null || cash.rule != ShareRule.Equal
        PartRow(accounts.card, parts.mine, money(ON_CARD), if (alone) stringResource(R.string.guide_soon_payment_rest) else equally)
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        PartRow(
            accounts.cash,
            cash?.share,
            money(IN_CASH),
            rule = if (cash?.rule == ShareRule.Equal) equally else stringResource(R.string.split_rule_exact),
            ruleIsSet = cash?.rule != ShareRule.Equal,
            edited = typing,
            modifier = Modifier.anchor(CASH_ROW),
            pillModifier = Modifier.anchor(CASH_AMOUNT),
        )
    }
    val edit = state.edit
    if (edit != null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.guide_soon_payment_part_of, accounts.cash.name),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EditorAmount(
                sign = "",
                amountText = state.editText(RateTable.EMPTY),
                currencySymbol = Eur.symbol,
                symbols = sampleSymbols(),
                isError = false,
                maxFontSize = MaterialTheme.typography.headlineLarge.fontSize,
            )
            FractionRow(state, edit, Eur, onRule = {}, extra = null)
            SceneKeypad()
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(FinoraSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.guide_soon_payment_footer),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AmountText(parts.total.format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
        }
    }
    PrimaryButton(stringResource(R.string.transaction_form_tags_done), {})
}

/** One account of the bill: how its [part] was set, the amount to tap, and what it leaves of [balance]. Null [part]: not ticked. */
@Composable
private fun PartRow(
    account: Account,
    part: Money?,
    balance: Money,
    rule: String,
    ruleIsSet: Boolean = false,
    edited: Boolean = false,
    modifier: Modifier = Modifier,
    pillModifier: Modifier = Modifier,
) {
    Column(modifier) {
        SelectableRow(
            title = account.name,
            selected = part != null,
            onClick = {},
            icon = { IconBadge(account.icon, account.color, ColorPalette.ACCOUNT_DEFAULT) },
            subtitle = rule.takeIf { part != null },
            subtitleColor = if (ruleIsSet) MaterialTheme.colorScheme.primary else Color.Unspecified,
            value = part?.let { { AmountPill(it.format(), selected = edited, onClick = {}, modifier = pillModifier) } },
        )
        if (part != null) Left(balance - part)
    }
}

/** "2200.00 € left", or "below zero: -850.00 €" in red. */
@Composable
private fun Left(money: Money) {
    val belowZero = money.amountMinor < 0
    Text(
        stringResource(if (belowZero) R.string.guide_soon_payment_below_zero else R.string.guide_soon_payment_left, money.format()),
        Modifier.padding(start = ListRowIconInset, end = ListRowInset, bottom = FinoraSpacing.md),
        style = MaterialTheme.typography.bodySmall,
        color = if (belowZero) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The rent as History shows it: the whole bill. No account beside the category, since both have a line of their own. */
@Composable
private fun rentPaid(accounts: SampleAccounts): TransactionItem =
    sampleEntry(9, null, sampleCategory("rent"), accounts.card.copy(name = ""), BILL, hour = 18)

/** Under the rent in History: which account paid what. */
@Composable
private fun PaymentLines(accounts: SampleAccounts) {
    Row(
        Modifier.fillMaxWidth().padding(start = ListRowInset, end = ListRowInset, bottom = FinoraSpacing.md).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
    ) {
        Box(Modifier.width(FinoraSize.badge).fillMaxHeight(), Alignment.Center) {
            Box(Modifier.width(FinoraSize.ring).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            PaymentLine(accounts.card, "3000")
            PaymentLine(accounts.cash, CASH_PART)
        }
    }
}

@Composable
private fun ColumnScope.PaymentLine(account: Account, paid: String) {
    Row(
        Modifier.align(Alignment.Start),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            IconCatalog.get(account.icon),
            contentDescription = null,
            Modifier.size(IconSize.Small),
            tint = MaterialTheme.finance.accent(ColorPalette.resolve(account.color, ColorPalette.ACCOUNT_DEFAULT)),
        )
        Text(
            account.name,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText((-money(paid)).format(), AmountSmallStyle, MaterialTheme.colorScheme.onSurface, animate = false)
    }
}
