# Account Statistics + CSV Export Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rebuild Statistics → Accounts → account as a "how it changed" waterfall screen (B1) and
Export to CSV as labelled filter rows with removable chips and a live file summary (A2), adding two
reusable design-system components: `WaterfallChart` and `ChipsRow`.

**Architecture:** Two new components under `designsystem/` (pure geometry and helpers are
JVM-tested; the composables get catalog entries and doc rows). Each screen gets a pure logic file
in its feature package (the step list and hero label for the account; type toggling, chip removal
and summary text for export), then a UI rewrite on top of it. Export gets one new repository call,
`exportSummary`, built from the existing `TransactionQuery.buildWhereClauses`.

**Tech Stack:** Kotlin, Jetpack Compose (Material3 only inside `designsystem/`), Hilt, Room raw
queries, kotlinx.coroutines Flow, JUnit 4 + MockK + `kotlinx-coroutines-test` (JVM), AndroidX
instrumented tests for Room.

**Spec:** `docs/superpowers/specs/2026-11-27-account-stats-csv-export-design.md`. Rules:
`docs/ui-design-system.md`. Mockup: `docs/mockups/account-stats-csv-export.html` (B1, A2).

Source paths are relative to `app/src/main/java/com/yehor/finora/`. JVM tests go under
`app/src/test/java/com/yehor/finora/`, instrumented tests under
`app/src/androidTest/java/com/yehor/finora/`. Line numbers drift, so find call sites with grep.

## Global Constraints

- Only design-system components in `ui/`. No hard-coded `Color(0x…)`, no emoji, no private
  pill/row/card/badge recipe, no new mint fill. `DesignSystemBoundaryTest` stays green.
- Every new public component takes `modifier: Modifier = Modifier`, reads colours from the theme,
  is added to `designsystem/catalog/` with the light and dark previews, and gets a row in
  `docs/ui-design-system.md` §4.
- Animations use `FinoraMotion` specs only (bars: `FinoraMotion.grow()`), with a
  `rememberReduceMotion()` fallback (snap). Previews render the final state.
- Money per §6: every summary number is tappable. A chart is never the only carrier of a number.
- Every user-visible string goes in `res/values/strings.xml` **and** `res/values-ru/strings.xml`.
  Russian uses «тег». Counts use plurals.
- Bottom content and pinned bottom UI add `shellBottomPadding` (`ui/navigation/ShellInsets.kt`).
- Run unit tests with: `./gradlew :app:testDebugUnitTest` (one class:
  `--tests "com.yehor.finora.<pkg>.<Class>"`). Build check: `./gradlew :app:assembleDebug`.

## Review Focus

1. **Negative or zero-crossing balances in the waterfall.** An overdrawn account (start −500, end
   +300) must draw bars on both sides of a visible zero line and never outside the track. Pinned
   by `WaterfallGeometryTest.crossesZero` (Task 1) and `AccountWaterfallTest.negativeStart`
   (Task 4).
2. **Removing the last chip lifts the filter, never empties the export.** Removing the only
   account chip must give `accountIds = emptySet()`, not `NO_ACCOUNT`. Pinned by
   `CsvExportFiltersTest.removeLastAccountMeansAll` (Task 6).
3. **Filter that matches nothing** (including `NO_ACCOUNT`). The summary reads "No transactions
   match…", has no span or currencies, and the button is disabled. Pinned by
   `CsvExportFiltersTest.summaryTextZero` (Task 6) and `exportSummaryNoAccount` (Task 7).
4. **Past period hero label.** On "October 2025" while today is in 2026, the hero must read
   "Balance on 31 Oct 2025", not "Balance now". Pinned by `AccountWaterfallTest.heroLabelPastYear`
   (Task 4).
5. **Transfers between two currencies in the export summary.** A UAH→USD transfer lists both
   currencies. Pinned by `exportSummaryTransferListsBothCurrencies` (Task 7, instrumented).

---

### Task 1: Waterfall geometry (pure)

**Files:**
- Create: `designsystem/chart/WaterfallGeometry.kt`
- Test: `designsystem/chart/WaterfallGeometryTest.kt` (test tree)

**Interfaces:**
- Produces:
  ```kotlin
  enum class WaterfallKind { TOTAL, DELTA }
  /** One bar as fractions of the track width, 0f..1f; start <= end. */
  data class WaterfallSpan(val start: Float, val end: Float)
  data class WaterfallLayout(val spans: List<WaterfallSpan>, val zero: Float?) // zero = x of 0 when the domain crosses 0, else null
  fun waterfallLayout(values: List<Long>, kinds: List<WaterfallKind>): WaterfallLayout
  ```

