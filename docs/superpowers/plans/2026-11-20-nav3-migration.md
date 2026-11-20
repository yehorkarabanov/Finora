# Navigation 3 Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox
> (`- [ ]`) syntax for tracking.

**Goal:** Replace Navigation 2 with Navigation 3 so every tab keeps its own history and ViewModels,
with re-tap reset and an undo snackbar.

**Architecture:** Type-safe `@Serializable` keys first on Nav 2 (safe intermediate step), then
`FinoraNavigator` (pure JVM class owning four `NavBackStack`s) feeding one `NavDisplay`. Screens
keep taking callbacks and know nothing about keys; only `entries/*` knows keys. Per-screen
statistics period via `PeriodHolder` replaces the `PeriodSelection` singleton.

**Tech Stack:** Kotlin 2.4.21, Compose BOM 2026.11.01, navigation3 1.2.2, lifecycle 2.11.1, Hilt
2.60.1 + `hilt-lifecycle-viewmodel-compose` 1.4.0 (assisted injection), kotlinx.serialization
1.13.0, Turbine, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-20-nav3-migration-design.md` (section numbers below refer
to it). Related: `docs/performance/tab-state.md` (9-row behaviour table),
`docs/superpowers/specs/2026-11-20-transaction-view-mode-design.md` (comes after; do not implement
here).

## Global Constraints

- Package root `com.yehor.finora`; navigation code in
  `app/src/main/java/com/yehor/finora/ui/navigation/`, tests mirrored in `app/src/test/java/...`.
- Nav 3 `1.2.2` (not alpha 1.3); `compileSdk` stays 37; no separate Gradle module (5.1).
- Bottom bar, `FinoraNavBar`, `BottomFade`, FAB, `ShellContentBottomPaddingDp`,
  `shellSnackbarBottom` visually unchanged (5.8). Cross-fade
  `fadeIn(tween(700)) togetherWith fadeOut(tween(700))` for forward, pop and predictive pop,
  verified against `NavHost` 2.10.2 source before Nav 2 removal (5.5).
- `showsBottomBar = false` for exactly 7 forms: `TransactionNew`, `AccountNew`, `AccountEdit`,
  `CategoryNew`, `CategoryEdit`, `RecurringNew`, `RecurringEdit`. `TransactionEdit` keeps the bar
  (5.2).
- Filter in keys is a `FilterCodec` string, never `TransactionFilter`; `domain` gets no
  serialization annotations (5.2).
- Presets (`TransactionsPreset`, `StatisticsPreset`) and "More" screens are sub-screens of the
  **current** tab; no tab switch (decisions 5, 6, 11).
- Screens never import `androidx.navigation*`; they take callbacks. Previews and screen tests stay
  untouched.
- Re-tap event channel is `Channel.CONFLATED`, never an unbuffered `SharedFlow` (6).
- Every task ends green on `./gradlew testDebugUnitTest lint` and with a commit. Instrumented tests:
  `./gradlew connectedDebugAndroidTest`.
- UI copy in Russian per existing `strings.xml` locales; new strings `tab_reset_filters`; reuse
  `action_undo` if present (7).
- Before any UI work read `docs/ui-design-system.md`.

## Review Focus

Not covered by the spec's own tests; each line gets a test or manual check in the named task.

1. **Process death on a sub-screen of a non-start tab:** history and highlighted tab must return
   (Task 7 manual, Task 4 serialization test of the saver).
2. **Write on Home while Transactions tab is hidden:** returning must show the new entry, not stale
   rows (Task 7 manual; without Stage 4 cache the re-subscribe re-queries, so verify).
3. **Backup restore restarts the process:** shared flows die with it; verify snackbar result still
   shows (Task 7 manual).
4. **Preset opened while Transactions tab has saved filters:** preset shows its own filter, tab
   keeps the old one (Task 4 `FinoraNavigatorTest`, Task 7 manual).
5. **Re-tap on a tab whose root is not yet composed (history popped, root re-entering):** event must
   be delivered once, not lost or doubled (Task 4 test; Task 8 test).

---

### Task 1: Update library versions (Step 0)

**Files:**

- Modify: `gradle/libs.versions.toml`

**Interfaces:**

- Produces: catalog aliases untouched; only version values change.

- [ ] **Step 1: Bump versions** in `gradle/libs.versions.toml`: `composeBom` 2026.11.01, `lifecycle`
  2.11.1, `ksp` 2.3.14, `serialization` 1.13.0. Do **not** touch `paging` yet.
- [ ] **Step 2: Verify** `./gradlew testDebugUnitTest lint assembleRelease` all pass; launch debug
  build, scroll Transactions list.
- [ ] **Step 3: Commit** `chore(deps): bump compose bom, lifecycle, ksp, serialization`
- [ ] **Step 4: Bump `paging` to 3.5.3** in its own change. Read Paging 3.4/3.5 release notes first
  and list any behavioural note in the commit body.
- [ ] **Step 5: Verify** same commands, plus manual: Transactions list loads, scrolls, pages
  further, filter change re-queries.
- [ ] **Step 6: Commit** `chore(deps): bump paging to 3.5.3` (revertable independently).

---

### Task 2: Type-safe keys on Nav 2 (Step 1)

**Files:**

- Create: `ui/navigation/FinoraRoute.kt`, `ui/navigation/PresetRoutes.kt` (factories, optional
  split)
- Modify: `FinoraNavHost.kt` (`composable<K>` + `toRoute<K>()`), `Destinations.kt` (`Tab.root`),
  `MoreSheet.kt`, `gradle/libs.versions.toml` (+ `hilt-lifecycle-viewmodel-compose` 1.4.0, remove
  `hilt-navigation-compose`), all 11 ViewModels listed in spec 4, `EditorMode.kt` (`fromArg` removal
  if unused), every `hiltViewModel` import.
- Delete: `Routes`, `navArgument` usage, dead `types` argument, `ROUTES_WITHOUT_BOTTOM_BAR`,
  `RoutesTest.kt`, `TabSelectionTest.kt` (their meaning moves to Task 4).
- Test: `ui/navigation/FinoraRouteTest.kt`

**Interfaces:**

- Produces (spec 5.2, exact names):
  `sealed interface FinoraRoute : NavKey { val showsBottomBar: Boolean get() = true }`; `TabRoot`
  with `DashboardRoute`, `TransactionsRoute`, `AccountsRoute`, `StatisticsRoute`;
  `TransactionsPreset(filter: String)`,
  `StatisticsPreset(tab: StatsTab, tagId: Long? = null, period: String? = null)`,
  `TransactionNew(kind: EditorMode = EXPENSE, duplicateOf: Long? = null, sourceAccountId: Long? = null)`,
  `TransactionEdit(id: Long, kind: EditorMode? = null)`, `AccountNew`, `AccountDetail(id)`,
  `AccountEdit(id)`, `AccountAnalytics(accountId, period: String? = null)`, `Categories`,
  `CategoryNew(type: CategoryType, parentId: Long? = null, returnResult: Boolean = false)`,
  `CategoryEdit(id)`, `Tags`, `Recurring`, `RecurringNew`, `RecurringDetail(id)`,
  `RecurringEdit(id)`, `Settings`, `Data`, `DataCsv(filter: String)`.
- Produces: `TransactionsPreset.of(filter: TransactionFilter)`,
  `TransactionsPreset.forAccount(id: Long)`, `.forTag(id: Long)`, `.forCategory(id: Long)` built on
  existing `FilterScope.preset(...)`.
- Produces: `data class EditorArgs(mode, operationId, duplicateOf, sourceAccountId)` with
  `fun TransactionNew.toEditorArgs()` and `fun TransactionEdit.toEditorArgs()`; `Tab` enum gains
  `val root: TabRoot`.
- Produces: `@Composable inline fun <reified VM : ViewModel, reified F> keyedViewModel(...)`-style
  single wrapper over `hiltViewModel<VM, VM.Factory> { it.create(key) }` (5.6).
- ViewModel factories take the key (or `EditorArgs` for the two transaction-form VMs;
  `initialFilter: TransactionFilter` for `TransactionsViewModel`; `StatisticsViewModel` takes
  `@Assisted route` **and** `SavedStateHandle`).

- [ ] **Step 1: Write failing `FinoraRouteTest`.**
    - `every key round-trips through Json`: one instance of each of the 21 key types,
      `Json.decodeFromString(PolymorphicSerializer(FinoraRoute::class), encoded) == original`
      (register via `SerializersModule` as Nav 3 does).
    - `showsBottomBar false exactly for the seven forms`: assert the set of keys with `false` equals
      the list in Global Constraints; `TransactionEdit(1).showsBottomBar` is `true`.
    - `preset factories equal FilterScope.preset`: `TransactionsPreset.forAccount(5).filter` decodes
      via `FilterCodec` to the same filter `FilterScope.preset` yields today for account 5; same for
      tag and category.
    - `TransactionNew and TransactionEdit map to EditorArgs`:
      `TransactionNew(INCOME, duplicateOf = 3, sourceAccountId = 7).toEditorArgs()` carries all four
      fields; `TransactionEdit(9, TRANSFER)` gives `operationId = 9`, mode TRANSFER.
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests "*FinoraRouteTest"`; expect compile
  failure (keys undefined).
