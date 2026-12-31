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
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.rate.RateTable
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.SplitRowState
import com.yehor.finora.ui.split.BillMode
import com.yehor.finora.ui.split.BillNote
import com.yehor.finora.ui.split.DebtTransferFooter
import com.yehor.finora.ui.split.DebtTransferText
import com.yehor.finora.ui.split.SplitSheetState
import java.time.LocalTime

private const val ANNA = "anna"
private const val DONE = "done"
private const val SAVE = "save"

private const val STEP_OWN = 0
private const val STEP_ADD = 1
private const val STEP_RESULT = 2
private const val STEP_ONLY = 3
private const val STEP_EVENT = 4

/** What Vadym paid for me, and for Anna just as much. */
private const val PART = "40"
private const val BOTH = "80"

/** Vadym paid for me and for Anna: my own debt, hers on top of it, only hers, and the same in an event. */
internal val DebtTransferChapter = GuideChapter(
    topic = GuideTopic.DEBT_TRANSFER,
    title = R.string.guide_debt_transfer_title,
    summary = R.string.guide_debt_transfer_summary,
    icon = AppIcons.Transfer,
    steps = listOf(
        GuideStep(
            R.string.guide_debt_transfer_1_title,
            R.string.guide_debt_transfer_1_text,
            labels = listOf(R.string.debt_transfer),
            beats = keys(PART) + tap(EDITOR_NEXT_ANCHOR) + wait(2_000) + tap(EXPENSE_SPLIT_ANCHOR),
        ),
        GuideStep(
            R.string.guide_debt_transfer_2_title,
            R.string.guide_debt_transfer_2_text,
            beats = listOf(wait(700), tap(ANNA), wait(2_200), tap(DONE), wait(1_200)),
        ),
        GuideStep(
            R.string.guide_debt_transfer_3_title,
            R.string.guide_debt_transfer_3_text,
            beats = listOf(tap(SAVE), wait(2_600), tap(tabAnchor(Tab.ACCOUNTS)), wait(900)),
        ),
        GuideStep(
            R.string.guide_debt_transfer_4_title,
            R.string.guide_debt_transfer_4_text,
            labels = listOf(R.string.editor_next),
            beats = listOf(wait(700), tap(EDITOR_NEXT_ANCHOR), wait(900), tap(EXPENSE_SPLIT_ANCHOR), wait(700), tap(ANNA)) + keys(PART) + wait(900),
        ),
        GuideStep(
            R.string.guide_debt_transfer_5_title,
            R.string.guide_debt_transfer_5_text,
            beats = listOf(
                wait(1_200), tap(EVENT_ROUTES_ANCHOR), wait(900), tap(EVENT_ROUTE_ROW_ANCHOR), wait(500), tap(EVENT_ROUTE_PILL_ANCHOR),
                wait(1_500), tap(EVENT_ROUTE_DONE_ANCHOR), wait(1_200),
            ),
            mood = NoraMood.HAPPY,
        ),
    ),
    action = GuideAction.ADD_EXPENSE,
    picture = { DebtTransferPicture() },
)

@Composable
private fun GuideScene.DebtTransferPicture() {
    val accounts = sampleAccounts()
    if (step == STEP_EVENT) {
        PartyWithRoutes(accounts)
        return
    }
    val saved = reached(STEP_RESULT, 1)
    if (during(STEP_RESULT, 3)) AccountsAfter(accounts) else HistoryWithTransfer(accounts, saved)
    Over(!saved || step == STEP_ONLY) {
        AmountStage(EditorMode.EXPENSE, if (step == STEP_ONLY) "" else typedKeys(PART, STEP_OWN), accounts.vadym, balance = money("0"))
    }
    val detailsOpen = reached(STEP_OWN, 3) && !saved || during(STEP_ONLY, 2)
    SceneSheet(open = detailsOpen, title = stringResource(R.string.editor_details)) { TransferDetails(accounts) }
    val sheetOpen = reached(STEP_OWN, 5) && !reached(STEP_ADD, 4) || during(STEP_ONLY, 4)
    SceneSheet(open = sheetOpen) { AddedDebts(accounts) }
}

/** When the dinner was paid. */
private val DinnerTime = LocalTime.of(21, 40)

