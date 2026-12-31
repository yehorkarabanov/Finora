package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.TotalRow
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.domain.split.ShareRule
import com.yehor.finora.domain.split.SplitCalculator
import com.yehor.finora.domain.split.SplitDraft
import com.yehor.finora.domain.split.SplitPerson
import com.yehor.finora.ui.common.AddPersonRow
import com.yehor.finora.ui.common.NewDebtOption
import com.yehor.finora.ui.common.shortWithSymbol
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.key
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.SplitRowState
import com.yehor.finora.ui.split.BillLine
import com.yehor.finora.ui.split.SplitSheetState
import com.yehor.finora.ui.split.SplitText
import java.time.LocalTime

private const val VADYM = "vadym"
private const val SEARCH = "search"
private const val ADD = "add"
private const val SAVE = "save"

private const val STEP_WHOLE = 0
private const val STEP_WITH_WHOM = 1
private const val STEP_SHARES = 2
private const val STEP_RESULT = 3

/** The bill, typed on the keypad in the first step. */
private const val BILL = "180"

/** The bill of 180 for three: entered whole, shared in the sheet, and what it leaves on the accounts. */
internal val SplitChapter = GuideChapter(
    topic = GuideTopic.SPLIT,
    title = R.string.guide_split_title,
    summary = R.string.guide_split_summary,
    icon = { AppIcons.People },
    steps = listOf(
        GuideStep(
            R.string.guide_split_1_title,
            R.string.guide_split_1_text,
            labels = listOf(R.string.split_row),
            beats = keys(BILL) + tap(EDITOR_NEXT_ANCHOR) + wait(2_000) + tap(EXPENSE_SPLIT_ANCHOR),
        ),
        GuideStep(
            R.string.guide_split_2_title,
            R.string.guide_split_2_text,
            beats = listOf(tap(VADYM), wait(700), tap(SEARCH), wait(900), tap(ADD), wait(900)),
        ),
        GuideStep(
            R.string.guide_split_3_title,
            R.string.guide_split_3_text,
            // The amount of the row, before its check box.
            beats = listOf(Beat.Tap(VADYM, x = 0.74f), tap(BILL_HALF_ANCHOR), wait(1_600), key('8'), key('0'), wait(900)),
        ),
        GuideStep(
            R.string.guide_split_4_title,
            R.string.guide_split_4_text,
            beats = listOf(tap(SAVE), wait(2_600), tap(tabAnchor(Tab.ACCOUNTS)), wait(900)),
            mood = NoraMood.HAPPY,
        ),
    ),
    action = GuideAction.ADD_EXPENSE,
    picture = { SplitPicture() },
)

@Composable
private fun GuideScene.SplitPicture() {
    val accounts = sampleAccounts()
    val saved = reached(STEP_RESULT, 1)
    if (reached(STEP_RESULT, 3)) AccountsAfter(accounts) else HistoryWithBill(accounts, saved)
    Over(!saved) {
        AmountStage(EditorMode.EXPENSE, typedKeys(BILL, STEP_WHOLE), accounts.card)
    }
    SceneSheet(open = reached(STEP_WHOLE, 4) && !saved, title = stringResource(R.string.editor_details)) { BillDetails(accounts) }
    SceneSheet(open = reached(STEP_WHOLE, 6) && !reached(STEP_RESULT)) { Shares(accounts) }
}

/** When the dinner was paid. */
private val DinnerTime = LocalTime.of(21, 40)

@Composable
private fun GuideScene.BillDetails(accounts: SampleAccounts) {
    val dinner = stringResource(R.string.guide_sample_dinner)
    val people = listOf(accounts.vadym, accounts.anna)
    ExpenseDetailsCard(
        accounts.card,
        sampleCategory("restaurants_cafes"),
        if (step == STEP_WHOLE) typed(dinner, started = reached(STEP_WHOLE, 4)) else dinner,
        after = "1060",
        time = DinnerTime,
        split = if (reached(STEP_RESULT)) {
            SplitRowState.Shared(SplitCalculator.resolve(equally(people), money(BILL), { Eur }, RateTable.EMPTY))
        } else {
            SplitRowState.Empty
        },
        people = people,
    )
    SaveExpense(Modifier.anchor(SAVE))
}

