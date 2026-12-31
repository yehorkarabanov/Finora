package com.yehor.finora.ui.guide.scenes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.navigation.barRaisesActions
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.display.FinoraSnackbar
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.designsystem.component.list.FinoraDivider
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.ListRowInset
import com.yehor.finora.designsystem.component.list.liftScaleOf
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.theme.Dimens
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.lineHeight
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.ui.accounts.AccountReorderRow
import com.yehor.finora.ui.accounts.AccountRow
import com.yehor.finora.ui.accounts.AccountsPicture
import com.yehor.finora.ui.guide.stage.Beat
import com.yehor.finora.ui.guide.stage.GuideAction
import com.yehor.finora.ui.guide.stage.GuideChapter
import com.yehor.finora.ui.guide.stage.GuideScene
import com.yehor.finora.ui.guide.stage.GuideStep
import com.yehor.finora.ui.guide.stage.KEYPAD_ANCHOR
import com.yehor.finora.ui.guide.stage.hold
import com.yehor.finora.ui.guide.stage.swipeLeft
import com.yehor.finora.ui.guide.stage.tap
import com.yehor.finora.ui.guide.stage.unlessStill
import com.yehor.finora.ui.guide.stage.wait
import com.yehor.finora.ui.navigation.Tab
import com.yehor.finora.ui.navigation.shellSnackbarBottom
import com.yehor.finora.ui.operations.AmountCalculatorState
import com.yehor.finora.ui.operations.AmountExpression
import com.yehor.finora.ui.operations.CalculatorToggle
import com.yehor.finora.ui.operations.EditorMode
import com.yehor.finora.ui.operations.ExpressionLine
import kotlin.math.roundToInt

private const val CONTENT = "content"
private const val CALCULATOR = "calculator"
private const val CALCULATOR_PAD = "calculatorPad"
private const val ROWS = "rows"

/** Steps of the chapter, by what the finger does. */
private const val STEP_HOLD_TAB = 0
private const val STEP_SWIPE = 1
private const val STEP_REPEAT = 2
private const val STEP_CALCULATOR = 3
private const val STEP_RESET = 4
private const val STEP_ORDER = 5

/** The last entry: a dinner for three, copied in the third step and divided in the fourth. */
private const val DINNER = "84"

/** Typed after [DINNER] on the calculator: my third of it and a tip. */
private const val MY_PART = "/3+5"

/** Where a swipe over Home goes: below its chart, which takes swipes for itself. */
private const val BELOW_CHART_Y = 0.74f

/** The account that is dragged, and where it ends up. */
private const val HELD_FROM = 2
private const val HELD_TO = 0
private const val ORDER_ROWS = 3

/** The shortcuts nobody finds by looking. */
internal val GesturesChapter = GuideChapter(
    topic = GuideTopic.GESTURES,
    title = R.string.guide_gestures_title,
    summary = R.string.guide_gestures_summary,
    icon = { AppIcons.Idea },
    steps = listOf(
        GuideStep(
            R.string.guide_gestures_1_title,
            R.string.guide_gestures_1_text,
            textWithActions = R.string.guide_gestures_1_text_actions,
            beats = listOf(hold(tabAnchor(Tab.DASHBOARD)), wait(1_200)),
        ),
        GuideStep(
            R.string.guide_gestures_2_title,
            R.string.guide_gestures_2_text,
            beats = listOf(
                Beat.Swipe(CONTENT, fromX = 0.8f, toX = 0.25f, y = BELOW_CHART_Y),
                wait(900),
                hold(tabAnchor(Tab.DASHBOARD)),
                swipeLeft(KEYPAD_ANCHOR),
                wait(900),
            ),
        ),
        GuideStep(
            R.string.guide_gestures_3_title,
            R.string.guide_gestures_3_text,
            beats = listOf(hold(FAB_ANCHOR), wait(1_000), tap(EDITOR_NEXT_ANCHOR), wait(900)),
        ),
        GuideStep(
            R.string.guide_gestures_4_title,
            R.string.guide_gestures_4_text,
            beats = listOf(tap(CALCULATOR)) + MY_PART.map(::calculatorKey) + wait(900),
            mood = NoraMood.ATTENTIVE,
        ),
        GuideStep(
            R.string.guide_gestures_5_title,
            R.string.guide_gestures_5_text,
            labels = listOf(R.string.action_undo),
            beats = listOf(wait(900), tap(tabAnchor(Tab.TRANSACTIONS)), wait(1_200)),
        ),
        GuideStep(
            R.string.guide_gestures_6_title,
            R.string.guide_gestures_6_text,
            beats = listOf(
                Beat.Tap(ROWS, y = rowMiddle(HELD_FROM), hold = true, stay = true),
                Beat.Swipe(ROWS, fromX = 0.5f, toX = 0.5f, y = rowMiddle(HELD_FROM), toY = rowMiddle(HELD_TO)),
                wait(900),
            ),
        ),
    ),
    action = GuideAction.ACCOUNTS,
    picture = { GesturesPicture() },
)