- [ ] **Step 3: Implement keys and factories** in the files above.
- [ ] **Step 4: Switch dependency** to `hilt-lifecycle-viewmodel-compose`; replace all
  `hiltViewModel` imports with `androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel`.
- [ ] **Step 5: Convert ViewModels to assisted injection** one at a time (order free). Replace
  `savedState.get<...>("key")` with `route.field`. `StatisticsViewModel` and `DashboardViewModel`
  keep `SavedStateHandle` for UI state (5.6). Delete `EditorMode.fromArg` if no caller remains and
  update `EditorModeTest`.
- [ ] **Step 6: Convert `FinoraNavHost` to `composable<K>`**; `tabFor` highlight uses `hasRoute` on
  key types; `showBottomBar` reads `showsBottomBar` from the back-stack entry's route; delete
  `Routes`, `navArgument`, `types`.
- [ ] **Step 7: Verify** `./gradlew testDebugUnitTest lint` green. Manual: open each of the 21
  screens with each argument variant from spec 10.1 (kind expense/income/transfer, sourceAccountId,
  parentId, duplicate, CSV with and without filter).
- [ ] **Step 8: Commit** `refactor(nav): type-safe route keys and assisted ViewModels on Nav 2`

---

### Task 3: Navigator core and ResultEventBus (pure logic, no UI wiring)