- [ ] **Step 1: Write the failing tests** in `WaterfallGeometryTest` (assert with a `1e-4f` delta):
  - `positiveFlow`: values `[21870, 18400, 2000, -14959, -3000, 24311]`, kinds
    `[TOTAL, DELTA, DELTA, DELTA, DELTA, TOTAL]`. The domain is 0..42270, so the spans are
    `[0, .5174]`, `[.5174, .9527]`, `[.9527, 1]`, `[.6461, 1]`, `[.5751, .6461]`, `[0, .5751]`, and
    `zero == null`.
  - `crossesZero`: `[-500, 1000, -200, 300]`, kinds `[TOTAL, DELTA, DELTA, TOTAL]`. The domain is
    −500..500, so the spans are `[0, .5]`, `[0, 1]`, `[.8, 1]`, `[.5, .8]`, and `zero == .5f`.
  - `allNegative`: `[-100, -50, -150]`, kinds `[TOTAL, DELTA, TOTAL]`. The domain is −150..0, the
    spans are `[.3333, 1]`, `[0, .3333]`, `[0, 1]`, and `zero == null`. Zero sits on the edge, so
    no line is drawn.
  - `zeroDeltaIsEmpty`: a DELTA of 0 gives `start == end`.
  - `allZero`: `[0, 0]`, kinds `[TOTAL, TOTAL]`. All spans are `[0, 0]`, with no division by zero.
  - `totalResetsRunning`: `[100, 50, 0, 20]`, kinds `[TOTAL, DELTA, TOTAL, DELTA]`. The last span
    is `[0, 20/150]`.
  - `mismatchedSizesThrow`: `values.size != kinds.size` → `IllegalArgumentException`.

- [ ] **Step 2: Run them and see them fail.** `./gradlew :app:testDebugUnitTest --tests "com.yehor.finora.designsystem.chart.WaterfallGeometryTest"`. Expected: compile failure, unresolved `waterfallLayout`.

- [ ] **Step 3: Implement `waterfallLayout`.** Algorithm (from spec §7.1):
  ```
  running = 0; points = [0]
  for each (v, kind): TOTAL → bar = [min(0,v), max(0,v)], running = v
                      DELTA → bar = [min(running, running+v), max(...)], running += v
                      points += bar ends
  lo = min(points), hi = max(points); range = hi - lo (0 → every span [0,0], zero null)
  map x → (x - lo) / range; zero = map(0) when lo < 0 < hi, else null
  ```
  Work in `Double` to avoid `Long` overflow when summing.

- [ ] **Step 4: Run the tests and see them pass.** Same command. Expected: PASS (7 tests).

- [ ] **Step 5: Commit.** `git add` both files, then `git commit -m "feat(ds): pure waterfall geometry"`.

---

### Task 2: `WaterfallChart` component

**Files:**
- Create: `designsystem/chart/WaterfallChart.kt`
- Modify: `designsystem/catalog/ComponentCatalog.kt` (`ChartsSection`, next to `SplitBar`)
- Modify: `docs/ui-design-system.md` (§2 `chart/` row, §4 table row, §5 Motion "Lists" bullet: "ranking, split and waterfall bars grow")

**Interfaces:**
- Consumes: `waterfallLayout`, `WaterfallKind` (Task 1).
- Produces:
  ```kotlin
  data class WaterfallStep(
      val label: String,
      val amount: String,
      val value: Long,
      val kind: WaterfallKind,
      val barColor: Color,
      val amountColor: Color,
      val emphasized: Boolean = false,
      val onClick: (() -> Unit)? = null,
  )
  @Composable fun WaterfallChart(steps: List<WaterfallStep>, modifier: Modifier = Modifier)
  ```

- [ ] **Step 1: Implement `WaterfallChart`** as spec §7.1 describes:
  - It wraps itself in `GroupedCard(modifier.fillMaxWidth())`. Rows are separated by
    `FinoraDivider(start = 14.dp, end = 14.dp)`.
  - Each row is a `Row` with `heightIn(min = 48.dp)` and `padding(horizontal = 14.dp, vertical = 10.dp)`.
    It holds the label (`bodyMedium`, `fontWeight = SemiBold` when `emphasized`, `maxLines = 2`,
    `width(96.dp)`), the track (`weight(1f)`, 12dp high, bars as `PillShape` boxes placed by
    span), and the amount (`AmountText(step.amount, style = AmountStyle, color = step.amountColor,
    animate = false)`, `widthIn(min = 72.dp)`, end-aligned).
  - The zero line is a 1dp `outlineVariant` vertical line at `layout.zero`, full row height.
  - Bar growth: one `Animatable(0f → 1f)` keyed on `steps.map { it.value }`, `FinoraMotion.grow()`.
    It's `snapTo(1f)` under `rememberReduceMotion()` or `LocalInspectionMode`. Each bar is drawn
    from `start` to `start + (end - start) * progress`.
  - A row with `onClick` gets `pressScale(interactionSource)` and
    `clickable(role = Role.Button, interactionSource, LocalIndication.current)`. Every row gets
    `semantics(mergeDescendants = true) { contentDescription = "${label}, ${amount}" }`.

- [ ] **Step 2: Add the catalog entry** in `ChartsSection` after `SplitBar`: a `ChartCaption("WaterfallChart")`
  and a 6-step example with the Task 1 `positiveFlow` values. Use the colours from spec §5
  (`surfaceContainerHighest`, `finance.income`, `outline`, `finance.expense`, `outlineVariant`,
  `primary`). Add a second example with the `crossesZero` values.