/** A tap on [key] of the calculator's pad. */
private fun calculatorKey(key: Char): Beat {
    val index = AmountExpression.PAD_KEYS.indexOf(key.toString())
    val columns = AmountExpression.PAD_COLUMNS
    val rows = AmountExpression.PAD_KEYS.size / columns
    return Beat.Tap(CALCULATOR_PAD, (index % columns + 0.5f) / columns, (index / columns + 0.5f) / rows)
}

/** The middle of row [index] of the dragged list, as a part of the list's height. */
private fun rowMiddle(index: Int): Float = (index + 0.5f) / ORDER_ROWS

@Composable
private fun GuideScene.GesturesPicture() {
    val accounts = sampleAccounts()
    // A held tab of this bar opens its menu; the other one opens the form at once.
    val menus = MaterialTheme.barRaisesActions
    // The menu comes while the finger is down on the tab, and stays for the rest of the step.
    val pressed by remember { derivedStateOf { marker.pressed.value > 0.5f } }
    val menuOpen = menus && step == STEP_HOLD_TAB && (beat > 0 || pressed)
    val swipedAway = during(STEP_SWIPE, 1) && !reached(STEP_SWIPE, 3)
    val tab = when (step) {
        STEP_HOLD_TAB -> if (reached(STEP_HOLD_TAB, 1) && !menus) Tab.DASHBOARD else Tab.ACCOUNTS
        STEP_SWIPE -> if (swipedAway) Tab.TRANSACTIONS else Tab.DASHBOARD
        STEP_ORDER -> Tab.ACCOUNTS
        else -> Tab.TRANSACTIONS
    }
    Box(Modifier.fillMaxSize().anchor(CONTENT)) {
        SceneTabs(tab, swiped = swipedAway, menu = Tab.DASHBOARD.takeIf { menuOpen }) { shown ->
            when (shown) {
                Tab.ACCOUNTS -> OrderTab(accounts)
                Tab.TRANSACTIONS -> LongHistory(accounts)
                else -> HomeTab(sampleRecent(accounts))
            }
        }
    }
    val formOpen = when (step) {
        STEP_HOLD_TAB -> reached(STEP_HOLD_TAB, 1) && !menus
        STEP_SWIPE -> reached(STEP_SWIPE, 3)
        STEP_REPEAT -> reached(STEP_REPEAT, 1)
        STEP_CALCULATOR -> true
        else -> false
    }
    Over(formOpen) { Form(accounts) }
    SceneSheet(open = during(STEP_REPEAT, 3), title = stringResource(R.string.editor_details)) {
        ExpenseDetails(
            accounts.card,
            after = "1156",
            category = sampleCategory("restaurants_cafes"),
            description = stringResource(R.string.guide_sample_dinner),
        )
    }
    ResetMessage(shown = during(STEP_RESET, 2))
}