**Files:**

- Create: `ui/navigation/FinoraNavigator.kt`, `ui/navigation/TabReselect.kt` (contract + channel
  only), `ui/navigation/NavigationState.kt`
- Modify: `gradle/libs.versions.toml` (+ `navigation3-runtime`, `navigation3-ui` 1.2.2,
  `lifecycle-viewmodel-navigation3`), `app/build.gradle.kts`
- Test: `ui/navigation/FinoraNavigatorTest.kt`

**Interfaces:**

- Consumes: `FinoraRoute`, `TabRoot`, `Tab` (Task 2).
- Produces:
    -
    `class FinoraNavigator(stacks: Map<Tab, NavBackStack<FinoraRoute>>, initialTab: Tab = Tab.HOME)`
    with `var currentTab: Tab` (observable), `val currentRoute: FinoraRoute`,
    `fun navigate(route: FinoraRoute)`, `fun replaceTop(route: FinoraRoute)`, `fun goBack()`,
    `fun selectTab(tab: Tab)`, `fun reselect(tab: Tab)`,
    `fun visibleEntries(): List<Pair<Tab, List<FinoraRoute>>>` (Home stack + current tab stack when
    current is not Home), `fun reselectEvents(tab: Tab): ReceiveChannel<Unit>` (`Channel.CONFLATED`
    per tab).
    -
    `interface ResettableTab { fun resetToDefault(): TabSnapshot?; fun restore(snapshot: TabSnapshot) }`,
    `sealed interface TabSnapshot` marker.
    - `@Composable fun rememberNavigationState(): NavigationState` holding the four `NavBackStack`
      via `rememberNavBackStack` and `currentTab` via `rememberSaveable`.

