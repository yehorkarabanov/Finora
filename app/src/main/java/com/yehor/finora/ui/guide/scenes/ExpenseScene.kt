package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.list.SwitchRow
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.keys
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.operations.EditorMode

private const val AGAIN = "again"

/** What is typed on the keypad in the first step, after the tap that opens the form. */
private const val AMOUNT = "42"

/** Steps of the chapter, by what they are about. */
private const val STEP_AMOUNT = 0
private const val STEP_CATEGORY = 1
private const val STEP_REST = 2
private const val STEP_AGAIN = 3

/** Recording an expense: the keypad first, then one tap on a category, then save. */
internal val ExpenseChapter = GuideChapter(
    topic = GuideTopic.EXPENSE,
    title = R.string.guide_expense_title,
    summary = R.string.guide_expense_summary,
    icon = AppIcons.Expense,
    steps = listOf(
        GuideStep(
            R.string.guide_expense_1_title,
            R.string.guide_expense_1_text,
            labels = listOf(R.string.transaction_kind_expense),
            beats = listOf(tap(QUICK_EXPENSE_ANCHOR)) + keys(AMOUNT) + wait(600),
        ),
        GuideStep(
            R.string.guide_expense_2_title,
            R.string.guide_expense_2_text,
            beats = listOf(tap(EDITOR_NEXT_ANCHOR), tap(EXPENSE_RECENT_ANCHOR), wait(500)),
        ),
        GuideStep(R.string.guide_expense_3_title, R.string.guide_expense_3_text, beats = listOf(wait(700), wait(500), tap(EXPENSE_SAVE_ANCHOR), wait(900))),
        GuideStep(
            R.string.guide_expense_4_title,
            R.string.guide_expense_4_text,
            labels = listOf(R.string.editor_add_another),
            beats = listOf(tap(AGAIN), wait(600)),
            spot = AGAIN,
        ),
    ),
    action = GuideAction.ADD_EXPENSE,
    picture = { ExpensePicture() },
)

@Composable
private fun GuideScene.ExpensePicture() {
    val accounts = sampleAccounts()
    val formOpen = reached(STEP_AMOUNT, 1)
    // Saved at the end of the third step; the fourth goes back to the form to show its switch.
    val saved = step == STEP_REST && reached(STEP_REST, 3)
    HomeTab(
        recent = sampleRecent(accounts),
        added = sampleEntry(9, stringResource(R.string.guide_sample_supermarket), sampleCategory("groceries"), accounts.card, AMOUNT, hour = 9, minute = 41),
        addedShown = saved,
        spent = if (saved) money(AMOUNT).amountMinor else 0,
    )
    Over(formOpen && !saved) {
        val typedKeys = if (reached(STEP_CATEGORY)) AMOUNT.length else (beat - 1).coerceIn(0, AMOUNT.length)
        AmountStage(EditorMode.EXPENSE, AMOUNT.take(typedKeys), accounts.card, money("1240"))
    }
    SceneSheet(open = reached(STEP_CATEGORY, 1) && !saved, title = stringResource(R.string.editor_details)) {
        DetailsOfExpense(accounts)
    }
}

@Composable
private fun GuideScene.DetailsOfExpense(accounts: SampleAccounts) {
    val chosen = sampleRecentCategories().first().takeIf { reached(STEP_CATEGORY, 2) }
    val description = typed(stringResource(R.string.guide_sample_supermarket), reached(STEP_REST, 1))
    val tag = stringResource(R.string.guide_sample_tag_home).takeIf { reached(STEP_REST, 2) }
    if (step == STEP_AGAIN) {
        ExpenseDetails(accounts.card, "1240", after = "1198", chosen, description, tag) {
            Box(Modifier.anchor(AGAIN)) {
                SwitchRow(stringResource(R.string.editor_add_another), checked = reached(STEP_AGAIN, 1), onCheckedChange = {})
            }
        }
    } else {
        ExpenseDetails(accounts.card, "1240", after = "1198", chosen, description, tag)
    }
}