/** The details of an expense that Vadym paid, with his debt as the account. */
@Composable
private fun GuideScene.TransferDetails(accounts: SampleAccounts) {
    val state = addedDebts(accounts)
    // The sheet over the form gives its answer only when it closes.
    val added = reached(STEP_ADD, 4) && step != STEP_ONLY
    val own = if (step == STEP_ONLY) "0" else PART
    ExpenseDetailsCard(
        accounts.vadym,
        sampleCategory("restaurants_cafes"),
        stringResource(R.string.guide_sample_dinner),
        after = if (added) "-$BOTH" else "-$own",
        time = DinnerTime,
        split = SplitRowState.Transfer(if (added) state.resolve(RateTable.EMPTY) else null),
        people = listOf(accounts.anna),
        balance = money("0"),
    )
    SaveExpense(Modifier.anchor(SAVE))
}

/** The sheet as it is at this moment, worked out by the app's own state from what has been tapped so far. */
@Composable
private fun GuideScene.addedDebts(accounts: SampleAccounts): SplitSheetState {
    val (anna, denys) = listOf(accounts.anna, accounts.denys)
    return remember(step, beat, anna, denys) {
        val only = step == STEP_ONLY
        SplitSheetState(money(if (only) "0" else PART), null, listOf(anna, denys), BillMode.ADDED).apply {
            if (if (only) reached(STEP_ONLY, 6) else reached(STEP_ADD, 2)) toggle(anna.id)
            // With nothing of my own the keypad is open already.
            if (only) typedKeys(PART, STEP_ONLY, after = 6).takeIf { it.isNotEmpty() }?.let { onText(it, RateTable.EMPTY) }
        }
    }
}

/** `DebtTransferSheetContent` with its rows and buttons marked: whose debt comes on top of mine, or the keypad for it. */
@Composable
private fun GuideScene.AddedDebts(accounts: SampleAccounts) {
    val state = addedDebts(accounts)
    val edit = state.edit
    val split = state.resolve(RateTable.EMPTY)
    Column {
        // The real sheet gives the title's place up as well when the keypad needs it.
        if (edit == null) {
            SheetHeader(stringResource(R.string.debt_transfer))
            BillNote(R.string.debt_transfer_note)
            SearchField("", {}, stringResource(R.string.account_picker_search), Modifier.padding(bottom = FinoraSpacing.sm))
        }
        GroupedCard(Modifier.fillMaxWidth()) {
            state.rows.filter { edit == null || state.isTicked(it.id) }.forEachIndexed { i, person ->
                if (i > 0) FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                Box(if (person == accounts.anna) Modifier.anchor(ANNA) else Modifier) { BillRow(state, DebtTransferText, person) }
            }
        }
        if (edit == null) {
            DebtTransferFooter(split.mine, split.total, accounts.vadym)
        } else {
            BillKeys(state, edit, stringResource(R.string.debt_transfer_part_of, accounts.anna.name))
        }
        PrimaryButton(stringResource(R.string.transaction_form_tags_done), {}, Modifier.anchor(DONE))
    }
}

/** History under the form; once [saved], the whole 80 is on top with my part and Anna's debt. */
@Composable
private fun GuideScene.HistoryWithTransfer(accounts: SampleAccounts, saved: Boolean) {
    val dinner = sampleEntry(
        9,
        stringResource(R.string.guide_sample_dinner),
        sampleCategory("restaurants_cafes"),
        accounts.vadym,
        BOTH,
        DinnerTime.hour,
        DinnerTime.minute,
        split = sampleSplit(BOTH, PART, listOf(accounts.anna to PART)),
    )
    HistoryTab(today = listOfNotNull(dinner.takeIf { saved }) + sampleRecent(accounts))
}

/** My own accounts are as they were: I owe Vadym for both of us, and Anna owes me. */
@Composable
private fun GuideScene.AccountsAfter(accounts: SampleAccounts) {
    AccountsTab(
        own = listOf(accounts.card to CARD_BALANCE, accounts.cash to CASH_BALANCE),
        debts = listOf(accounts.vadym to "-$BOTH", accounts.anna to PART),
        total = "1300",
    )
}

/** The party of the events chapter: Denys, who owes Vadym and me, settles up with me alone. */
@Composable
private fun GuideScene.PartyWithRoutes(accounts: SampleAccounts) {
    val split = sampleParty(accounts, groceries = true, pizza = true, PartyShares.WITHOUT_DRINKS, PartyStage.SPLIT)
    val done = reached(STEP_EVENT, 8)
    EventPage(if (done) split.withDenysThroughMe() else split, toEnd = true, addShown = false, dialOpen = false)
    SceneSheet(open = during(STEP_EVENT, 2) && !done) {
        DenysThroughMe(split, open = reached(STEP_EVENT, 4), chosen = reached(STEP_EVENT, 6))
    }
}
