# Transaction Details Overlay Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tapping an existing transaction opens its Details sheet over the screen it was tapped on; the amount is
visible in the sheet, "Edit amount" swaps to a full keypad screen, Save in either stage saves everything.

**Architecture:** The `TransactionEdit` entry gets `DialogSceneStrategy` metadata, so Nav3 keeps the source screen
drawn under a full-screen transparent dialog window. Inside the entry the existing `EditorStage` picks between
`DETAILS` (scrim + `DetailsSheet`) and `AMOUNT` (opaque `KeypadScreen`). `EditorScaffold` is split into reusable
parts so creation keeps its keypad → Next → shelf flow unchanged. Both view models stay as they are.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Navigation 3 (`androidx.navigation3`, `DialogSceneStrategy`),
Hilt assisted view models, JUnit4, Compose UI test.

**Spec:** `docs/superpowers/specs/2026-11-20-transaction-view-mode-design.md`. UI rules:
`docs/ui-design-system.md` (read before any UI task).

## State check against the Nav3 code (done 2026-11-20)

Already in place, do not redo:
- `FinoraNavDisplay` passes `sceneStrategies = listOf(DialogSceneStrategy())` and copies `entry.metadata` into the
  re-keyed `NavEntry` (`ui/navigation/FinoraNavDisplay.kt:42,58`).
- `TransactionEdit.showsBottomBar == true` (`FinoraRoute.kt:59`, pinned by `FinoraRouteTest:85`).
- `editRoute()` and all 6 entry points; `replaceTop`; `ResultEffect<CreatedCategory>` in `TransactionFormEntry`.

Missing, owned by this plan:
- The `TransactionEdit` entry has **no dialog metadata** yet, so today the editor renders as a normal screen *with
  the bottom bar drawn over it* (regression on this branch until Task 7 lands).
- Spec gaps decided here: (a) in `DETAILS` the editor top bar is gone, so the ⋯ menu (Duplicate, Delete) moves into
  the sheet header; (b) "✕ / Back from `AMOUNT` discards the typed amount" needs a snapshot taken on entering
  `AMOUNT` (spec 1 vs 3.3) — done without touching view models, via existing actions; (c) a Compose `Dialog` window
  dims behind itself by default — the dim is turned off so `SheetScrim` is the only scrim; (d) `stageAfterNext` from
  spec 4 is dropped: Next → `DETAILS` is a constant in `EditorScaffold` and the function would ignore its argument.
- The mockup `docs/superpowers/mockups/transaction-view-mode-a.html` is not in the repo; layout follows the spec text.

## Global Constraints

- No changes to `TransactionEditViewModel`, `TransferEditViewModel`, domain, validation or save logic.
- Keys `TransactionEdit` / `TransactionNew` and `editRoute()` unchanged; `EditorStage` keeps exactly `AMOUNT, DETAILS`.
- No `hasChanges`; the sheet's Save button is always shown (enabled per `canSave`, label per blocker as today).
- No "Discard changes?" dialog. Closing the sheet silently drops edits.
- Dialog metadata: `DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)`.
- New string: `editor_edit_amount` = "Edit amount" (`values`), "Изменить сумму" (`values-ru`). No other new strings.
- Every new public designsystem component takes `modifier: Modifier = Modifier`, reads colors from the theme, and
  gets light + dark entries in `designsystem/catalog/ComponentCatalog.kt`.
- Reduce motion (`rememberReduceMotion()`): dismiss is instant, enter is a short fade (design system §5).
- `SmallPill` stays in `ui/operations`.
- Creation flow (keypad → Next → shelf → Save / Save and add another) behaves exactly as before.

## Review Focus

1. **Double dismiss** — scrim tapped twice, or Save then scrim during the exit animation: `goBack()` must run once,
   otherwise the source screen is popped too. Test in Task 7 (`AnimatedDismissTest`).