- [ ] **Step 3: Update `docs/ui-design-system.md`.** Add `WaterfallChart`, `WaterfallGeometry` (pure)
  to the §2 `chart/` cell. Add a §4 row `WaterfallChart` | `chart/WaterfallChart.kt` with the API
  above and the behaviour from spec §7.1 in the doc's style. Add the §5 Motion wording.

- [ ] **Step 4: Verify.** Run `./gradlew :app:testDebugUnitTest --tests "com.yehor.finora.designsystem.DesignSystemBoundaryTest"` and then `./gradlew :app:assembleDebug`. Expected: PASS and BUILD SUCCESSFUL. Open `ComponentCatalog` light/dark previews: both waterfalls render, and the zero line shows only in the second.

- [ ] **Step 5: Commit.** `git commit -m "feat(ds): WaterfallChart with catalog entry"`.

---

### Task 3: `ChipsRow` component

**Files:**
- Create: `designsystem/component/list/ChipsRow.kt`
- Test: `designsystem/component/list/ChipsRowTest.kt` (test tree)
- Modify: `designsystem/catalog/CatalogLists.kt` (`ListsSection`)
- Modify: `docs/ui-design-system.md` (§2 `component/list/` cell, §4 row)

**Interfaces:**
- Produces:
  ```kotlin
  data class RowChip(val label: String, val removeLabel: String, val onRemove: () -> Unit, val color: Color? = null)
  /** How many chips to draw and how many go into the "+N" badge. */
  internal fun chipsOverflow(count: Int, maxChips: Int): Pair<Int, Int>
  /** The row's stateDescription: [emptyText] when there are no chips, else the labels joined with ", ". */
  internal fun chipsStateDescription(emptyText: String, labels: List<String>): String
  @Composable fun ChipsRow(
      icon: ImageVector, title: String, emptyText: String, chips: List<RowChip>, onClick: () -> Unit,
      modifier: Modifier = Modifier, supporting: String? = null, maxChips: Int = 6, enabled: Boolean = true,
  )
  ```
  `enabled = false` ignores row and chip taps without dimming (export locks filters while busy).

- [ ] **Step 1: Write the failing tests** in `ChipsRowTest`:
  - `chipsOverflow(3, 6) == 3 to 0`, `chipsOverflow(9, 6) == 6 to 3`, `chipsOverflow(0, 6) == 0 to 0`,
    `chipsOverflow(7, 6) == 6 to 1`.
  - `chipsStateDescription("Any tag", emptyList()) == "Any tag"`.
  - `chipsStateDescription("Any tag", listOf("work", "trip")) == "work, trip"`.

- [ ] **Step 2: Run and see them fail.** `--tests "com.yehor.finora.designsystem.component.list.ChipsRowTest"`. Expected: unresolved references.

- [ ] **Step 3: Implement the helpers and `ChipsRow`** as spec §7.2 describes:
  - Start with `RoundIcon(icon, tint = onSurfaceVariant, size = 36.dp, container = surfaceContainerHighest)`.
  - Then a column with the title (`bodyLarge`, `SemiBold`, the same look as the `ListRow` title)
    and under it either `emptyText` (`bodyMedium`, `onSurfaceVariant`) or a `FlowRow` (6dp gaps)
    of `RemovableChip(label, onRemove, removeLabel, color = chip.color)` for the visible chips plus
    `FinoraBadge("+$overflow")`. `supporting` comes last (`bodySmall`, `onSurfaceVariant`).
  - Trailing `Icon(AppIcons.Next, null, tint = onSurfaceVariant)`, top-aligned.
  - Row padding 14dp horizontal and 12dp vertical, `heightIn(min = 56.dp)`, `pressScale` +
    `clickable(role = Role.Button)` calling `onClick`. Add `semantics { stateDescription = … }`.
    Don't merge descendants, so the chips' remove actions stay reachable.

- [ ] **Step 4: Run the tests and see them pass.** Same command. Expected: PASS.

- [ ] **Step 5: Add the catalog entries** in `ListsSection`: a `GroupedCard` with three `ChipsRow`s.
  One is empty ("Tags" / "Any tag"), one has 2 neutral chips ("Accounts": Monobank, Cash), and one
  has 8 tinted chips with `maxChips = 6` and `supporting = "Must have all"`. Put
  `FinoraDivider(start = 62.dp, end = 14.dp)` between them.

- [ ] **Step 6: Update the doc.** Add `ChipsRow` to the §2 `component/list/` cell and a §4 row with
  the API and the behaviour from spec §7.2.

- [ ] **Step 7: Verify.** Run the boundary test, then `assembleDebug`, then check both catalog
  previews. Expected: green and built. The +2 badge shows in the third row.

- [ ] **Step 8: Commit.** `git commit -m "feat(ds): ChipsRow with removable chips"`.

---

### Task 4: Account waterfall logic (pure)

**Files:**
- Create: `ui/analytics/AccountWaterfall.kt`
- Test: `ui/analytics/AccountWaterfallTest.kt` (test tree)