- [ ] **Step 1: Write failing `FinoraNavigatorTest`** (JVM, stacks built directly). Test names and
  assertions:
    - `navigate pushes onto current tab and preset keeps the tab`: select Transactions,
      `navigate(TransactionsPreset.forAccount(1))` → `currentTab == TRANSACTIONS`, stack size 2;
      other stacks unchanged (**Review Focus 4**: Transactions root stack still has its own entry).
    - `more screen opened from home lives in home stack`: `navigate(Categories)` on Home → Home
      stack `[DashboardRoute, Categories]`.
    - `goBack pops sub-screen`, `goBack from non-home root selects Home and keeps that tab's stack`,
      `goBack at Home root changes nothing`.
    - `accounts → account → home → accounts shows account` (table row 7) and `→ home → back exits`
      (row 8: after `selectTab(HOME)`, `goBack()` is a no-op).
    - `selectTab on current tab calls reselect`: stack popped to root and exactly one event
      available on `reselectEvents(tab)`.
    - `reselect event survives until collected` and
      `two reselects before collection yield one event` (CONFLATED; **Review Focus 5**).
    - `replaceTop swaps the last key` (Duplicate flow).
    - `visibleEntries is home plus current tab; only home when current is home`.
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests "*FinoraNavigatorTest"`; expect compile
  failure.
- [ ] **Step 3: Add Nav 3 dependencies** (do not remove Nav 2 yet) and implement `FinoraNavigator`
  per spec 5.3 and `TabReselect.kt` contract per spec 6. `reselect` pops to root first, then
  `trySend`.
- [ ] **Step 4: Run** the test class until green.
- [ ] **Step 5: Verify** `./gradlew testDebugUnitTest lint assembleDebug` green.
- [ ] **Step 6: Commit** `feat(nav): FinoraNavigator with per-tab histories`

---

### Task 4: NavDisplay wiring, entries, shell; remove Nav 2 (Step 2)

**Files:**

- Create: `FinoraNavDisplay.kt`, `NavTransitions.kt`, `FinoraShell.kt`,
  `entries/DashboardEntries.kt`, `entries/TransactionsEntries.kt`, `entries/AccountsEntries.kt`,
  `entries/StatisticsEntries.kt`, `entries/MoreEntries.kt`, `ui/common/AddOperationActions.kt`,
  `ui/common/ResultEventBus.kt` (copy from the "Returning results as events" recipe only if 1.2.2
  lacks it, 5.7)
- Modify: `MoreSheet.kt` (keys, `navigator.navigate`), `TransactionsScreen.kt` and
  `StatisticsScreen.kt` (optional `onBack: (() -> Unit)? = null`, `RoundIconButton(AppIcons.Back)`
  as in `OrganizeTopBar`), `CategoryNewScreen`/form ViewModels (`onCategoryCreated(id)` replaces
  `CREATED_CATEGORY_ID_KEY`), transaction form screen (`ResultEffect`), `MainActivity` (host shell)
- Delete: `FinoraNavHost.kt`, `Destinations.kt`, `navigation-compose` dependency,
  `hilt-navigation-compose` if still present, all `androidx.navigation.*` imports
- Test: `app/src/androidTest/.../ui/navigation/FinoraNavDisplayTest.kt`; add `ui-test-junit4` and
  `ui-test-manifest` (debug) to `app/build.gradle.kts`

**Interfaces:**

- Consumes: `FinoraNavigator`, `NavigationState` (Task 3), keys (Task 2).
- Produces:
    -
    `@Composable fun FinoraNavDisplay(navigator: FinoraNavigator, entryProvider: (FinoraRoute) -> NavEntry<FinoraRoute>, modifier: Modifier = Modifier)` —
    each stack wrapped as `ScopedKey(tab, index, route)` with `contentKey = "$tab/$index/$route"`
    (5.4); per-stack decorators `rememberSaveableStateHolderNavEntryDecorator` **and**
    `rememberViewModelStoreNavEntryDecorator` (5.5);
    `sceneStrategies = listOf(DialogSceneStrategy())`; transitions from `NavTransitions`.
    - `@Composable fun rememberNavigate(navigator): (FinoraRoute) -> Unit` — fires only when
      lifecycle is `RESUMED` (double-tap guard, 5.8).
    -
    `class AddOperationActions(onExpense: () -> Unit, onIncome: () -> Unit, onTransfer: () -> Unit)`
    with factory taking optional `sourceAccountId: Long?`;
    `fun TransactionItem.editRoute(): FinoraRoute` (replaces `openRoute`).
    - `object NavTransitions` exposing `transitionSpec`, `popTransitionSpec`,
      `predictivePopTransitionSpec`, all identical cross-fade.

- [ ] **Step 1: Write failing `FinoraNavDisplayTest`** (fake entry provider, no Hilt/DB; fake
  screens hold `rememberSaveable` counters and a fake ViewModel with `onCleared` flag):
    - `same key twice in one stack`: `TransactionEdit(1) → RecurringDetail(2) → TransactionEdit(1)`
      renders without crash; back returns to the correct instance with its own counter.
    - `same key in two stacks`: `AccountDetail(5)` in Home stack and Accounts stack; switch tabs
      both ways, no crash, counters independent.
    - `hidden tab root keeps rememberSaveable across switch and rotation`
      (`StateRestorationTester`).
    - `hidden tab ViewModel survives; popped one is cleared`: assert `onCleared` false after tab
      switch, true after pop.
    - `reselect event delivered once to a root that re-enters` (**Review Focus 5**).
- [ ] **Step 2: Run** `./gradlew connectedDebugAndroidTest --tests "*FinoraNavDisplayTest"`; expect
  compile failure.
- [ ] **Step 3: Implement `FinoraNavDisplay`, `NavTransitions`, `ScopedKey`.** First read `NavHost`
  2.10.2 transition defaults and copy exact durations/specs into `NavTransitions`. Spec 12 lets you
  use a native `contentKey` API in 1.2.2 if it exists; the two crash scenarios must still pass.
- [ ] **Step 4: Run** the instrumented tests until green.
- [ ] **Step 5: Move the shell** (bar, FAB, snackbar, More sheet) into `FinoraShell.kt` unchanged in
  layout; `selectedIndex = navigator.currentTab.ordinal`,
  `showBottomBar = navigator.currentRoute.showsBottomBar`, `onSelect = navigator::selectTab`.
- [ ] **Step 6: Write entries** by section (one `EntryProviderScope<FinoraRoute>` extension each).
  Presets render the same screen as roots with `initialFilter` from the key and
  `onBack = navigator::goBack`. `TransactionsRoute` uses empty filter. Wrap every navigate callback
  with `rememberNavigate`. Replace the three copies of add-expense/income/transfer lambdas with
  `AddOperationActions`.
- [ ] **Step 7: Category result.** Transaction form opens `CategoryNew(type, returnResult = true)`;
  `RecurringEdit` and Categories screen open with `false`. When `returnResult`, send
  `CreatedCategory(id)` on the bus then `goBack()`; form consumes via `ResultEffect` →
  `viewModel.onCategoryCreated(id)` in **both** `TransactionEditViewModel` and
  `TransferEditViewModel`. Provide `LocalResultEventBus` via
  `rememberResultEventBusNavEntryDecorator` if present in 1.2.2.
- [ ] **Step 8: Delete Nav 2** (files, dependencies, imports) and rewrite any remaining screen
  references. Compiler finds the rest.
- [ ] **Step 9: Verify** `./gradlew testDebugUnitTest lint connectedDebugAndroidTest` green.
- [ ] **Step 10: Manual device pass**, full spec 10.1 checklist: all 9 rows of `tab-state.md`, every
  screen row, process death (`adb shell am kill com.yehor.finora`) on a sub-screen of a non-start
  tab (**Review Focus 1**), write on Home then return to Transactions (**Review Focus 2**), backup
  restore restart + result snackbar (**Review Focus 3**), preset with saved tab filters (**Review
  Focus 4**), predictive back gesture, double-tap on a list row opens one screen, FAB behaviour.
- [ ] **Step 11: Commit** `feat(nav): migrate to Navigation 3 with per-tab histories`

---

### Task 5: Per-screen statistics period (Step 3)

**Files:**

- Create: `ui/analytics/PeriodHolder.kt`, `PeriodStateCodec` (same package, or beside `PeriodState`)
- Modify: `AnalyticsEnvironment.kt` (`observe(period: Flow<PeriodState>)`, drop period mutators),
  `StatisticsViewModel`, `AccountAnalyticsViewModel`, `DashboardViewModel` only if it reads
  `env.period`, `StatisticsEntries.kt`/`AccountsEntries.kt` (period passed in keys), Tags "Analysis"
  and account detail callers (`period = null`)
- Delete: `data/repo/PeriodSelection.kt`
- Test: `ui/analytics/PeriodStateCodecTest.kt`, `ui/analytics/PeriodHolderTest.kt`,
  `ui/analytics/StatisticsViewModelPeriodTest.kt`

**Interfaces:**

- Consumes: key fields `StatisticsPreset.period`, `AccountAnalytics.period` (Task 2).
- Produces: `class PeriodHolder(savedState: SavedStateHandle, initial: PeriodState?)` with
  `val period: StateFlow<PeriodState>`, `fun select(kind: PeriodKind)`, `fun setCustom(range)`,
  `fun set(state: PeriodState)`, `fun shift(delta: Int)` (same semantics as old `PeriodSelection`),
  `fun resetToDefault()` (back to "this month").
  `object PeriodStateCodec { fun encode(PeriodState): String; fun decode(String): PeriodState? }`.

- [ ] **Step 1: Write failing tests.**
    - `PeriodStateCodecTest`: encode/decode round trip for every `PeriodKind` and an arbitrary
      custom range; `decode("garbage") == null`.
    - `PeriodHolderTest`: `select`, `setCustom`, `shift` match old `PeriodSelection` results; after
      each change `savedState` contains the encoded value; a new holder built from the same
      `SavedStateHandle` restores it; `initial` is used only when no saved value exists.
    - `StatisticsViewModelPeriodTest`: two `StatisticsViewModel` instances, change period in one,
      other's period unchanged.
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests "*Period*"`; expect compile failure.
- [ ] **Step 3: Implement** `PeriodStateCodec` and `PeriodHolder`; port logic from
  `PeriodSelection`.