2. **Save that opens a dialog** (currency change, opening-balance order) — the overlay must stay up until the view
   model reports `saved`; closing is driven only by `saved`, never by the Save tap. Manual check in Task 8.
3. **Note field focused with IME up**, then swipe/scrim/Back — keyboard hides, nothing left stuck over the source
   screen. `EditOverlay` clears focus when leaving `DETAILS`; manual check in Task 8.
4. **✕ from `AMOUNT` on a transfer with "Different amount"** — sent, received and the linked flag all return to
   their pre-keypad values. Test in Task 6 (`AmountSnapshotTest`).
5. **Rotation / return from `CategoryNew` while in `AMOUNT`** with a typed amount — still `AMOUNT`, typed value and
   snapshot intact (both in `rememberSaveable`). Test in Task 7 (instrumented), manual in Task 8.

---

### Task 1: Stage transitions

**Files:**
- Create: `app/src/main/java/com/yehor/finora/ui/operations/EditorTransitions.kt`
- Test: `app/src/test/java/com/yehor/finora/ui/operations/EditorTransitionsTest.kt`

**Interfaces:**
- Produces: `fun stageOnBack(stage: EditorStage, isEdit: Boolean): EditorStage?` — `null` means "close the entry".

- [ ] **Step 1: Write the failing tests** (`EditorTransitionsTest`)
  - `editDetailsBackCloses`: `assertNull(stageOnBack(DETAILS, isEdit = true))`
  - `editAmountBackReturnsToDetails`: `assertEquals(DETAILS, stageOnBack(AMOUNT, true))`
  - `newAmountBackCloses`: `assertNull(stageOnBack(AMOUNT, false))`
  - `newDetailsBackReturnsToAmount`: `assertEquals(AMOUNT, stageOnBack(DETAILS, false))`
- [ ] **Step 2:** Run `.\gradlew.bat :app:testDebugUnitTest --tests "com.yehor.finora.ui.operations.EditorTransitionsTest"` — FAIL (unresolved reference).
- [ ] **Step 3:** Implement `stageOnBack`; make `EditorScaffold`'s `BackHandler` use it (`enabled = stageOnBack(stage, false) != null`).
- [ ] **Step 4:** Run the test above plus `EditorModeTest` — PASS.
- [ ] **Step 5:** Commit `feat(editor): stage transitions as pure functions`.

### Task 2: `DetailsSheet` and `SheetScrim` in the design system

**Files:**
- Create: `app/src/main/java/com/yehor/finora/designsystem/component/sheet/DetailsSheet.kt`
- Modify: `app/src/main/java/com/yehor/finora/ui/operations/EditorShelf.kt` (delete private `DetailsShelf`, inline scrim box)
- Modify: `app/src/main/java/com/yehor/finora/designsystem/catalog/ComponentCatalog.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Composable fun DetailsSheet(
      onDismiss: () -> Unit, handleLabel: String, maxHeight: Dp, scroll: ScrollState,
      header: @Composable ColumnScope.() -> Unit,
      footer: @Composable ColumnScope.() -> Unit,
      modifier: Modifier = Modifier,
      content: @Composable ColumnScope.() -> Unit,
  )
  @Composable fun SheetScrim(onClick: () -> Unit, modifier: Modifier = Modifier)
  ```
  Body moved verbatim from `DetailsShelf` (shape, `surfaceContainerLow`, hairline, 16dp shadow, nav+IME insets,
  draggable header with 80dp / 1200 px/s dismiss, handle tap). The "Details" title + kind row becomes the caller's
  `header`. `SheetScrim` = full-size box, `colorScheme.scrim` at alpha 0.45, click without indication; callers add
  their own top padding.