**Interfaces:**
- Consumes: `AccountFigures` (`domain/analytics/Buckets.kt`), `OperationType`, `WaterfallKind` (Task 1).
- Produces:
  ```kotlin
  enum class AccountFlow { START, INITIAL, INCOME, TRANSFERS_IN, EXPENSES, TRANSFERS_OUT, END }
  data class AccountStep(val flow: AccountFlow, val kind: WaterfallKind, val money: Money, val types: Set<OperationType>)
  /** Steps in spec §5 order; INITIAL only when initialBalanceInPeriod != 0. DELTA money is signed (expense/out negative). */
  fun accountSteps(figures: AccountFigures): List<AccountStep>

  sealed interface HeroLabel { data object Now : HeroLabel; data class On(val date: LocalDate) : HeroLabel }
  fun heroLabel(period: ResolvedPeriod, today: LocalDate): HeroLabel   // Now when today in fromDate..toDateInclusive
  /** "d MMM", plus " yyyy" when date.year != today.year. */
  fun stepDateLabel(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String
  ```
  `types`: START, INITIAL and END → `emptySet()` (the account + period list), INCOME →
  `{INCOME}`, EXPENSES → `{EXPENSE}`, both transfers → `{TRANSFER}`.

- [ ] **Step 1: Write the failing tests** in `AccountWaterfallTest` (UAH, `Locale.ENGLISH`):
  - `stepsInOrder`: figures start 21870_00, income 18400_00, expense 14959_45, in 2000_00, out
    3000_00, initial 0, end 24310_55. Flows are `[START, INCOME, TRANSFERS_IN, EXPENSES,
    TRANSFERS_OUT, END]`. EXPENSES money is −14959_45 and TRANSFERS_OUT is −3000_00.
  - `initialOnlyWhenNonZero`: with initial 5000_00, `INITIAL` is at index 1 with +5000_00.
  - `zeroFlowsStillListed`: income 0, in 0 → INCOME and TRANSFERS_IN are present with 0.
  - `negativeStart`: start −500_00 → START money −500_00, kind TOTAL.
  - `typesPerStep`: INCOME → `{INCOME}`, EXPENSES → `{EXPENSE}`, both transfers →
    `{TRANSFER}`, START/INITIAL/END → empty.
  - `heroLabelNowWhenPeriodContainsToday`: Nov 2026 period, today 2026-11-27 → `Now`.
  - `heroLabelPastYear`: Oct 2025 period, today 2026-11-27 → `On(2025-10-31)`, and
    `stepDateLabel(2025-10-31, today) == "31 Oct 2025"`.
  - `stepDateLabelCurrentYear`: `stepDateLabel(2026-11-01, 2026-11-27) == "1 Nov"`.

- [ ] **Step 2: Run and see them fail.** `--tests "com.yehor.finora.ui.analytics.AccountWaterfallTest"`.