/** History with the dinner on top; in the fifth step only the taxis are left of it until the filter goes. */
@Composable
private fun GuideScene.LongHistory(accounts: SampleAccounts) {
    val dinner = sampleEntry(
        7,
        stringResource(R.string.guide_sample_dinner),
        sampleCategory("restaurants_cafes"),
        accounts.card,
        DINNER,
        hour = 9,
        minute = 30,
    )
    val taxi = sampleCategory("taxi")
    val filtered = step == STEP_RESET && !reached(STEP_RESET, 2)
    val today = listOf(dinner) + sampleRecent(accounts).take(2)
    val yesterday = sampleYesterday(accounts)
    HistoryTab(
        today = if (filtered) today.filter { it.category?.id == taxi.id } else today,
        yesterday = if (filtered) yesterday.filter { it.category?.id == taxi.id } else yesterday,
        activeFilter = if (filtered) taxi.name else null,
    )
}

/** "Filters reset" with its Undo, above the add button as in the app. */
@Composable
private fun GuideScene.ResetMessage(shown: Boolean) {
    Box(Modifier.fillMaxSize().padding(bottom = shellSnackbarBottom(fabBound = true)), Alignment.BottomCenter) {
        AnimatedVisibility(
            shown,
            enter = unlessStill(fadeIn(FinoraMotion.fade())),
            exit = unlessStill(fadeOut(FinoraMotion.reducedFade())),
        ) {
            FinoraSnackbar(stringResource(R.string.tab_reset_filters), stringResource(R.string.action_undo), {})
        }
    }
}

/**
 * The keypad stage of a new entry: empty after the first gesture, an income after the second, a copy of the dinner after
 * the third. In the fourth step it has the calculator, the real one, with the keys the marker has pressed so far.
 */
@Composable
private fun GuideScene.Form(accounts: SampleAccounts) {
    val copied = reached(STEP_REPEAT, 1)
    val open = reached(STEP_CALCULATOR, 1)
    val typed = typedKeys(MY_PART, STEP_CALCULATOR, after = 1)
    val calculation = remember(copied, open, typed) { Calculation(if (copied) DINNER else "", open, typed) }
    AmountStage(
        mode = if (reached(STEP_SWIPE, 4) && !copied) EditorMode.INCOME else EditorMode.EXPENSE,
        amount = calculation.amount,
        account = accounts.card,
        // Its room is always there, so opening the calculator moves nothing else.
        expression = {
            Box(Modifier.heightIn(min = lineHeight(MaterialTheme.typography.bodyLarge)), Alignment.Center) {
                if (open) ExpressionLine(calculation.calculator, sampleSymbols())
            }
        },
        quickAmounts = !open,
        quickTrailing = {
            Box(Modifier.anchor(CALCULATOR)) { CalculatorToggle(calculation.calculator, calculation.amount, {}) }
        },
        pad = {
            AnimatedContent(
                open,
                contentAlignment = Alignment.BottomCenter,
                transitionSpec = {
                    unlessStill(
                        fadeIn(FinoraMotion.fade()) togetherWith fadeOut(FinoraMotion.fade()) using
                            SizeTransform(clip = true) { _, _ -> FinoraMotion.fade() },
                    )
                },
                label = "scenePad",
            ) { calculating ->
                if (calculating) SceneKeypad(CALCULATOR_PAD, calculator = true) else SceneKeypad()
            }
        },
    )
}

/** The app's calculator after [typed] was pressed on it, and the [amount] it has written. */
private class Calculation(seed: String, open: Boolean, typed: String) {
    val calculator = AmountCalculatorState.initial()
    var amount = seed
        private set

    init {
        if (open) {
            calculator.open(seed)
            typed.forEach { key -> calculator.key(key.toString(), Eur.scale)?.let { amount = it } }
        }
    }
}

/**
 * Accounts being put in order: the held row comes up, all of them turn into short rows with a handle, and the ones it
 * passes make room, as in the app's own reordering, which only a real finger can start.
 */