- [ ] **Step 1:** Create the file; `EditorScaffold` calls `DetailsSheet` with a header that renders today's title row, and `SheetScrim(Modifier.padding(top = statusTop + TopBarClearance))`.
- [ ] **Step 2:** Add catalog entries: `DetailsSheet` with a two-row `GroupedCard` body and a `PrimaryButton` footer; `SheetScrim` over a sample row. Both render in the existing light + dark catalog previews.
- [ ] **Step 3:** `.\gradlew.bat :app:compileDebugKotlin` succeeds; render the catalog previews and the "Shelf open · light/dark" previews of `TransactionEditScreen.kt` — identical to before.
- [ ] **Step 4:** Commit `refactor(designsystem): DetailsSheet and SheetScrim from the editor shelf`.

### Task 3: `KeypadScreen`

**Files:**
- Create: `app/src/main/java/com/yehor/finora/ui/operations/KeypadScreen.kt`
- Modify: `app/src/main/java/com/yehor/finora/ui/operations/EditorShelf.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Composable internal fun KeypadScreen(
      topBar: @Composable () -> Unit,
      amount: @Composable ColumnScope.(EditorLayout) -> Unit,
      keypad: @Composable ColumnScope.(EditorLayout) -> Unit,
      ctaLabel: String, ctaEnabled: Boolean, onCta: () -> Unit,
      modifier: Modifier = Modifier,
      amountProgress: () -> Float = { 0f },   // 0..1, drives the 85% shrink + 24dp lift
  )
  ```
  The opaque `Surface` + `BoxWithConstraints` + column now in `EditorScaffold` (status/nav padding, `editorLayoutFor`,
  weighted amount column, keypad, CTA). `EditorScaffold` = `KeypadScreen(ctaLabel = editor_next, onCta = → DETAILS,
  amountProgress = { progress })` + scrim + sheet over it.

- [ ] **Step 1:** Extract; keep `editorLayoutFor` where it is (tests reference it).
- [ ] **Step 2:** `EditorModeTest` passes; "New expense" previews (380×800, 360×640, light/dark) render unchanged.
- [ ] **Step 3:** Commit `refactor(editor): KeypadScreen out of EditorScaffold`.

### Task 4: Details content and pickers out of the editor lambdas

**Files:**
- Create: `ui/operations/ExpenseIncomeDetails.kt`, `ui/operations/TransferDetails.kt`,
  `ui/operations/ExpenseIncomePickers.kt`, `ui/operations/TransferPickers.kt`
- Modify: `ui/operations/TransactionEditScreen.kt` (`ExpenseIncomeEditor`), `ui/operations/TransferForm.kt` (`TransferEditor`)

**Interfaces:**
- Produces (all `internal`):
  ```kotlin
  class ExpenseIncomePickerState { var account; var category; var dateTime }   // rememberSaveable-backed booleans
  @Composable fun rememberExpenseIncomePickerState(): ExpenseIncomePickerState
  @Composable fun ExpenseIncomePickers(state: TransactionEditUiState, actions: ExpenseIncomeActions,
      pickers: ExpenseIncomePickerState, onNavigateCreateCategory: ((String) -> Unit)?)
  @Composable fun ColumnScope.ExpenseIncomeDetailsBody(state, actions, pickers, onNavigateCreateCategory, onOpenSchedule)
  @Composable fun ColumnScope.ExpenseIncomeDetailsFooter(state, ctaLabel: String, onSave: () -> Unit,
      addAnother: Boolean, onAddAnotherChange: (Boolean) -> Unit)
  @Composable fun expenseIncomeCtaLabel(state: TransactionEditUiState): String
  ```
  Transfer mirrors this: `TransferPickerState` (side: `AccountSide?`, category, dateTime), `TransferPickers`,
  `TransferDetailsBody(state, target, onTargetChange, onStageChange, actions, pickers, onNavigateCreateCategory)`,
  `TransferDetailsFooter(state, onSave)`; reuse `transferCtaLabel`. Values computed today at the top of the editors
  (balances after, hints, rate, `showDifferentAmount`) move with the body that uses them.

