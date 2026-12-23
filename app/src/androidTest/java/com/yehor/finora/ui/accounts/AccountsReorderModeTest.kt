package com.yehor.finora.ui.accounts

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.account.Account
import com.yehor.finora.domain.account.AccountType
import com.yehor.finora.domain.account.AccountWithBalance
import com.yehor.finora.domain.account.Balance
import com.yehor.finora.domain.model.AccountStatus
import com.yehor.finora.domain.money.CurrencyRegistry
import com.yehor.finora.domain.money.Estimate
import com.yehor.finora.domain.money.EstimateBasis
import com.yehor.finora.domain.money.Money
import com.yehor.finora.ui.navigation.LocalShellBottomPadding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountsReorderModeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val usd = CurrencyRegistry.get("USD")

    private fun account(id: Long, name: String, status: AccountStatus = AccountStatus.ACTIVE) =
        AccountWithBalance(
            Account(id, name, usd, AccountType.BANK, null, null, null, status, 0),
            Balance.Value(Money(1_000, usd)),
        )

    private fun state(reordering: Boolean = false, activeCount: Int = 3) = AccountsUiState(
        loading = false,
        active = listOf(account(1, "A"), account(2, "B"), account(3, "C")).take(activeCount),
        archived = listOf(account(4, "Old", AccountStatus.ARCHIVED)),
        valuation = ValuationCardState(Estimate(3_000, usd, EstimateBasis.NATIVE), emptyList(), null),
        displayCurrency = usd,
        reordering = reordering,
    )

    private val opened = mutableListOf<Long>()
    private val moves = mutableListOf<Pair<Int, Int>>()
    private var starts = 0
    private var finishes = 0

    private fun setContent(initial: AccountsUiState): (AccountsUiState) -> Unit {
        var current by mutableStateOf(initial)
        rule.setContent {
            PreviewTheme(dark = false) {
                AccountsContent(
                    current,
                    onOpen = { opened += it },
                    onAdd = {},
                    onAddTransfer = {},
                    onRestore = {},
                    onStartReorder = { starts++ },
                    onMove = { _, from, to -> moves += from to to },
                    onFinishReorder = { finishes++ },
                )
            }
        }
        return { current = it }
    }

    @Test
    fun reorderButtonOnlyWithTwoActive() {
        val update = setContent(state())
        rule.onNodeWithContentDescription("Reorder accounts").assertIsDisplayed()
        update(state(activeCount = 1))
        rule.onNodeWithContentDescription("Reorder accounts").assertDoesNotExist()
    }

    @Test
    fun reorderButtonStartsMode() {
        setContent(state())
        rule.onNodeWithContentDescription("Reorder accounts").performClick()
        rule.runOnIdle { assertEquals(1, starts) }
    }

    @Test
    fun modeHidesChromeAndShowsDone() {
        setContent(state(reordering = true))
        rule.onNodeWithText("Done").assertIsDisplayed()
        rule.onNodeWithContentDescription("Reorder accounts").assertDoesNotExist()
        rule.onNodeWithContentDescription("Add transfer").assertDoesNotExist()
        rule.onNodeWithText("TOTAL", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Old").assertDoesNotExist()
        rule.onNodeWithText("A · USD").performClick()
        rule.runOnIdle { assertEquals(emptyList<Long>(), opened) }
    }

    @Test
    fun doneAndBackFinish() {
        setContent(state(reordering = true))
        rule.onNodeWithText("Done").performClick()
        rule.runOnIdle { assertEquals(1, finishes) }
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.runOnIdle { assertEquals(2, finishes) }
    }

    @Test
    fun disposeFinishes() {
        var shown by mutableStateOf(true)
        rule.setContent {
            PreviewTheme(dark = false) {
                if (shown) {
                    AccountsContent(
                        state(reordering = true),
                        onOpen = {},
                        onAdd = {},
                        onAddTransfer = {},
                        onRestore = {},
                        onFinishReorder = { finishes++ },
                    )
                }
            }
        }
        rule.runOnIdle { assertEquals(0, finishes) }
        shown = false
        rule.runOnIdle { assertEquals(1, finishes) }
    }

    @Test
    fun tapOnRowOpensAccount() {
        setContent(state())
        rule.onNodeWithText("A").performClick()
        rule.runOnIdle { assertEquals(listOf(1L), opened) }
    }

    /** The clickable row must not steal the slot's long press; the mode opens and the tap is dropped. */
    @Test
    fun longPressOnRowStartsModeWithoutOpening() {
        var current by mutableStateOf(state())
        rule.setContent {
            PreviewTheme(dark = false) {
                AccountsContent(
                    current,
                    onOpen = { opened += it },
                    onAdd = {},
                    onAddTransfer = {},
                    onRestore = {},
                    onStartReorder = { starts++; current = current.copy(reordering = true) },
                )
            }
        }
        rule.onNodeWithText("A").performTouchInput { longClick() }
        rule.runOnIdle {
            assertEquals(1, starts)
            assertEquals(emptyList<Long>(), opened)
        }
        rule.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test
    fun moveUpActionCallsOnMove() {
        setContent(state(reordering = true))
        val actions = rule.onNodeWithText("B · USD").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val moveUp = actions.single { it.label == "Move up" }
        rule.runOnIdle { moveUp.action() }
        assertEquals(listOf(1 to 0), moves)
    }

    /** 15 accounts in a 400dp host: holding the last row above the list scrolls it to the top. */
    @Test
    fun dragAutoScrollsLongList() {
        val many = state(reordering = true).copy(active = List(15) { account(it + 1L, "Acc$it") })
        lateinit var listState: LazyListState
        rule.setContent {
            PreviewTheme(dark = false) {
                listState = rememberLazyListState()
                Box(Modifier.height(400.dp)) {
                    AccountsContent(
                        many,
                        onOpen = {},
                        onAdd = {},
                        onAddTransfer = {},
                        onRestore = {},
                        onMove = { _, from, to -> moves += from to to },
                        listState = listState,
                    )
                }
            }
        }
        rule.runOnIdle { listState.dispatchRawDelta(100_000f) }
        rule.waitForIdle()
        assertTrue(rule.runOnIdle { listState.firstVisibleItemScrollOffset } > 0)

        val last = rule.onNodeWithText("Acc14 · USD")
        val top = last.fetchSemanticsNode().boundsInRoot.center.y
        last.performTouchInput {
            // The trailing 48dp handle; then up past the list's top edge, into the title row.
            down(Offset(width - 24.dp.toPx(), height / 2f))
            moveBy(Offset(0f, 10.dp.toPx() - top))
        }
        rule.waitForIdle()
        repeat(3_000 / 16) {
            last.performTouchInput { advanceEventTime(16) }
            rule.mainClock.advanceTimeBy(16)
        }
        rule.waitForIdle()
        last.performTouchInput { up() }
        rule.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
        }
        assertEquals(listOf(14 to 0), moves)
    }

    /**
     * A row held 80dp above the content's bottom (bar 80dp + 8dp padding) is outside the 64dp zone:
     * no scroll. With the FAB clearance (72dp) kept in reorder mode it would sit inside the zone.
     */
    @Test
    fun rowHeldJustAboveBottomBarDoesNotScroll() {
        val many = state(reordering = true).copy(active = List(15) { account(it + 1L, "Acc$it") })
        lateinit var listState: LazyListState
        rule.setContent {
            PreviewTheme(dark = false) {
                listState = rememberLazyListState()
                CompositionLocalProvider(LocalShellBottomPadding provides 80.dp) {
                    Box(Modifier.height(400.dp)) {
                        AccountsContent(
                            many,
                            onOpen = {},
                            onAdd = {},
                            onAddTransfer = {},
                            onRestore = {},
                            onMove = { _, from, to -> moves += from to to },
                            listState = listState,
                        )
                    }
                }
            }
        }
        val row = rule.onNodeWithText("Acc1 · USD")
        val centre = row.fetchSemanticsNode().boundsInRoot.center.y
        val target = with(rule.density) { (400 - 80 - 8 - 80).dp.toPx() } // the list ends at the Box bottom
        row.performTouchInput {
            down(Offset(width - 24.dp.toPx(), height / 2f))
            moveBy(Offset(0f, target - centre))
        }
        rule.waitForIdle()
        repeat(1_000 / 16) {
            row.performTouchInput { advanceEventTime(16) }
            rule.mainClock.advanceTimeBy(16)
        }
        rule.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
        }
        row.performTouchInput { up() }
        rule.waitForIdle()
    }
}
