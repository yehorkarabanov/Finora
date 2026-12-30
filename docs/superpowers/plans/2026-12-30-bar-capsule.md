# The Tab Bar as a Capsule Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** In the Nothing style the tab bar is one glass capsule that grows into the menu of a held tab, on all four tabs.

**Architecture:** `BarLook.Circles` becomes `BarLook.Capsule`; `CircleNavBar` and `HeldTab` become `CapsuleNavBar` and `HeldRows`, drawn with `Modifier.barSurface`. The height of the finger picks a row (a pure function). The shell builds the actions of every tab; a screen is signalled through the navigator where an action is not a route.

**Tech Stack:** Kotlin, Jetpack Compose, Navigation 3, Hilt, Robolectric-free JVM unit tests, instrumented Compose tests.

**Spec:** `docs/superpowers/specs/2026-12-30-bar-capsule-design.md`

## Global Constraints

- Only the Nothing style changes; `PillNavBar` and the behaviour of Finora's long press stay as they are.
- Actions, nearest first: Home: Expense, Income, Transfer. History: Search, Repeat last. Accounts: New account, Transfer, New event. Stats: This month, Last month, Choose period.
- Hints only on Repeat last (what, amount, account), This month and Last month (month and year).
- `docs/ui-design-system.md` and `DesignSystemBoundaryTest` rule the sizes: gaps from `FinoraSpacing`, alphas from `FinoraAlpha`, sizes and shapes in `theme/`, motion from `FinoraMotion`, no `ui/` drawing of glass.
- Every new string in `values`, `values-ru`, `values-uk`.
- Instrumented tests only for changed classes, with `scripts/device-tests.ps1`; never the whole suite, never emulator-5554. Whole unit suite once, at the end.
- Another session may commit in this worktree: add files by path, never `git add -A`. No attribution lines in commits.
- Paths below are under `app/src/main/java/com/yehor/finora/` unless they start otherwise; tests mirror them.

## Review Focus

1. The grown menu over the dimmed page: its blur reads the page before it is dimmed, so the glass must not show a bright page. Look on a device in both themes (Task 2, last step).
2. Large text on a 320x640 screen: rows grow, the finger still picks the row it is on, nothing is cut (Task 1 test with unequal heights; Task 2 device test at 2x).
3. A folded capsule is held and let go without moving: it unfolds and nothing runs (Task 2).
4. Nothing to repeat, or no account: the row is dimmed and lifting over it does nothing (Task 3).
5. An action held from a pushed screen or another tab lands on the right one: "Last month" from an account's page ends on the Stats root (Task 3).

---

### Task 1: Which row is under the finger

**Files:**
- Create: `designsystem/nothing/bar/PickedRow.kt`
- Modify: `designsystem/component/navigation/BarActions.kt`
- Test: `app/src/test/java/com/yehor/finora/designsystem/nothing/bar/PickedRowTest.kt`

**Interfaces:**
- Produces: `internal fun pickedRow(up: Float, heights: IntArray, gap: Int): Int?`. `up` is how far the finger is above the upper edge of the tabs; `heights` are the rows, nearest first; the gap under a row belongs to it.
- Produces: `class BarAction(val label: String, val icon: ImageVector, val enabled: Boolean = true, val hint: String? = null, val onPick: () -> Unit)`.

- [ ] **Step 1: Failing test**

```kotlin
private val rows = intArrayOf(56, 72, 56)
private fun at(up: Float) = pickedRow(up, rows, gap = 4)

@Test fun `on the tabs nothing is picked`() { assertNull(at(-30f)); assertNull(at(0f)) }
@Test fun `the nearest row starts right over the tabs`() { assertEquals(0, at(1f)); assertEquals(0, at(60f)) }
@Test fun `a taller row is as high as it is`() { assertEquals(1, at(61f)); assertEquals(1, at(136f)); assertEquals(2, at(137f)) }
@Test fun `above the top row nothing is picked`() { assertEquals(2, at(196f)); assertNull(at(197f)) }
@Test fun `without rows nothing is picked`() = assertNull(pickedRow(10f, intArrayOf(), 4))
```

- [ ] **Step 2:** `gradlew :app:testDebugUnitTest --tests '*PickedRowTest*'`: fails, `pickedRow` is unresolved.
- [ ] **Step 3:** Implement `pickedRow`; add `hint` to `BarAction` (callers use a trailing lambda, so none changes).
- [ ] **Step 4:** Same command: PASS.
- [ ] **Step 5:** Commit: `Which row of a held tab is under the finger, by height alone`.

### Task 2: The capsule and its menu

**Files:**
- Rename: `designsystem/nothing/bar/CircleNavBar.kt` to `CapsuleNavBar.kt`, `HeldTab.kt` to `HeldRows.kt`
- Modify: `designsystem/theme/FinoraStyle.kt`, `theme/nothing/Nothing.kt`, `component/navigation/{FinoraNavBar,BarState,BarRoom,BarActions}.kt`, `component/navigation/AddFab.kt` (only if `followsBar` needs the new names), `designsystem/catalog/{CatalogNavigation,ComponentCatalog}.kt`, `ui/navigation/FinoraShell.kt`, `ui/guide/scenes/{SceneKit,SampleScreens}.kt`
- Test: `app/src/androidTest/java/com/yehor/finora/ui/navigation/CircleNavBarTest.kt` (rename to `CapsuleNavBarTest.kt`), `BarActionsTest.kt`