- [ ] **Step 1:** Move code; `ExpenseIncomeEditor` / `TransferEditor` become `EditorScaffold(... shelfContent = { *DetailsBody(...) }, shelfFooter = { *DetailsFooter(...) })` + `*Pickers(...)`.
- [ ] **Step 2:** `.\gradlew.bat :app:testDebugUnitTest` passes (incl. `TransferFormLogicTest`); all editor previews render unchanged.
- [ ] **Step 3:** Commit `refactor(editor): details body, footer and pickers as their own composables`.

### Task 5: `EditorController`, create/edit screens split

**Files:**
- Create: `ui/operations/EditorController.kt`, `ui/operations/TransactionCreateScreen.kt`
- Modify: `ui/operations/TransactionEditScreen.kt`, `ui/navigation/entries/TransactionsEntries.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Stable internal class EditorController {
      val state: TransactionEditUiState; val transferState: TransferEditUiState
      val mode: EditorMode; val isTransfer: Boolean; val operationId: Long?
      var stage: EditorStage; var transferTarget: TransferTarget; var addAnother: Boolean
      val shelfScroll: ScrollState; val snackbarHostState: SnackbarHostState
      fun changeMode(new: EditorMode); fun save(); fun requestDelete()
  }
  @Composable internal fun rememberEditorController(
      isEdit: Boolean, viewModel: TransactionEditViewModel, transferViewModel: TransferEditViewModel,
      onSaved: () -> Unit,           // after a save or a confirmed delete; haptic only for saves
  ): EditorController
  @Composable fun TransactionCreateScreen(onBack, onNavigateCreateCategory, viewModel, transferViewModel)
  @Composable fun TransactionEditScreen(onBack, onDuplicate, onNavigateCreateCategory, onOpenSchedule,
      viewModel, transferViewModel)   // signature unchanged
  ```
  The controller holds what is today lines 80-158 of `TransactionEditScreen` (saved/haptic/deleteRequested effect,
  savedAnother snackbar, `changeMode` prefill). `stage` starts at `initialStage(isEdit)` with `isEdit` from the
  entry, not from loaded state. `TransactionFormEntry` calls the create or the edit screen by `isEdit`.

- [ ] **Step 1:** Extract; both screens still render `EditorScaffold` (edit behaviour unchanged in this task).
- [ ] **Step 2:** Unit tests pass; on device: create expense → Next → Save and add another (snackbar, back to keypad); edit → Save closes with haptic; Delete closes without haptic.
- [ ] **Step 3:** Commit `refactor(editor): EditorController shared by create and edit screens`.

### Task 6: `DetailsAmountHeader` and the amount snapshot

**Files:**
- Create: `ui/operations/DetailsAmountHeader.kt`, `ui/operations/AmountSnapshot.kt`
- Modify: `res/values/strings.xml`, `res/values-ru/strings.xml`
- Test: `app/src/test/java/com/yehor/finora/ui/operations/AmountSnapshotTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  @Composable internal fun DetailsAmountHeader(
      kindLabel: String, sign: String, amountText: String, currencySymbol: String, isError: Boolean,
      onEditAmount: () -> Unit, onDuplicate: (() -> Unit)?, onDelete: () -> Unit, modifier: Modifier = Modifier,
  )
  internal data class AmountSnapshot(val sent: String, val received: String?, val receivedLinked: Boolean)
  internal val AmountSnapshotSaver: Saver<AmountSnapshot?, Any>   // listSaver; no parcelize plugin in :app
  internal fun TransactionEditUiState.amountSnapshot(): AmountSnapshot      // received = null, linked = false
  internal fun TransferEditUiState.amountSnapshot(): AmountSnapshot
  internal fun AmountSnapshot.restore(actions: ExpenseIncomeActions)        // onAmountChange(sent)
  internal fun AmountSnapshot.restore(actions: TransferFormActions)
  ```
  Header: row "Details" (`titleLarge`) + kind (`labelMedium`) + ⋯ (`RoundIconButton(AppIcons.More)` with the same
  Duplicate/Delete `DropdownMenu` as `EditorTopBar` — extract it as `EditorMoreMenu` in `EditFormComponents.kt` and
  use it in both); below, centred `EditorAmount(maxFontSize = 44.sp)` clickable with `Role.Button` and
  `onClickLabel = editor_edit_amount`, then `SmallPill(text = editor_edit_amount, onClick = onEditAmount)`.
  Transfer passes the sent side (`FORM_MINUS`, `sentText`, `sentCurrency`).

