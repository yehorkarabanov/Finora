package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.TotalRow
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.PickableAccount
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.money.Money
import com.yehor.finora.domain.operation.TransactionItem
import com.yehor.finora.domain.payment.Payment
import com.yehor.finora.domain.payment.PaymentPart
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.accounts.AccountTrend
import com.yehor.finora.ui.common.AccountPickerContent
import com.yehor.finora.ui.common.AccountPickerData
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.common.SeveralAccountsOption
import com.yehor.finora.ui.common.shortWithSymbol
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.payment.PaymentText
import com.yehor.finora.ui.split.BillLine
import com.yehor.finora.ui.split.SplitSheetState

private const val SEVERAL = "several"
private const val CASH_ROW = "cash"

/** Where the amount is in the row of the cash, as parts of its size. */
private const val AMOUNT_X = 0.72f
private const val AMOUNT_Y = 0.35f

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

/** One bill that two accounts pay: the way in, the parts, and what lists and accounts show afterwards. */
internal val SeveralAccountsChapter = GuideChapter(
    topic = GuideTopic.SEVERAL_ACCOUNTS,
    title = R.string.guide_several_title,
    summary = R.string.guide_several_summary,
    icon = { AppIcons.Account },
    steps = listOf(
        GuideStep(
            R.string.guide_several_1_title,
            R.string.guide_several_1_text,
            labels = listOf(R.string.payment_several),
            beats = listOf(tap(EDITOR_ACCOUNT_ANCHOR), wait(1_100), tap(SEVERAL)),
        ),
        GuideStep(
            R.string.guide_several_2_title,
            R.string.guide_several_2_text,
            beats = listOf(tap(CASH_ROW), Beat.Tap(CASH_ROW, AMOUNT_X, AMOUNT_Y)) + keys(CASH_PART),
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
        HistoryTab(listOf(rentPaid(accounts)) + sampleRecent(accounts))
        Over(reached(STEP_ONE_LINE, 2)) {
            AccountsTab(
                listOf(accounts.card to CARD_LEFT, accounts.cash to CASH_LEFT),
                total = "2350",
                trend = { account, _ -> if (account == accounts.card) CardAfterRent else CashAfterRent },
            )
        }
    } else {
        AmountStage(EditorMode.EXPENSE, BILL, accounts.card, balance = money(ON_CARD))
    }
    SceneSheet(open = during(STEP_SEVERAL, 1) && !reached(STEP_SEVERAL, 3)) { AccountChoice(accounts) }
    SceneSheet(
        open = step == STEP_PARTS || during(STEP_SEVERAL, 3),
        title = stringResource(R.string.payment_title, shortWithSymbol(money(BILL))),
    ) { PaymentParts(accounts) }
}

/** The account picker of an expense, with the way to more than one account beside the title. */
@Composable
private fun GuideScene.AccountChoice(accounts: SampleAccounts) {
    Box {
        AccountPickerContent(
            accounts = listOf(accounts.card, accounts.cash).map { PickableAccount(it, isArchivedOriginal = false) },
            data = AccountPickerData(),
            selectedAccountId = accounts.card.id,
            onSelect = {},
            newDebt = NewDebtOption(Eur) { _, _ -> },
            several = SeveralAccountsOption(note = null, onOpen = {}),
        )
        // Beside the title, under the search.
        StandIn(SEVERAL, Modifier.align(Alignment.TopEnd).padding(top = SeveralTop).size(SeveralWidth, FinoraSize.touch))
    }
}

/** How far "Several" is under the top of the picker: the search and the gap below it. */
private val SeveralTop = 55.dp

/** Room of the word with its icon. */
private val SeveralWidth = 112.dp

/** What each account pays. The app's own state of a divided bill does the sums: the first account gets what the others leave. */
@Composable
private fun GuideScene.PaymentParts(accounts: SampleAccounts) {
    val ticked = reached(STEP_PARTS, 1)
    val typing = reached(STEP_PARTS, 2)
    val typed = typedKeys(CASH_PART, STEP_PARTS, after = 2)
    val state = remember(accounts.cash.id, ticked, typing, typed) {
        val rule = if (typed.isEmpty()) ShareRule.Equal else ShareRule.exact(typed, money(BILL))
        val paying = if (ticked) listOf(SplitPerson(accounts.cash.id, rule)) else emptyList()
        SplitSheetState(money(BILL), SplitDraft(ShareRule.Equal, paying), listOf(accounts.cash), firstHandsOver = true)
            .apply { if (typing) open(accounts.cash.id) }
    }
    BillLine(state.resolve(RateTable.EMPTY)) { id -> if (id == null) accounts.card else accounts.cash }
    // The keypad takes the room of the search, as in the app.
    if (!typing) SearchField("", {}, stringResource(PaymentText.searchHint))
    GroupedCard(Modifier.fillMaxWidth()) {
        BillRow(state, PaymentText, null, first = accounts.card, balance = money(ON_CARD))
        FinoraDivider(start = ListRowIconInset, end = ListRowInset)
        Box(Modifier.anchor(CASH_ROW)) { BillRow(state, PaymentText, accounts.cash, balance = money(IN_CASH)) }
    }
    val edit = state.edit
    if (edit != null) {
        BillKeys(state, edit, stringResource(PaymentText.partOf, accounts.cash.name))
    } else {
        TotalRow(stringResource(PaymentText.footer), state.resolve(RateTable.EMPTY).total.format())
    }
    PrimaryButton(stringResource(R.string.transaction_form_tags_done), {})
}

/** The rent as History shows it: one line for the whole bill, under it what each account paid. */
@Composable
private fun rentPaid(accounts: SampleAccounts): TransactionItem {
    val onCard = money(BILL) - money(CASH_PART)
    fun part(id: Long, account: Account, paid: Money, rule: ShareRule) = PaymentPart(id, account, paid, paid, rule, rate = null, split = null)
    val parts = listOf(
        part(9, accounts.card, onCard, ShareRule.Equal),
        part(10, accounts.cash, money(CASH_PART), ShareRule.exact(CASH_PART, money(BILL))),
    )
    return sampleEntry(9, null, sampleCategory("rent"), accounts.card, onCard.toPlainString(), hour = 18)
        .copy(payment = Payment(1, money(BILL), parts.map { it.account }, parts))
}