- [ ] **Step 4: Change `AnalyticsEnvironment.observe`** to take a period flow; each ViewModel feeds
  `holder.period`. Delete `PeriodSelection`; the compiler lists remaining readers.
- [ ] **Step 5: Wire start period** (5.10): Statistics → account analytics passes the current period
  string; account detail and Tags "Analysis" pass `null`.
- [ ] **Step 6: Run** tests until green; then `./gradlew testDebugUnitTest lint`.
- [ ] **Step 7: Manual:** period in Statistics preset and account analytics changes independently;
  Statistics → account analytics inherits period; period survives `am kill`.
- [ ] **Step 8: Commit** `feat(stats): per-screen period via PeriodHolder`

---

### Task 6: Re-tap reset (Step 4)

**Files:**

- Modify: `DashboardViewModel`, `TransactionsViewModel`, `StatisticsViewModel` (implement
  `ResettableTab`), `TabReselect.kt` (add `TabReselectEffect`), the four root screens' entries,
  `FinoraShell.kt` (collect snapshots for Task 7; stub is fine here)
- Test: `ui/home/DashboardResetTest.kt`, `ui/operations/TransactionsResetTest.kt`,
  `ui/analytics/StatisticsResetTest.kt`

**Interfaces:**

- Consumes: `ResettableTab`, `TabSnapshot`, `FinoraNavigator.reselectEvents` (Task 3),
  `PeriodHolder.resetToDefault` (Task 5).