- [ ] **Step 1: Write the failing tests** (`AmountSnapshotTest`, with recording fake actions)
  - `expenseRestoreSetsAmount`: snapshot `"64.20"` → `restore` calls `onAmountChange("64.20")` once.
  - `linkedTransferRestoreRelinks`: `AmountSnapshot("10", "10", true)` → calls `onSentChange("10")` then `onRelinkReceived()`, never `onReceivedChange`.
  - `unlinkedTransferRestoresBoth`: `AmountSnapshot("10", "9.50", false)` → `onSentChange("10")` then `onReceivedChange("9.50")`.
- [ ] **Step 2:** Run `--tests "com.yehor.finora.ui.operations.AmountSnapshotTest"` — FAIL.
- [ ] **Step 3:** Implement snapshot + header, add the string. Add header previews (expense, transfer; light/dark) in `DetailsAmountHeader.kt`.
- [ ] **Step 4:** Tests PASS; previews render; TalkBack label check deferred to Task 8.
- [ ] **Step 5:** Commit `feat(editor): amount header for the details sheet`.

### Task 7: `EditOverlay` on a dialog scene

**Files:**
- Create: `ui/operations/EditOverlay.kt`, `ui/navigation/SceneMetadata.kt`
- Modify: `ui/operations/TransactionEditScreen.kt`, `ui/navigation/entries/TransactionsEntries.kt`
- Test: `app/src/test/java/com/yehor/finora/ui/operations/AnimatedDismissTest.kt`,
  `app/src/androidTest/java/com/yehor/finora/ui/navigation/OverlayEntryTest.kt`

**Interfaces:**
- Consumes: Tasks 1-6.
- Produces:
  ```kotlin
  val OverlayEntryMetadata: Map<String, Any> = DialogSceneStrategy.dialog(
      DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false))
  @Stable internal class AnimatedDismiss(onDismissed: () -> Unit) {
      val visible: MutableTransitionState<Boolean>          // starts false, target true (enter)
      fun dismiss()                                          // idempotent; target false
      fun onTransitionSettled()                              // fires onDismissed once when hidden and idle
  }
  @Composable internal fun rememberAnimatedDismiss(onDismissed: () -> Unit): AnimatedDismiss
  @Composable internal fun EditOverlay(controller: EditorController, onClose: () -> Unit,
      onDuplicate: ((Long, EditorMode) -> Unit)?, onNavigateCreateCategory: ((String) -> Unit)?,
      onOpenSchedule: ((Long) -> Unit)?, viewModel: TransactionEditViewModel, transferViewModel: TransferEditViewModel)
  ```
  `entry<TransactionEdit>(metadata = OverlayEntryMetadata) { ... }`. `TransactionEditScreen` = controller with
  `onSaved = dismiss::dismiss` + `EditOverlay`; `dismiss` is built with `onDismissed = onBack`.

  `EditOverlay`:
  - In a `SideEffect`, `(LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)`.
  - `DETAILS`: `AnimatedVisibility(dismiss.visible)` with fade `SheetScrim` (no top padding) and slide-up
    `DetailsSheet` (`maxHeight = maxHeight - statusTop - 56.dp`, header `DetailsAmountHeader`, body/footer from
    Task 4). Scrim, swipe, handle and Back → `dismiss.dismiss()`. Reduce motion → `EnterTransition`/`ExitTransition.None`
    for dismiss, 150ms fade for enter.
  - `onEditAmount` (and transfer "They receive" / "Different amount") → store `amountSnapshot()` in a
    `rememberSaveable` slot, set target, `stage = AMOUNT`.
  - `AMOUNT`: `KeypadScreen(topBar = EditorTopBar(onClose = cancelAmount), ctaLabel = *CtaLabel, ctaEnabled = canSave,
    onCta = controller::save)`; `cancelAmount` = `snapshot.restore(actions)`, `stage = DETAILS`.
  - `BackHandler(enabled = true)`: `stageOnBack(stage, isEdit = true)` → `null` ⇒ `dismiss()`, else `cancelAmount()`.
  - `LaunchedEffect(stage)`: leaving `DETAILS` clears focus. `SnackbarHost(controller.snackbarHostState)` and
    `*Pickers` and `*Dialogs` stay inside the overlay.