**Interfaces:**
- Consumes: `pickedRow`, `BarAction.hint` (Task 1).
- Produces: `data class Capsule(val open: Color, val held: Color) : BarLook` (dark: white at .12 and .06; light: white at .84 and .40).
- Produces: `internal object CapsuleBar`: `Height = 64.dp`, `TabHeight = 56.dp`, `FoldedWidth = 232.dp`, `FoldedHeight = 52.dp`, `FoldedTabHeight = 44.dp`, `RowHeight = 56.dp` (a minimum), `FoldedDrop = 0.dp` unless the add button needs it, `FoldedButtonDrop = 12.dp`, the icon, name-line, `HELD_PAGE` and `HeldBlur` values of `CircleBar`, and `val CapsuleShape = RoundedCornerShape(32.dp)`.
- Produces: `internal fun capsuleRoom(gap: Dp): BarRoom`: `top = gap + 64`, `buttonBottom = top + lg`, `buttonHeight = FinoraSize.touch`, `above = lg`, `content = top + lg`.
- Produces: `fun Modifier.underBar(bar: BarState): Modifier` (the `shown` parameter and the melting `drawWithCache` go; the fold connection and the held dim stay).
- `BarHold` gains `var rowHeights: IntArray`, written while the rows are laid out.

What it looks like (all from the spec): 16dp from the sides, `barGap()` over the system bar; `barSurface(CapsuleShape)`; inside, 4dp from the edge (the mockup had 6, the grid has none), four equal tabs with icon over name, the open one on a `look.open` pill, the held one on `look.held`. Names are left out as now (they do not fit their width, or the line is taller than `TallestNameLine`). Folded: names fade, width and height go to the folded values, centred, the bottom edge stays. Held: the same glass grows upwards (`FinoraMotion.barPill()`, snap with reduce motion) and shows the rows over the tabs, 4dp apart, nearest first: icon, label `titleMedium`, `hint` under it `bodySmall` on one line with an ellipsis, 24dp from the sides; the picked row is an `onBackground` pill with `background` ink; a disabled one is at `FinoraAlpha.DISABLED`. The last actions stay drawn until the glass has closed. Haptics, cancelling, the tap wave, custom accessibility actions and `NAV_LABEL_TAG` stay as they are. The finger's x is ignored: `up = -finger.position.y`.

- [ ] **Step 1: Change the tests.** In `BarActionsTest` slide up by 32, 92 and 152dp, and add:

```kotlin
@Test fun whereTheFingerIsSidewaysDoesNotMatter()   // hold History, moveTo(Offset(centerX + 200.dp, -32.dp)), up: TransactionNew(EXPENSE)
@Test fun backOnTheTabsOrOverTheTopNothingRuns()    // slideUp(32), slideUp(-28), up: nowhere. slideUp(400), up: nowhere
```

`lettingGoElsewhereDoesNothing` keeps its endings, with 400 in place of 300. In `CapsuleNavBarTest` keep every test and add:

```kotlin
@Test fun aFoldedBarThatIsHeldUnfoldsAndRunsNothing()  // fold(), long press on a tab with actions, up: !bar.folded, no onPick
@Test fun atTwoTimesEveryRowCanStillBeReached()        // fontScale 2f, 320x640: slide to the top row's centre, up: its onPick ran
```

- [ ] **Step 2:** Implement the look, sizes, room, bar, rows and `underBar`; update the catalog. In the guide's drawn phone wrap the screen in `BlurScope` and put `blurSource()` on the content that runs behind the bar, so it does not read through the glass.
- [ ] **Step 3:** `gradlew :app:testDebugUnitTest --tests '*DesignSystem*' --tests '*BarFold*' --tests '*BarWave*' --tests '*ShellFabLayout*'`: PASS.
- [ ] **Step 4:** `pwsh scripts/device-tests.ps1 CapsuleNavBarTest, BarActionsTest, FinoraNavBarTest`: PASS.
- [ ] **Step 5:** Run the app in the Nothing style on the test emulator or a phone and look at: rest, folded, held, light and dark (Review Focus 1). Send the owner the light ones: they have not seen them.
- [ ] **Step 6:** Commit and push: `The tab bar is a capsule that grows into the menu of a held tab`.

### Task 3: The actions of the four tabs

**Files:**
- Create: `ui/navigation/TabActions.kt` (takes `addActions` and `navBarItems` out of `FinoraShell.kt`)
- Modify: `ui/navigation/{FinoraShell,FinoraNavigator,ShellViewModel,TabQuickAction}.kt`, `ui/navigation/entries/StatisticsEntries.kt`, `ui/analytics/{StatisticsScreen,StatisticsViewModel}.kt`, `app/src/main/res/values{,-ru,-uk}/strings.xml`
- Test: `app/src/test/java/com/yehor/finora/ui/navigation/FinoraNavigatorTest.kt`, `ui/analytics/StatisticsViewModelPeriodTest.kt`, `app/src/androidTest/.../ui/navigation/BarActionsTest.kt`