- Produces:
  `@Composable fun TabReselectEffect(tab: Tab, navigator: FinoraNavigator, listState: LazyListState, resettable: ResettableTab?, onSnapshot: (TabSnapshot) -> Unit)` —
  scrolls to top if not at top, calls `resetToDefault()`, forwards non-null snapshot. Accounts root
  passes `resettable = null`.
- Defaults (spec 6 table): Home period `HomePeriod.current(DAYS, today)` + empty account selection;
  Transactions empty filter, empty search (and the on-screen text field), `DATE_DESC`; Statistics
  tab, accounts, compare, path, tag filter, measure, own period all default. Defaults come from the
  same function that builds the initial state.

- [ ] **Step 1: Write failing tests** per ViewModel (Turbine):
    - `resetToDefault from changed state returns snapshot and state equals fresh-start state`.
    - `restore(snapshot) returns the previous state`.
    - `resetToDefault from default returns null and state emits nothing new` (`expectNoEvents()`).
- [ ] **Step 2: Run** the three classes; expect compile failure.
- [ ] **Step 3: Implement** `ResettableTab` in the three ViewModels and `TabReselectEffect`; attach
  in each of the four root entries with one line.
- [ ] **Step 4: Run** tests until green, then full `testDebugUnitTest lint`.
- [ ] **Step 5: Manual:** rows 4 and 5 of `tab-state.md` on each of the four tabs, including re-tap
  while a sub-screen is open (history pops, root resets, event not lost).