- [ ] **Step 1: Write the failing unit test** (`AnimatedDismissTest`): `dismiss()` twice, then simulate settled (`visible.targetState == false`, `currentState == false`) and call `onTransitionSettled()` twice → `onDismissed` invoked exactly once; before `dismiss()`, `onTransitionSettled()` invokes nothing.
- [ ] **Step 2:** Run it — FAIL. Implement `AnimatedDismiss` — PASS.
- [ ] **Step 3: Write the instrumented test** `OverlayEntryTest` (fake screens like `FinoraNavDisplayTest`; overlay fake entry uses `OverlayEntryMetadata` and holds a `rememberSaveable` stage + `FakeViewModel`; distinct test tags `source`/`overlay`):
  - `overlayKeepsSourceComposed`: `navigate(TransactionsRoute→TransactionEdit(1))` → both `source` and `overlay` nodes exist.
  - `stageFlipKeepsViewModel`: toggle overlay stage twice → same `FakeViewModel` instance, not cleared.
  - `stageSurvivesCategoryRoundTrip`: stage = AMOUNT, `navigate(CategoryNew(EXPENSE, returnResult = true))`, `goBack()` → overlay shows AMOUNT, same view model.
  - `stageSurvivesRecreation`: with `StateRestorationTester`, stage AMOUNT survives `emulateSavedInstanceStateRestore()`.
- [ ] **Step 4:** Run `.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.package=com.yehor.finora.ui.navigation"` — `OverlayEntryTest` and `FinoraNavDisplayTest` PASS.
- [ ] **Step 5:** Implement `EditOverlay` and wire the entry. Prototype pass on device for spec §8 risks: transparent window, insets with `decorFitsSystemWindows = false`, Back inside the window, IME over the note field, `FinoraSheet` pickers above the dialog window, window enter animation (if the platform animates the window, add `window.setWindowAnimations(0)` next to `setDimAmount`). If the dialog window is unworkable, stop and report — fallback (custom `OverlayScene`) is a separate decision.
- [ ] **Step 6:** `.\gradlew.bat :app:testDebugUnitTest` PASS; `FinoraRouteTest` unchanged.
- [ ] **Step 7:** Commit `feat(editor): open existing transactions as a details overlay`.

### Task 8: Device pass

**Files:** none (fixes found here go into the owning task's files, with their own commit).

- [ ] **Step 1:** Run the full manual checklist from spec §9 on all 6 entry points × {expense, income, same-currency transfer, cross-currency transfer}, plus Review Focus items 2, 3 and 5.
- [ ] **Step 2:** Light/dark, 360×640, animations off (dismiss instant), TalkBack: amount and "Edit amount" announced as buttons.
- [ ] **Step 3:** Update the spec status line to "реализовано" with a short outcome note (deviations: ⋯ in the sheet header, amount snapshot, dim off, no `stageAfterNext`). Commit `docs: transaction details overlay outcome`.