- [ ] **Step 3: Implement** the three functions with the signatures above. Use `-money` (Money's `unaryMinus`) for expense and transfers out.

- [ ] **Step 4: Run and see them pass.**

- [ ] **Step 5: Commit.** `git commit -m "feat(stats): account waterfall steps and hero label"`.

---

### Task 5: Account statistics screen (B1)

**Files:**
- Modify: `ui/analytics/AccountAnalyticsScreen.kt` (rewrite `AccountAnalyticsContent`; delete `BalanceSeriesSection`, `FigureRow`)
- Modify: `designsystem/chart/Charts.kt` (delete `BalanceLine`), `designsystem/catalog/ComponentCatalog.kt` (drop its entry), `docs/ui-design-system.md` (drop `BalanceLine` from §2 and §4)
- Modify: `res/values/strings.xml`, `res/values-ru/strings.xml`
- Modify: the screen's preview file if it has one (`grep -rn "AccountAnalyticsContent" app/src`). Otherwise add light/dark `@Preview`s at the bottom of the screen file.

**Interfaces:**
- Consumes: `WaterfallChart`, `WaterfallStep` (Task 2); `accountSteps`, `heroLabel`, `stepDateLabel`, `AccountFlow` (Task 4); existing `PeriodSelector`, `TintedBadge`, `FinoraBadge`, `AmountText`, `WaveChart`, `TransactionRow`, `signedMoney` (`ui/analytics/StatisticsScreen.kt`), `BalanceText`, `formatDate` (`ui/accounts`).

Strings to add (en / ru):

| key | en | ru |
|---|---|---|
| `stats_account_balance_now` | Balance now | Баланс сейчас |
| `stats_account_balance_on` | Balance on %1$s | Баланс на %1$s |
| `stats_account_how_changed` | How it changed | Как менялся |
| `stats_account_balance_section` | Balance | Баланс |
| `stats_account_opened` | %1$s · opened %2$s with %3$s | %1$s · открыт %2$s с %3$s |
| `stats_account_no_initial` | %1$s · no initial balance | %1$s · без начального баланса |
| `stats_account_chart_summary` | Balance from %1$s to %2$s | Баланс от %1$s до %2$s |

Remove keys that lose all callers (check each with grep): `stats_account_title`,
`stats_account_current_balance`, `stats_account_balance_start`, `stats_account_balance_end`,
`stats_account_balance_over_time`, `stats_account_net`, `account_detail_no_initial_balance` (only
if unused elsewhere).

- [ ] **Step 1: Add the strings** to both files.

- [ ] **Step 2: Rewrite `AccountAnalyticsContent`** in spec §5 order:
  - `TopBar(account.name, onBack)`, then the archived `StatusBanner` and
    `PeriodSelector(arrows = true, …)` (unchanged calls).
  - **Hero:**
    - The label comes from `heroLabel(env.period, env.today)` (`Now` →
      `stats_account_balance_now`, `On(d)` → `stats_account_balance_on` with `stepDateLabel(d, today)`).
    - A `Row` holds `AmountText(figures.balanceAtEnd.format(), style = <the Statistics hero style:
      reuse HomeHeader's HeroStyle by making it internal, or the same TextStyle>, color = negative when < 0
      else onSurface)` and the badge: `TintedBadge(signedMoney(net), finance.income or finance.negative)`,
      or `FinoraBadge("±0")` when net is zero, or nothing when `netChange == null`.
    - The hero `Row` is clickable with `Role.Button` → `onShowAll(loaded.filter)`.
    - When `figures == null`: the label is `stats_account_balance_now` with
      `BalanceText(detail.balance, large = true)` and no badge.
    - Subtitle: `stats_account_opened(currency.code, formatDate(opening.occurredAt),
      opening.money.format())` or `stats_account_no_initial(currency.code)`.
  - `SectionHeader(stats_account_how_changed)`, then
    `WaterfallChart(accountSteps(figures).map { … })`. Labels: START → `stepDateLabel(period.fromDate)`,
    END → `stepDateLabel(period.toDateInclusive)` with `emphasized = true`, INITIAL →
    `stats_account_initial_balance`, INCOME → `stats_account_income`, TRANSFERS_IN →
    `stats_account_transfers_in`, EXPENSES → `stats_account_expense`, TRANSFERS_OUT →
    `stats_account_transfers_out`. The amount is `signedMoney(money)` for DELTA and `money.format()`
    for TOTAL. Colours come from the spec §5 table. `onClick = { onShowAll(loaded.filter.copy(types
    = step.types)) }`. When `figures == null`, use `EmptyCard(valuation_unavailable)`.
  - If `loaded.series` isn't empty: `SectionHeader(stats_account_balance_section)` and
    `WaveChart(values = series.map { it.balance.amountMinor }, modifier = Modifier.fillMaxWidth().height(72.dp)
    .semantics { contentDescription = stats_account_chart_summary(first, last) }, label = { i -> "${pointLabel(…)} ${series[i].balance.format()}" }, live = false)`.
    Keep `pointLabel`.
  - The "Recent" section is unchanged.

- [ ] **Step 3: Delete `BalanceLine`.** Remove it from `Charts.kt`, from the catalog and from the doc,
  plus any imports. `grep -rn "BalanceLine" app/src docs` must return nothing.

- [ ] **Step 4: Add the previews** (light and dark): a normal account, an archived account with a
  negative start (−500 → +300), and `figures = null`. Build `AccountAnalyticsUiState.Loaded`
  directly. If the content needs the ViewModel only for callbacks, change
  `AccountAnalyticsContent` to take `onSelectPeriod`, `onCustomPeriod` and `onShiftPeriod` lambdas
  instead of `vm`.

- [ ] **Step 5: Verify.** Run `./gradlew :app:testDebugUnitTest`, then `./gradlew :app:assembleDebug`.
  Expected: all tests pass, and the build succeeds with no lint errors about missing translations.
  Check the previews against mockup B1.

- [ ] **Step 6: Commit.** `git commit -m "feat(stats): account screen shows how the balance changed"`.

---

### Task 6: Export filter logic (pure)

**Files:**
- Create: `ui/data/CsvExportFilters.kt`
- Test: `ui/data/CsvExportFiltersTest.kt` (test tree)

**Interfaces:**
- Consumes: `TransactionFilter`, `OperationType`.
- Produces:
  ```kotlin
  /** The three export types, in pill order. */
  val ExportTypes: List<OperationType> = listOf(OperationType.EXPENSE, OperationType.INCOME, OperationType.TRANSFER)
  fun isTypeOn(types: Set<OperationType>, type: OperationType): Boolean   // empty = all on
  /** Spec §6.3: off from "all" → the other two; turning the third on → empty; the last one on stays on. */
  fun toggleType(types: Set<OperationType>, type: OperationType): Set<OperationType>
  fun TransactionFilter.removeAccount(id: Long): TransactionFilter   // last one → emptySet(), never NO_ACCOUNT
  fun TransactionFilter.removeCategory(id: Long): TransactionFilter  // also drops it from exactCategoryIds
  fun TransactionFilter.removeUncategorized(): TransactionFilter
  fun TransactionFilter.removeTag(id: Long): TransactionFilter       // last one → tagMode back to ANY
  fun TransactionFilter.clearPeriod(): TransactionFilter
  data class ExportSummary(val count: Int, val firstAt: Long?, val lastAt: Long?, val currencies: List<String>) {
      companion object { val EMPTY = ExportSummary(0, null, null, emptyList()) }
  }
  ```

- [ ] **Step 1: Write the failing tests** in `CsvExportFiltersTest`:
  - `toggleFromAllTurnsOneOff`: `toggleType(empty, INCOME) == {EXPENSE, TRANSFER}`.
  - `toggleThirdOnMeansAll`: `toggleType({EXPENSE, TRANSFER}, INCOME) == emptySet()`.
  - `lastTypeStaysOn`: `toggleType({EXPENSE}, EXPENSE) == {EXPENSE}`.
  - `toggleOffOneOfTwo`: `toggleType({EXPENSE, INCOME}, INCOME) == {EXPENSE}`.
  - `isTypeOnEmptyMeansAll`: `isTypeOn(empty, TRANSFER)` is true.
  - `removeLastAccountMeansAll`: `TransactionFilter(accountIds = {5}).removeAccount(5).accountIds == emptySet()`.
  - `removeOneAccountKeepsOthers`: `{5, 6}` minus 5 gives `{6}`.
  - `removeCategoryDropsExact`: categoryIds `{1, 2}` and exact `{2}`, removing 2 gives
    categoryIds `{1}` and exact empty.
  - `removeLastTagResetsMode`: tagIds `{3}`, mode ALL → tagIds empty, mode ANY.
  - `clearPeriodNullsBoth`.

- [ ] **Step 2: Run and see them fail.** `--tests "com.yehor.finora.ui.data.CsvExportFiltersTest"`.

- [ ] **Step 3: Implement** everything with the signatures above.

- [ ] **Step 4: Run and see them pass.**

- [ ] **Step 5: Commit.** `git commit -m "feat(export): pure filter edits for the export rows"`.

---

### Task 7: Export summary query

**Files:**
- Modify: `data/db/TransactionQuery.kt` (add two builders)
- Modify: `data/db/Daos.kt` (`OperationDao`: two raw queries)
- Modify: `data/repo/TransactionRepository.kt` (add `exportSummary`)
- Test: `data/db/TransactionQueryTest.kt` (JVM), `TransactionRepositoryTest.kt` (androidTest)

**Interfaces:**
- Consumes: `ExportSummary` (Task 6), `TransactionQuery.buildWhereClauses`.
- Produces:
  ```kotlin
  // TransactionQuery
  fun buildExportSpan(filter: TransactionFilter, categoryClosure: Set<Long>): SimpleSQLiteQuery
  //   SELECT COUNT(*) AS count, MIN(o.occurred_at) AS firstAt, MAX(o.occurred_at) AS lastAt FROM operation o [WHERE …]
  fun buildExportCurrencies(filter: TransactionFilter, categoryClosure: Set<Long>): SimpleSQLiteQuery
  //   SELECT DISTINCT le.currency_code FROM ledger_entry le WHERE le.operation_id IN (SELECT o.id FROM operation o [WHERE …]) ORDER BY le.currency_code
  // OperationDao
  data class ExportSpanRow(val count: Int, val firstAt: Long?, val lastAt: Long?)
  @RawQuery suspend fun exportSpan(query: SupportSQLiteQuery): ExportSpanRow
  @RawQuery suspend fun exportCurrencies(query: SupportSQLiteQuery): List<String>
  // TransactionRepository
  suspend fun exportSummary(filter: TransactionFilter): ExportSummary   // same closure as count(); count 0 → ExportSummary.EMPTY
  ```
  Each builder makes its own `args` list (both call `buildWhereClauses(filter, closure, filter.amount?.currency?.code, args)`, as `buildCount` does).

- [ ] **Step 1: Write the failing JVM tests** in `TransactionQueryTest`:
  - `exportSpanSelectsCountAndBounds`: the SQL contains `COUNT(*)`, `MIN(o.occurred_at)`,
    `MAX(o.occurred_at)` and `o.type != 'OPENING_BALANCE'`.
  - `exportCurrenciesUsesSameFilter`: for `TransactionFilter(types = {EXPENSE})` the SQL contains
    `SELECT DISTINCT le.currency_code`, `o.type IN (?)`, and `argAt(0) == "EXPENSE"`.

- [ ] **Step 2: Run and see them fail.** `--tests "com.yehor.finora.data.db.TransactionQueryTest"`.

- [ ] **Step 3: Implement** the builders, the DAO methods and `exportSummary`.

- [ ] **Step 4: Run the JVM tests and see them pass.**

- [ ] **Step 5: Write the instrumented tests** in `TransactionRepositoryTest`:
  - `exportSummaryCountsSpanAndCurrencies`: two expenses on a UAH account on 2026-01-03 and
    2026-11-26. Expect count 2, `firstAt`/`lastAt` equal to those times, and currencies `["UAH"]`.
  - `exportSummaryTransferListsBothCurrencies`: a transfer UAH → USD with
    `TransactionFilter(types = {TRANSFER})`. Expect currencies `["UAH", "USD"]`.
  - `exportSummaryNoAccount`: `TransactionFilter(accountIds = TransactionFilter.NO_ACCOUNT)` gives
    `ExportSummary.EMPTY`.

- [ ] **Step 6: Run them** if a device or emulator is connected:
  `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.yehor.finora.TransactionRepositoryTest`.
  Expected: PASS. Without a device, say so in the task report. Don't skip writing the tests.

- [ ] **Step 7: Commit.** `git commit -m "feat(export): summary query with date span and currencies"`.

---

### Task 8: Export ViewModel

**Files:**
- Modify: `ui/data/CsvExportViewModel.kt`
- Test: `ui/data/CsvExportViewModelTest.kt` (test tree, MockK + `kotlinx-coroutines-test`; follow the setup of an existing VM test such as `ui/analytics/StatisticsResetTest.kt`)

**Interfaces:**
- Consumes: `exportSummary` (Task 7), `ExportSummary` (Task 6), `TagRepository.observeAllWithUsage()`.
- Produces: `CsvExportUiState` with `matchingCount` replaced by `summary: ExportSummary = ExportSummary.EMPTY`,
  plus `tagUsage: Map<Long, Int> = emptyMap()`. `tags` is fed from `observeAllWithUsage()` (`it.tag`).
  `onFilterChange` is ignored while `isBusy`.

- [ ] **Step 1: Write the failing tests:**
  - `summaryFollowsFilter`: stub `exportSummary(any())` to return `ExportSummary(412, 1L, 2L,
    listOf("UAH"))`, call `onFilterChange(TransactionFilter(types = {EXPENSE}))`, and expect
    `state.value.summary.count == 412`.
  - `summaryFailureIsEmpty`: `exportSummary` throws, so the summary is `ExportSummary.EMPTY`.
  - `filterChangeIgnoredWhileBusy`: make `backupRepository.exportCsv` suspend on a
    `CompletableDeferred`, start `exportCsv`, call `onFilterChange(X)`, and expect the filter to
    stay unchanged.

- [ ] **Step 2: Run and see them fail.** `--tests "com.yehor.finora.ui.data.CsvExportViewModelTest"`.

- [ ] **Step 3: Implement** the state changes above. `recalculateCount` becomes `recalculateSummary` and calls `exportSummary` (keep the try/catch).

- [ ] **Step 4: Run and see them pass.**

- [ ] **Step 5: Commit.** `git commit -m "feat(export): view model exposes the file summary"`.

---

### Task 9: Export screen (A2)

**Files:**
- Modify: `ui/data/CsvExportScreen.kt` (rewrite `CsvExportContent` and its previews)
- Modify: `res/values/strings.xml`, `res/values-ru/strings.xml`

**Interfaces:**
- Consumes: `ChipsRow`, `RowChip` (Task 3); `ExportTypes`, `isTypeOn`, `toggleType`, the remove helpers, `ExportSummary` (Task 6); state from Task 8; existing `DateFilterSheet`, `AccountsSheet` + `AccountSelection`, `CategoryFilterSheet`, `TagFilterSheet`, `dateLabel`, `TagChip` colours (`ui/common/TagComponents.kt`, so read how it colours a tag and pass the same colour into `RowChip.color`).

Strings to add (en / ru):

| key | en | ru |
|---|---|---|
| `csv_export_type` | Type | Тип |
| `csv_export_type_locked` | At least one type | Нужен хотя бы один тип |
| `csv_export_all_time` | All time | Всё время |
| `csv_export_all_categories` | All categories | Все категории |
| `csv_export_any_tag` | Any tag | Любой тег |
| `csv_export_tags_all` | Must have all | Нужны все |
| `csv_export_in_file` | In the file | В файле |
| `csv_export_no_initial` | without initial balances | без начальных балансов |
| `csv_export_remove` | Remove %1$s | Убрать %1$s |
| plural `csv_export_rows` | %d transaction / %d transactions | one: %d операция · few: %d операции · many/other: %d операций |
| plural `csv_export_button_count` | Export %d transaction / Export %d transactions | one: Экспортировать %d операцию · few: Экспортировать %d операции · many/other: Экспортировать %d операций |
| plural `csv_export_saved` | Saved %1$d transaction · %2$s / Saved %1$d transactions · %2$s | one: Сохранена %1$d операция · %2$s · few: Сохранены %1$d операции · %2$s · many/other: Сохранено %1$d операций · %2$s |

Reuse: `filter_clear_all` ("Clear all") for the header action, `filter_all_accounts_selected`,
`filter_no_accounts_selected`, `filter_type_expenses`/`_income`/`_transfers`,
`filter_categories`, `filter_tags`, `filter_period`, `filter_accounts`, `picker_uncategorized`,
`filter_category_direct_only`, `csv_export_count_zero`, `csv_export_exporting`,
`csv_export_button`, `csv_export_failed`. Remove what loses all callers:
`csv_export_filter_section`, `csv_export_count_preview`, `csv_export_initial_balance_notice`,
`csv_export_success` (check each with grep).

- [ ] **Step 1: Add the strings** to both files.

- [ ] **Step 2: Rewrite `CsvExportContent`** in spec §6 order:
  - `Scaffold(topBar = TopBar(csv_export_title, onBack), bottomBar = {…})`. The bottom bar is a
    `PrimaryButton` with `Modifier.padding(horizontal = FinoraSpacing.screen).padding(top = 8.dp,
    bottom = 12.dp + shellBottomPadding)`. Its label: busy → `csv_export_exporting`; count 0 →
    `csv_export_button`; otherwise `csv_export_button_count`. It's enabled when not busy and
    count > 0.
  - The scrolling column keeps the screen margins and has `bottom = 24.dp`.
  - `SectionHeader(csv_export_type, actionLabel = filter_clear_all when filter.isActive, onAction =
    { onFilterChange(TransactionFilter()) })`.
  - A `FlowRow` (8dp gaps) of three `FilterPill`s over `ExportTypes`: `active = isTypeOn`,
    `leadingIcon = AppIcons.Check when active`, `onClick = { if (!busy) onFilterChange(filter.copy(
    types = toggleType(filter.types, type))) }`. The only active pill gets
    `Modifier.semantics { stateDescription = csv_export_type_locked }`.
  - `GroupedCard` with four `ChipsRow`s and `FinoraDivider(start = 62.dp, end = 14.dp)` between
    them, per the spec §6.4 table, all with `enabled = !busy`:
    - **Period:** chips = `dateLabel(filter)` → one chip, `clearPeriod()`.
    - **Accounts:** `accountIds == NO_ACCOUNT` → `emptyText = filter_no_accounts_selected`, no
      chips. Otherwise chips = names → `removeAccount(id)`.
    - **Categories:** names (with `filter_category_direct_only` when exact) → `removeCategory(id)`,
      plus `picker_uncategorized` → `removeUncategorized()`.
    - **Tags:** chips coloured like `TagChip` → `removeTag(id)`;
      `supporting = csv_export_tags_all when tagMode == ALL && tagIds.isNotEmpty()`.

    Every `removeLabel` is `csv_export_remove(name)`.
  - `SectionHeader(csv_export_in_file)` + `GroupedCard { ListRow(icon = RoundIcon(AppIcons.Export,
    onSurfaceVariant, size = 36.dp, container = surfaceContainerHighest), title = count > 0 ?
    csv_export_rows : csv_export_count_zero, subtitle = count > 0 ? "<span> · <currencies> · <csv_export_no_initial>" :
    null, trailing = {}) }`. The span is formatted "d MMM – d MMM yyyy" (one date when
    `firstAt == lastAt`), and the currencies are joined with ", ". Put the subtitle builder in
    `CsvExportFilters.kt` as `summarySubtitle(summary, zone, locale, noInitial: String): String?`.
    Test it in `CsvExportFiltersTest`:
    - `summaryTextZero`: count 0 → null.
    - `summaryTextSpan`: 3 Jan – 26 Nov 2026, UAH and USD → `"3 Jan – 26 Nov 2026 · UAH, USD · without initial balances"`.
  - Result: `exportResult` → `StatusBanner(csv_export_saved(count, fileName), icon =
    AppIcons.Success)`. `errorMessage` → `StatusBanner(csv_export_failed(msg), tone =
    BannerTone.Error, icon = AppIcons.Error)`.
  - Sheets (one `rememberSaveable` flag each, opened by the row `onClick` unless busy), wired
    exactly as `TransactionsScreen` / `TransactionsFilters.FilterBar` do: `DateFilterSheet`,
    `AccountsSheet` (via `AccountSelection.fromFilterIds` / `toFilterIds` over `accounts.map { it.id }`),
    `CategoryFilterSheet`, `TagFilterSheet(usage = state.tagUsage)`. Delete the
    `TransactionFilterSheet` use and its imports.

- [ ] **Step 3: Previews** (light and dark): no filter (all rows show their empty text), full filter
  (Expenses + Income, 2026, two accounts, two categories, a tag with ALL), 0 matches, busy,
  success, error.

- [ ] **Step 4: Verify.** Run `./gradlew :app:testDebugUnitTest`, then `./gradlew :app:assembleDebug`.
  Expected: all tests pass and the build succeeds. Compare the previews with mockup A2.

- [ ] **Step 5: Commit.** `git commit -m "feat(export): labelled filter rows with chips and file summary"`.

---

### Task 10: Final check

- [ ] **Step 1:** Run `./gradlew :app:testDebugUnitTest :app:lintDebug`. Expected: tests pass, and
  lint reports no new errors (in particular no `MissingTranslation` or `UnusedResources` for the new
  or removed keys).
- [ ] **Step 2:** Check that `grep -rn "BalanceLine\|matchingCount\|TransactionFilterSheet" app/src/main/java/com/yehor/finora/ui/data app/src/main/java/com/yehor/finora/ui/analytics/AccountAnalyticsScreen.kt docs/ui-design-system.md`
  returns nothing.
- [ ] **Step 3:** On a device, if one is available: open an account from Statistics → Accounts, change the period
  to a past month (the hero reads "Balance on …"), tap Income (Transactions opens filtered). Open
  Export, remove the last account chip (the row reads "All accounts" and the count rises), and export
  (the banner shows the file name). Report anything you didn't check.