- [ ] **Step 6: Commit** `feat(nav): re-tap resets tab to default state`

---

### Task 7: "Filters reset · Undo" snackbar (Step 5)

**Files:**

- Modify: `FinoraShell.kt` (hold pending snapshot + owning `ResettableTab`, show in existing
  `SnackbarHost`), `ShellViewModel.kt` if the snackbar flow lives there, `res/values*/strings.xml`
  for every locale (`tab_reset_filters`; reuse `action_undo`)
- Test: add to `FinoraNavigatorTest` or a new `TabResetSnackbarTest` (JVM logic holder)

**Interfaces:**

- Consumes: `TabSnapshot` / `ResettableTab` (Task 6).
- Produces: small pure class `TabResetUndo` with
  `fun offer(owner: ResettableTab, snapshot: TabSnapshot)`, `fun undo()` (calls `owner.restore`),
  `fun dismiss()` (drops snapshot); shell calls `dismiss()` when `currentTab` changes.

- [ ] **Step 1: Write failing tests** `undo restores via the owning tab`,
  `dismiss discards the snapshot so undo does nothing`, `offer with null snapshot shows nothing`
  (shell only offers non-null).
- [ ] **Step 2: Run** expect failure; **Step 3: implement** `TabResetUndo` and shell hookup;
  snackbar action "Отменить" calls `undo()`; tab change calls `dismiss()`. History is not restored.
- [ ] **Step 4: Verify** tests and lint green.
- [ ] **Step 5: Manual:** snackbar only on a real reset, Undo brings filters back, leaving the tab
  closes it, snackbar sits above FAB as today.
- [ ] **Step 6: Commit** `feat(nav): undo snackbar after tab reset`

---

### Task 8: Docs and measurements (Step 6)

**Files:**

- Modify: `docs/performance/tab-state.md` (open questions 1–3 closed by decisions 4–6),
  `docs/performance/nav-a-nav2.md` (status: rejected 2026-11-20, Nav 3 chosen, link to spec),
  `docs/performance/nav-c-nav3.md` (link to spec as the active one),
  `docs/superpowers/plans/2026-11-20-performance-roadmap.md` (merge Stage 3 and Stage 6 into "Stage
  3: Nav 3 per this spec", Stage 5 included, Stage 4 follows, close Review Focus 3),
  `docs/performance/measurements.md`

- [ ] **Step 1: Make the doc edits** above.
- [ ] **Step 2: Measure** warm and cold tab switch per `tab-state.md` "How we compare" on a release
  build with the measurement database; record before (from existing numbers) and after in
  `measurements.md`; note that without Stage 4 revisits still re-query after 5 s (spec 9).
- [ ] **Step 3: Commit** `docs: nav3 migration outcome and measurements`

---

## Self-Review Notes

- **Spec coverage:** goals 1–6 → Tasks 4 (behaviour, look, tests), 7 (snackbar), 3/4 (Stage 4 seam
  documented in Task 8); decisions 1–11 → Tasks 2–5; 5.4 → Task 4 tests; 5.7 → Task 4 Step 7; 5.9 →
  Task 4 Step 6; 5.10 → Task 5; sections 6 and 7 → Tasks 6, 7; section 8 → Tasks 1–3; 10.1
  checklist → Task 4 Step 10. Stage 4 cache itself is explicitly out of scope.
- **Type consistency:** `ResettableTab`/`TabSnapshot` defined in Task 3, used in 6 and 7;
  `PeriodHolder` Task 5 used in Task 6; `EditorArgs` Task 2 used by form VMs; `rememberNavigate`,
  `AddOperationActions` defined in Task 4 only.
- **Order note:** Task 3 adds Nav 3 deps beside Nav 2 so JVM logic can be tested before the UI
  cut-over; Task 4 removes Nav 2.