**Interfaces:**
- Consumes: `BarAction` with `hint` (Task 1).
- Produces: `FinoraNavigator.showMonth(monthsBack: Int)` (goes to the Stats root like `quickAction`, then sends) and `val monthRequests: ReceiveChannel<Int>`, conflated.
- Produces: `StatisticsViewModel.showMonth(monthsBack: Int)`: the current month shifted back, the category path cleared, the preview dropped.
- Produces: `fun <T> QuickActionEffect(events: ReceiveChannel<T>?, onAction: (T) -> Unit)`.
- Produces: `data class RepeatOffer(val source: RepeatSource, val hint: String)` and `ShellViewModel.lastOperation: StateFlow<TransactionItem?>` (`observeLastRepeatable` then `observeTransaction`, null when there is none).
- Produces: `@Composable internal fun tabActions(navigator: FinoraNavigator, canTransfer: Boolean, repeat: RepeatOffer?): Map<Tab, List<BarAction>>` and `navBarItems(actions: Map<Tab, List<BarAction>> = emptyMap())`.

What each action does: Expense, Income, Transfer: `navigate(TransactionNew(mode))`. Search: `quickAction(Tab.TRANSACTIONS)`. Repeat last: `navigate(repeatLastRoute(source))`, disabled without an offer. New account: `quickAction(Tab.ACCOUNTS)`. New event: `navigate(EventNew)`. This month, Last month: `showMonth(0)`, `showMonth(1)`, hinted with `monthYearName`. Choose period: `quickAction(Tab.STATISTICS)`. Both Transfers are disabled when `!canTransfer`. The repeat hint is `"<title> · <amount> · <account>"`, each written as `ui/common/TransactionRow.kt` writes it.

- [ ] **Step 1: Failing tests**

```kotlin
// FinoraNavigatorTest: from a pushed AccountDetail on ACCOUNTS
navigator.showMonth(1)
assertEquals(Tab.STATISTICS, navigator.currentTab); assertTrue(navigator.isAtTabRoot)
assertEquals(1, navigator.monthRequests.tryReceive().getOrNull())

// StatisticsViewModelPeriodTest: with the class's fixed today
viewModel.showMonth(1)
// decode(periodKey()): kind == PeriodKind.MONTH, anchor in the month before today's
viewModel.showMonth(0)   // the month of today
```

In `BarActionsTest` replace `holdingTheOtherTabsDoesWhatItDid` with `holdingAnyTabRaisesItsActions` (the custom-action labels of each tab are exactly the Global Constraints' lists), and add `nothingToRepeatIsDimmed` (offer null: slide to the second row of History, up: nowhere) and `theMonthsAskTheStatistics` (slide to the second row of Stats: `monthRequests` gives 1). `FinoraNavigatorTest`'s `quickAction` tests and `inFinoraHoldingOperationsOpensTheSearch` stay unchanged.

- [ ] **Step 2:** `gradlew :app:testDebugUnitTest --tests '*FinoraNavigatorTest*' --tests '*StatisticsViewModelPeriod*'`: fails, `showMonth` is unresolved.
- [ ] **Step 3:** Implement. Stats' hints read the date when composed; the screen takes `monthRequests` only at the tab root, as `periodPickerEvents` does.
- [ ] **Step 4:** Same command: PASS. Then `pwsh scripts/device-tests.ps1 BarActionsTest, CapsuleNavBarTest`: PASS.
- [ ] **Step 5:** Commit and push: `Every tab has its actions when held`.

### Task 4: The guide and the design system notes

**Files:**
- Modify: `app/src/main/res/values{,-ru,-uk}/strings_guide.xml` (`guide_gestures_1_text_actions`), `ui/guide/scenes/GesturesScene.kt` (only if its first two beats promise a form that no longer opens), `docs/ui-design-system.md`

- [ ] **Step 1:** The text says that holding a tab opens its menu and that the finger slides up to an action: Home a new operation, History search or repeating the last one, Accounts a new account, transfer or event, Stats the month or the period. Finora's `guide_gestures_1_text` stays.
- [ ] **Step 2:** Watch the Gestures chapter in the Nothing style: the beats of steps 1 and 2 hold the Home tab, which now raises rows. The words must match what is drawn.
- [ ] **Step 3:** In `docs/ui-design-system.md` replace what it says of circles, `CircleNavBar`, `HeldTab`, the melting list and `underBar(bar, shown)`.
- [ ] **Step 4:** `gradlew :app:testDebugUnitTest` (the whole suite, once): PASS. `pwsh scripts/device-tests.ps1` with the guide's test classes that cover Gestures: PASS.
- [ ] **Step 5:** Commit and push: `The guide and the notes say what holding a tab does`.