private fun equally(people: List<Account>) = SplitDraft(ShareRule.Equal, people.map { SplitPerson(it.id) })

/** The split sheet as it is at this moment, worked out by the app's own state from what has been tapped so far. */
@Composable
private fun GuideScene.shareState(accounts: SampleAccounts): SplitSheetState {
    val (vadym, anna, denys) = listOf(accounts.vadym, accounts.anna, accounts.denys)
    return remember(step, beat, vadym, anna, denys) {
        val added = reached(STEP_WITH_WHOM, 5)
        val ticked = listOfNotNull(vadym.takeIf { reached(STEP_WITH_WHOM, 1) }, anna.takeIf { added })
        // Anna is not in the list until her name is typed.
        SplitSheetState(money(BILL), equally(ticked), if (added) listOf(vadym, anna, denys) else listOf(vadym, denys)).apply {
            if (reached(STEP_SHARES, 1)) open(vadym.id)
            if (reached(STEP_SHARES, 2)) setRule(ShareRule.Fraction(2))
            if (reached(STEP_SHARES, 4)) onText("8", RateTable.EMPTY)
            if (reached(STEP_SHARES, 5)) onText("80", RateTable.EMPTY)
        }
    }
}

/** `SplitSheetContent` with its rows and buttons marked: who shares the bill, then my share or the keypad for one share. */
@Composable
private fun GuideScene.Shares(accounts: SampleAccounts) {
    val state = shareState(accounts)
    val edit = state.edit
    val query = typed(accounts.anna.name, started = during(STEP_WITH_WHOM, 3) && !reached(STEP_WITH_WHOM, 5))
    Column {
        // The real sheet gives the title's place up as well when the keypad needs it.
        if (edit == null) {
            SheetHeader(stringResource(R.string.split_sheet_title, shortWithSymbol(state.total)))
        }
        BillLine(state.resolve(RateTable.EMPTY)) { id -> state.rows.find { it.id == id } }
        if (edit == null) {
            SearchField(
                query,
                {},
                stringResource(R.string.account_picker_search),
                Modifier.padding(bottom = FinoraSpacing.sm).anchor(SEARCH),
            )
        }
        GroupedCard(Modifier.fillMaxWidth()) {
            if (query.isEmpty()) {
                BillRow(state, SplitText, null)
                // With the keypad open there is no room for those who are not in the split.
                state.rows.filter { edit == null || state.isTicked(it.id) }.forEach { person ->
                    FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    Box(if (person == accounts.vadym) Modifier.anchor(VADYM) else Modifier) { BillRow(state, SplitText, person) }
                }
            } else {
                Box(Modifier.anchor(ADD)) { AddPersonRow(query, NewDebtOption(Eur) { _, _ -> }, emptyList()) }
            }
        }
        if (edit == null) {
            TotalRow(stringResource(R.string.split_my_share), state.resolve(RateTable.EMPTY).mine.format())
        } else {
            BillKeys(state, edit, stringResource(R.string.split_share_of, accounts.vadym.name))
        }
        PrimaryButton(stringResource(R.string.transaction_form_tags_done), {})
    }
}

/** History under the form; once [saved], the whole bill is on top with everybody's share. */
@Composable
private fun GuideScene.HistoryWithBill(accounts: SampleAccounts, saved: Boolean) {
    val bill = sampleEntry(
        9,
        stringResource(R.string.guide_sample_dinner),
        sampleCategory("restaurants_cafes"),
        accounts.card,
        BILL,
        DinnerTime.hour,
        DinnerTime.minute,
        split = sampleSplit(BILL, "60", listOf(accounts.vadym to "60", accounts.anna to "60")),
    )
    HistoryTab(today = listOfNotNull(bill.takeIf { saved }) + sampleRecent(accounts))
}

/** The card is 180 down, and two friends owe 60 each. */
@Composable
private fun GuideScene.AccountsAfter(accounts: SampleAccounts) {
    AccountsTab(
        own = listOf(accounts.card to "1060", accounts.cash to CASH_BALANCE),
        debts = listOf(accounts.vadym to "60", accounts.anna to "60"),
        total = "1120",
        trend = { account, usual -> if (account == accounts.card) usual.after("-180") else usual },
    )
}