@Composable
private fun GuideScene.OrderTab(accounts: SampleAccounts) {
    val reordering = during(STEP_ORDER, 1)
    TabScreen(
        Tab.ACCOUNTS,
        actions = { if (reordering) TextAction(stringResource(R.string.selector_done), {}) else AccountsActions() },
        fab = if (reordering) null else stringResource(R.string.fab_account),
    ) {
        val rows = listOf(
            accounts.card.with(CARD_BALANCE),
            accounts.cash.with(CASH_BALANCE),
            accounts.savings.with(SAVINGS_BALANCE),
        )
        Box {
            // The finger comes down on the third account, whatever it is drawn as, and is on its row then.
            StandIn(ROWS, Modifier.fillMaxWidth().height(FinoraSize.row * ORDER_ROWS))
            AccountsPicture(rows, SampleTrends::get, ordering = reordering) { OrderRows(rows, reordering) }
        }
    }
}

@Composable
private fun GuideScene.OrderRows(rows: List<AccountWithBalance>, reordering: Boolean) {
    GroupedCard(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(FinoraSize.row * ORDER_ROWS)) {
            val lifted = reordering && !reached(STEP_ORDER, 2)
            val rowHeight = with(LocalDensity.current) { FinoraSize.row.toPx() }
            val pickedUpAt = remember(lifted) { marker.position.value.y }
            val dragged = { if (lifted && !still) marker.position.value.y - pickedUpAt else 0f }
            // The slot the held row is over now.
            val over by remember(lifted, reached(STEP_ORDER, 2)) {
                derivedStateOf {
                    if (reached(STEP_ORDER, 2)) HELD_TO else (HELD_FROM + (dragged() / rowHeight).roundToInt()).coerceIn(HELD_TO, HELD_FROM)
                }
            }
            rows.forEachIndexed { index, item ->
                if (index == HELD_FROM) {
                    HeldRow(item, over, lifted, reordering, rowHeight, dragged)
                } else {
                    val slot = if (index in over until HELD_FROM) index + 1 else index
                    val top by animateFloatAsState(slot * rowHeight, unlessStill(FinoraMotion.settle()), label = "rowTop")
                    OrderRow(item, index, slot > 0, reordering, Modifier.graphicsLayer { translationY = top })
                }
            }
        }
    }
}

/** The row under the finger: raised while [lifted], [dragged] with the marker, then it settles in slot [over]. */
@Composable
private fun GuideScene.HeldRow(
    item: AccountWithBalance,
    over: Int,
    lifted: Boolean,
    reordering: Boolean,
    rowHeight: Float,
    dragged: () -> Float,
) {
    val lift by animateFloatAsState(if (lifted) 1f else 0f, unlessStill(FinoraMotion.settle()), label = "rowLift")
    // Follows the marker without delay while it is held, glides into its slot after that.
    val top by animateFloatAsState(
        if (lifted) HELD_FROM * rowHeight + dragged() else over * rowHeight,
        if (still || lifted) snap() else FinoraMotion.settle(),
        label = "heldTop",
    )
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh
    val raised = lift > 0f
    val corners = FinoraShape.lg
    OrderRow(
        item,
        HELD_FROM,
        divided = over > 0,
        reordering = reordering,
        modifier = Modifier
            .zIndex(if (raised) 1f else 0f)
            .graphicsLayer {
                translationY = top
                scaleX = liftScaleOf(lift)
                scaleY = liftScaleOf(lift)
                shadowElevation = Dimens.Lists.LiftElevation.toPx() * lift
                shape = corners
                clip = raised
            }
            .then(if (raised) Modifier.background(fill, corners) else Modifier),
    )
}

@Composable
private fun OrderRow(item: AccountWithBalance, index: Int, divided: Boolean, reordering: Boolean, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(FinoraSize.row)) {
        if (reordering) AccountReorderRow(item, Modifier) else AccountRow(item, SampleTrends[index], {}, null)
        if (divided) FinoraDivider(start = ListRowInset, end = ListRowInset)
    }
}
