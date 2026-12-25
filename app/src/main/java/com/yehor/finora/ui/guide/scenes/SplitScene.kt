package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.display.AmountText
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.input.FilterPill
import com.yehor.finora.designsystem.component.input.SearchField
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowIconInset
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.sheet.SheetHeader
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountStyle
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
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
import com.yehor.finora.ui.operations.CalculatorToggle
import com.yehor.finora.ui.operations.EditorAmount
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.SplitRowState
import com.yehor.finora.ui.operations.rememberAmountCalculator
import com.yehor.finora.ui.split.FractionRow
import com.yehor.finora.ui.split.ShareEdit
import com.yehor.finora.ui.split.ShareRow
import com.yehor.finora.ui.split.SplitSheetState
import com.yehor.finora.ui.split.fractionGlyph
import java.time.LocalTime

private const val VADYM = "vadym"
private const val SEARCH = "search"
private const val ADD = "add"
private const val HALF = "half"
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
    icon = AppIcons.People,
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
            beats = listOf(Beat.Tap(VADYM, x = 0.74f), tap(HALF), wait(1_600), key('8'), key('0'), wait(900)),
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
        val typedKeys = if (step == STEP_WHOLE) beat.coerceAtMost(BILL.length) else BILL.length
        AmountStage(EditorMode.EXPENSE, BILL.take(typedKeys), accounts.card, money("1240"))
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
        "1240",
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
    PrimaryButton(stringResource(R.string.editor_save_expense), {}, Modifier.anchor(SAVE))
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
            if (during(STEP_SHARES, 1)) open(vadym.id)
            if (during(STEP_SHARES, 2)) setRule(ShareRule.Fraction(2))
            if (during(STEP_SHARES, 4)) onText("8", RateTable.EMPTY)
            if (during(STEP_SHARES, 5)) onText("80", RateTable.EMPTY)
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
            SearchField(
                query,
                {},
                stringResource(R.string.account_picker_search),
                Modifier.padding(bottom = FinoraSpacing.sm).anchor(SEARCH),
            )
        }
        GroupedCard(Modifier.fillMaxWidth()) {
            if (query.isEmpty()) {
                Person(state, null)
                // With the keypad open there is no room for those who are not in the split.
                state.rows.filter { edit == null || state.isTicked(it.id) }.forEach { person ->
                    FinoraDivider(start = ListRowIconInset, end = ListRowInset)
                    Box(if (person == accounts.vadym) Modifier.anchor(VADYM) else Modifier) { Person(state, person) }
                }
            } else {
                Box(Modifier.anchor(ADD)) { AddPersonRow(query, NewDebtOption(Eur) { _, _ -> }, emptyList()) }
            }
        }
        if (edit == null) MyShare(state) else ShareKeys(state, edit, accounts.vadym)
        PrimaryButton(stringResource(R.string.transaction_form_tags_done), {})
    }
}

/** One row of the sheet; [person] is null for me. */
@Composable
private fun Person(state: SplitSheetState, person: Account?) {
    val split = state.resolve(RateTable.EMPTY)
    val share = split.people.find { it.accountId == person?.id }
    ShareRow(
        account = person,
        ticked = state.isTicked(person?.id),
        rule = if (person == null) split.myRule else state.ruleOf(person.id),
        share = share,
        amount = share?.share ?: split.mine,
        stale = false,
        edited = person != null && state.edit?.accountId == person.id,
        onToggle = {},
        onEdit = {},
    )
}

@Composable
private fun MyShare(state: SplitSheetState) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.split_my_share),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText(state.resolve(RateTable.EMPTY).mine.format(), AmountStyle, MaterialTheme.colorScheme.onSurface, animate = false)
    }
}

/**
 * The keypad half of the sheet: [person]'s share, the fractions and the keys. `ShareKeypad` itself would take the
 * phone's Back button for the drawn sheet.
 */
@Composable
private fun GuideScene.ShareKeys(state: SplitSheetState, edit: ShareEdit, person: Account) {
    val text = state.editText(RateTable.EMPTY)
    Column(Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.split_share_of, person.name),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(FinoraSize.touch))
            Box(Modifier.weight(1f), Alignment.Center) {
                EditorAmount("", text, Eur.symbol, sampleSymbols(), isError = false, MaterialTheme.typography.headlineLarge.fontSize)
            }
            CalculatorToggle(rememberAmountCalculator(), text, {})
        }
        Box {
            FractionRow(state, edit, Eur, onRule = {}, extra = null)
            // Its pills cannot be marked: the same two, unseen, say where the half is in any language.
            Row(Modifier.alpha(0f), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
                FilterPill(stringResource(R.string.split_equal), active = false, onClick = {})
                FilterPill(fractionGlyph(2), active = false, onClick = {}, modifier = Modifier.anchor(HALF))
            }
        }
        SceneKeypad()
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
        own = listOf(accounts.card to "1060", accounts.cash to "60"),
        debts = listOf(accounts.vadym to "60", accounts.anna to "60"),
        total = "1120",
        types = listOf(
            sampleTypeTotal(AccountType.BANK, "1060", counted = true),
            sampleTypeTotal(AccountType.CASH, "60", counted = true),
            sampleTypeTotal(AccountType.DEBT, "120", counted = false),
        ),
        trend = { account, usual -> if (account == accounts.card) usual.after("-180") else usual },
    )
}
