# Amount Calculator Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A calculator mode on every amount keypad (Expense/Income, Transfer both sides, edit overlay, recurring form): `+ − × ÷ ( ) %` with `A % B = A × B / 100`, result written live to the amount.

**Architecture:** A pure `AmountExpression` object (typing rules + BigDecimal evaluation) and a saveable `AmountCalculatorState` holder, both unit-tested. One shared composable `AmountEntryPad` (quick-amount row with a calculator pill + `NumberPad` in normal or calculator layout + Back handling) replaces the three hand-wired keypad blocks. `EditorAmount` gains an expression line. Call sites only hoist the state, disable their CTA on a calculator error, and close the mode on Next/Save.

**Tech Stack:** Kotlin, Jetpack Compose, Material Icons Extended, JUnit4. Build with Gradle from the repo root.

**Spec:** `docs/superpowers/specs/2026-12-01-amount-calculator-design.md`

## Global Constraints

- `%` is binary only: `A % B = A × B / 100`; precedence `× ÷ %` above `+ −`, left-associative. No unary minus, no other percent modes.
- Calculator pad is 4 rows × 5 columns, same height as `NumberPad`: `1 2 3 ÷ (` / `4 5 6 × )` / `7 8 9 − %` / `. 0 ⌫ + =`.
- Operands: ≤ `AmountKeypad.MAX_INTEGER_DIGITS` (12) integer digits, ≤ 4 fraction digits, no leading zeros. Decimal key enabled in calculator mode for every currency.
- Result: rounded to currency scale with `RoundingMode.HALF_UP`, written as plain amount text `AmountParser` accepts. A result ≤ 0 is written as `"0"` (the ViewModel's "must be positive" error then shows; avoids negative text the amount formatter cannot group).
- Division by zero: amount not updated, error "Can't divide by zero" under the amount, `=` and the keypad CTA disabled.
- Icons only via `AppIcons` (new `AppIcons.Calculator = Icons.Outlined.Calculate`). Operator/paren/`%`/`=` glyphs in `KeypadNumStyle`, `colorScheme.primary`; digits `onSurface`. No new fills.
- Strings in `res/values/strings.xml` and `res/values-ru/strings.xml`.
- DRY (user's rule): no copied keypad wiring; extract a component when a piece is used twice. Update `docs/ui-design-system.md`.
- Haptics, press wash/scale and reduce-motion exactly as existing `KeypadKey`.

## Review Focus

1. Backspacing an expression to empty → amount becomes `""` (CTA shows its "enter amount" state), not `"0"`.
2. Rotation / process death mid-expression → mode, expression and pre-calculator amount restored (Saver test in Task 2).
3. Back with calculator open in the edit overlay → only closes the calculator; does not run `cancelAmount` (manual check Task 4).
4. Transfer with linked received amount → "They receive" follows the live result while typing (manual check Task 5).
5. Very long expression → expression line keeps the end visible; big amount shrinks via existing `amountFontSize` (manual check Task 7).

---

### Task 1: `AmountExpression` pure logic

**Files:**
- Create: `app/src/main/java/com/yehor/finora/ui/operations/AmountExpression.kt`
- Test: `app/src/test/java/com/yehor/finora/ui/operations/AmountExpressionTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  object AmountExpression {
      const val PLUS = "+"; const val MINUS = "-"; const val TIMES = "*"; const val DIVIDE = "/"
      const val PERCENT = "%"; const val OPEN = "("; const val CLOSE = ")"; const val EQUALS = "="
      const val MAX_FRACTION_DIGITS = 4
      /** Row-major 4×5 calculator pad; digits/DECIMAL/BACKSPACE reuse AmountKeypad's constants. */
      val PAD_KEYS: List<String>
      sealed interface Evaluation { data object Empty; data class Value(val value: BigDecimal); data object DivisionByZero }
      fun applyKey(expression: String, key: String): String
      fun evaluate(expression: String): Evaluation
      fun toAmountText(value: BigDecimal, scale: Int): String
      fun seed(amountText: String): String
      fun format(expression: String, groupingSeparator: Char, decimalSeparator: Char): String
  }
  ```
  Internal storage uses ASCII operators plus `'·'` (U+00B7) for an auto-inserted multiply; `evaluate` treats `·` as `*`.

- [ ] **Step 1: Write the failing tests** (helper `type(keys: List<String>)` folds `applyKey` from `""`; `eval(s)` = `toAmountText((evaluate(s) as Value).value, 2)`)

```kotlin
@Test fun `percent of`() { assertEquals("20", eval("100%20")) }
@Test fun `percent with bracketed sides`() { assertEquals("20", eval("(80+20)%20")); assertEquals("20", eval("100%(10+10)")) }
@Test fun `percent binds like multiply`() { assertEquals("220", eval("200+100%20")) }
@Test fun `precedence and parens`() { assertEquals("330", eval("(120+45)*2")); assertEquals("7", eval("1+2*3")) }
@Test fun `division rounds half up to scale`() { assertEquals("33.33", eval("100/3")); assertEquals("0.67", eval("2/3")) }
@Test fun `zero scale rounds to whole`() { assertEquals("83", AmountExpression.toAmountText((AmountExpression.evaluate("1000%8.3") as Value).value, 0)) }
@Test fun `division by zero`() { assertEquals(DivisionByZero, AmountExpression.evaluate("10/0")); assertEquals(DivisionByZero, AmountExpression.evaluate("10/(5-5)")) }
@Test fun `incomplete expression evaluates its valid prefix`() { assertEquals("5", eval("5-")); assertEquals("5", eval("(2+3")); assertEquals("2", eval("2*(")) }
@Test fun `empty`() { assertEquals(Empty, AmountExpression.evaluate("")); assertEquals(Empty, AmountExpression.evaluate("(")) }
@Test fun `non-positive result writes zero`() { assertEquals("0", eval("5-10")); assertEquals("0", eval("5-5")) }
@Test fun `operator replaces operator`() { assertEquals("5*", type(listOf("5", "+", "*"))) }
@Test fun `operator ignored at start and after open paren`() { assertEquals("", type(listOf("+"))); assertEquals("(", type(listOf("(", "*"))) }
@Test fun `open paren after number inserts multiply`() { assertEquals("2·(3", type(listOf("2", "(", "3"))); assertEquals("6", eval("2·(3")) }
@Test fun `digit after close paren inserts multiply`() { assertEquals("(2)·3", type(listOf("(", "2", ")", "3"))) }
@Test fun `close paren only when balanced and after a value`() { assertEquals("2", type(listOf("2", ")"))); assertEquals("(2+", type(listOf("(", "2", "+", ")"))) }
@Test fun `operand limits`() {
    assertEquals("1.2345", type("1.23456".map { it.toString() }))
    assertEquals("5", type(listOf("0", "5")))
    assertEquals("0.5", type(listOf(".", "5")))
    assertEquals("1.5", type(listOf("1", ".", ".", "5")))
    assertEquals("999999999999", type(List(13) { "9" }))
}
@Test fun `backspace removes auto multiply with its trigger`() { assertEquals("2", type(listOf("2", "(", "⌫"))) }
@Test fun `seed from amount`() { assertEquals("12", AmountExpression.seed("12.")); assertEquals("", AmountExpression.seed("")); assertEquals("12.5", AmountExpression.seed("12.5")) }
@Test fun `format uses glyphs, grouping and thin spaces`() {
    assertEquals("1,000 × (2 − 1.5)", AmountExpression.format("1000*(2-1.5)", ',', '.'))
    assertEquals("2 × (3", AmountExpression.format("2·(3", ',', '.'))
}
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.yehor.finora.ui.operations.AmountExpressionTest"`
Expected: compilation failure, `AmountExpression` unresolved.

- [ ] **Step 3: Implement `AmountExpression`**

`evaluate`: strip trailing operators / `(` / `·` repeatedly, append missing `)`, then a small recursive-descent parser (`expr := term (('+'|'-') term)*`, `term := factor (('*'|'/'|'%'|'·') factor)*`, `factor := number | '(' expr ')'`) over `BigDecimal` with `MathContext.DECIMAL64`; any division by zero anywhere returns `DivisionByZero`. `%` computes `a.multiply(b).divide(100)`. `toAmountText`: `setScale(scale, HALF_UP)`, `≤ 0` → `"0"`, else `stripTrailingZeros().toPlainString()`. `format`: per number reuse `AmountKeypad.format`; `* ·`→`×`, `/`→`÷`, `-`→`−`, `+ % `as is, thin space (U+2009) around binary operators, none inside parens.

- [ ] **Step 4: Run tests** — same command, Expected: PASS.

- [ ] **Step 5: Commit** — `git add` both files; `git commit -m "Add amount calculator expression logic"`

---

### Task 2: `AmountCalculatorState` holder

**Files:**
- Create: `app/src/main/java/com/yehor/finora/ui/operations/AmountCalculatorState.kt`
- Test: `app/src/test/java/com/yehor/finora/ui/operations/AmountCalculatorStateTest.kt`

**Interfaces:**
- Consumes: `AmountExpression` (Task 1).
- Produces:
  ```kotlin
  @Stable internal class AmountCalculatorState {
      val active: Boolean
      val expression: String
      val hasError: Boolean            // active && evaluate(expression) is DivisionByZero
      fun open(amountText: String)     // seeds expression, remembers amountText as `before`
      /** Applies [key] (EQUALS closes). Returns the amount text to write, or null when the amount must not change. */
      fun key(key: String, scale: Int): String?
      /** Closes the mode. Returns `before` when hasError (amount goes back), else null (amount is already live). */
      fun close(): String?
      /** Empties the expression (clear pill, long-press ⌫); returns "" for the amount. */
      fun clear(): String
      companion object { fun initial(): AmountCalculatorState; val Saver: Saver<AmountCalculatorState, Any> }
  }
  @Composable internal fun rememberAmountCalculator(vararg inputs: Any?): AmountCalculatorState  // rememberSaveable(*inputs, saver)
  ```

- [ ] **Step 1: Write failing tests**

```kotlin
@Test fun `open seeds from amount`() { val s = initial(); s.open("45"); assertTrue(s.active); assertEquals("45", s.expression) }
@Test fun `keys return live amount`() { val s = opened("45"); assertEquals("45", s.key("+", 2)); assertEquals("48", s.key("3", 2)); assertEquals("75", s.key("0", 2)) }
@Test fun `empty expression writes empty amount`() { val s = opened("5"); assertEquals("", s.key("⌫", 2)) }
@Test fun `division by zero keeps amount and flags error`() { val s = opened("10"); s.key("/", 2); assertNull(s.key("0", 2)); assertTrue(s.hasError) }
@Test fun `equals closes with result`() { val s = opened("100"); s.key("%", 2); s.key("2", 2); s.key("0", 2); assertEquals("20", s.key("=", 2)); assertFalse(s.active) }
@Test fun `close with error restores before`() { val s = opened("10"); s.key("/", 2); s.key("0", 2); assertEquals("10", s.close()); assertFalse(s.active) }
@Test fun `close without error keeps live amount`() { val s = opened("10"); s.key("+", 2); s.key("5", 2); assertNull(s.close()) }
@Test fun `saver round trip`() {
    val s = opened("10"); s.key("/", 2); s.key("0", 2)
    val saved = with(AmountCalculatorState.Saver) { SaverScope { true }.save(s) }!!
    val r = AmountCalculatorState.Saver.restore(saved)!!
    assertTrue(r.active); assertEquals("10/0", r.expression); assertEquals("10", r.close())
}
@Test fun `clear empties expression and amount`() { val s = opened("12"); assertEquals("", s.clear()); assertEquals("", s.expression); assertTrue(s.active) }
```

- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "com.yehor.finora.ui.operations.AmountCalculatorStateTest"` — Expected: FAIL (unresolved).
- [ ] **Step 3: Implement** with `mutableStateOf` fields; `Saver` via `listSaver` (active, expression, before), mirroring `AmountCaret.Saver`. `key` for EQUALS while `hasError` returns null and stays open.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add amount calculator state holder"`

---

### Task 3: Calculator pad UI and shared `AmountEntryPad`

**Files:**
- Modify: `app/src/main/java/com/yehor/finora/designsystem/icon/AppIcons.kt` (import `Icons.Outlined.Calculate`, add `val Calculator`)
- Modify: `app/src/main/java/com/yehor/finora/ui/operations/AmountKeypad.kt` (`NumberPad`, `KeypadKey`)
- Modify: `app/src/main/java/com/yehor/finora/ui/operations/EditFormComponents.kt` (`QuickAmountRow`, `EditorAmount`)
- Create: `app/src/main/java/com/yehor/finora/ui/operations/AmountEntryPad.kt`
- Modify: `app/src/main/res/values/strings.xml`, `app/src/main/res/values-ru/strings.xml`

**Interfaces:**
- Consumes: Tasks 1–2.
- Produces:
  ```kotlin
  // NumberPad gains: calculator: Boolean = false, equalsEnabled: Boolean = true. In calculator mode keys = AmountExpression.PAD_KEYS chunked(5), decimal always enabled.
  // QuickAmountRow gains: showIncrements: Boolean = true, calculatorActive: Boolean? = null, onCalculatorToggle: () -> Unit = {}
  //   (null = no calculator pill; pill is the last item, icon-only SmallPill with AppIcons.Calculator)
  // EditorAmount gains: expression: String? = null — when non-null, one-line bodyLarge onSurfaceVariant text above the amount
  //   (clipped from the start so the end stays visible) and the caret modifier is not applied.
  @Composable internal fun AmountEntryPad(
      amountText: String, scale: Int, currencySymbol: String,
      caret: AmountCaret, calculator: AmountCalculatorState,
      onAmountChange: (String) -> Unit,
      showQuickAmounts: Boolean, keyHeight: Dp = DefaultKeyHeight,
  )
  @Composable internal fun calculatorExpressionText(calculator: AmountCalculatorState, symbols: DecimalFormatSymbols): String?  // formatted or null when inactive
  @Composable internal fun calculatorErrorText(calculator: AmountCalculatorState): String?  // divide-by-zero string or null
  ```
  Make `DefaultKeyHeight` `internal`.
- Strings (en / ru): `calculator_open` Calculator / Калькулятор; `calculator_close` Close calculator / Закрыть калькулятор; `calculator_error_divide_by_zero` Can't divide by zero / Делить на ноль нельзя; `calculator_key_plus` Plus / Плюс; `calculator_key_minus` Minus / Минус; `calculator_key_times` Multiply / Умножить; `calculator_key_divide` Divide / Разделить; `calculator_key_open` Open parenthesis / Открыть скобку; `calculator_key_close` Close parenthesis / Закрыть скобку; `calculator_key_percent` Percent of / Процент от; `calculator_key_equals` Equals / Равно.

- [ ] **Step 1: Generalise `KeypadKey`** so one key renders a digit, the decimal, ⌫, or an operator glyph (label `÷ × − + ( ) % =`, `colorScheme.primary`, `contentDescription` from the strings above). `onClear` long-press stays on ⌫ only. No second key implementation.
- [ ] **Step 2: `NumberPad(calculator = true)`** lays out `PAD_KEYS` in rows of 5 with the same `keyHeight` and spacing; `=` disabled (38% alpha glyph) when `!equalsEnabled`.
- [ ] **Step 3: `QuickAmountRow` and `EditorAmount` parameters** as above; defaults keep current call sites unchanged.
- [ ] **Step 4: `AmountEntryPad`**: the quick-amount row is always shown (it carries the calculator pill); the +10/+25/+50 pills only when `showQuickAmounts && !calculator.active`; in calculator mode the clear pill shows while the expression is non-empty and calls `onAmountChange(calculator.clear())`. Calculator pill toggles: inactive → `calculator.open(amountText)`; active → `calculator.close()?.let(onAmountChange)`. Pad keys: calculator mode → `calculator.key(it, scale)?.let(onAmountChange)`; normal → `caret.applyKey(...)` as today. Long-press ⌫ in calculator mode → `onAmountChange(calculator.clear())`. `BackHandler(enabled = calculator.active) { calculator.close()?.let(onAmountChange) }`. Pad switch uses `Crossfade` with `FinoraMotion.fade()` (snap under `rememberReduceMotion()`). Haptic `KeyboardTap` on pill toggle.
- [ ] **Step 5: Preview** — light + dark `@Preview` of `AmountEntryPad` in calculator mode (expression `100%(10+10)`) at the bottom of `AmountEntryPad.kt`, using `PreviewTheme` like other previews in the package.
- [ ] **Step 6: Build** `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` — Expected: BUILD SUCCESSFUL, all tests pass (includes the design-system rule tests).
- [ ] **Step 7: Commit** — `git commit -m "Add calculator pad and shared amount entry pad"`

---

### Task 4: Expense / Income (create editor and edit overlay)

**Files:**
- Modify: `ui/operations/TransactionEditScreen.kt` (`ExpenseIncomeEditorContent` at ~:160, `ExpenseIncomeAmount`, `ExpenseIncomeKeypad`)
- Modify: `ui/operations/EditorShelf.kt` (`EditorScaffold`)
- Modify: `ui/operations/EditOverlay.kt` (~:262-269)

**Interfaces:**
- Consumes: `rememberAmountCalculator`, `AmountEntryPad`, `calculatorExpressionText`, `calculatorErrorText`.
- Produces: `EditorScaffold(..., ctaEnabled: Boolean = true, onBeforeNext: () -> Unit = {})` — Next calls `onBeforeNext()` then `onStageChange(DETAILS)`. `ExpenseIncomeAmount(..., calculator: AmountCalculatorState)` and `ExpenseIncomeKeypad(..., calculator: AmountCalculatorState)`.

- [ ] **Step 1:** Next to each `rememberAmountCaret(state.amountText)` add `val calculator = rememberAmountCalculator()`; pass to amount and keypad blocks.
- [ ] **Step 2:** `ExpenseIncomeAmount`: error = `calculatorErrorText(calculator) ?: expenseIncomeAmountError(state)`; `EditorAmount(expression = calculatorExpressionText(calculator, symbols), caret = caret.takeUnless { calculator.active })`.
- [ ] **Step 3:** `ExpenseIncomeKeypad` body becomes one `AmountEntryPad(state.amountText, currency.scale, currency.symbol, caret, calculator, onAmountChange, layout.showQuickAmounts, layout.keyHeight)`.
- [ ] **Step 4:** Create editor: `EditorScaffold(ctaEnabled = !calculator.hasError, onBeforeNext = { calculator.close() })`. Overlay: `ctaEnabled = state.canSave && !calculator.hasError`, `onCta = { calculator.close(); controller.save() }`.
- [ ] **Step 5:** `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` — PASS. Manual on emulator: `(120+45)×2` → amount 330, Next → shelf shows 330; edit an existing expense, open calculator, Back → calculator closes, overlay stays on keypad with the live amount; Back again → existing cancel behaviour; `10÷0` → error, Save/Next disabled.
- [ ] **Step 6: Commit** — `git commit -m "Wire calculator into expense and income editors"`

---

### Task 5: Transfer (both sides, create and overlay)

**Files:**
- Modify: `ui/operations/TransferForm.kt` (~:131-140, `TransferAmount`, `TransferKeypad`)
- Modify: `ui/operations/EditOverlay.kt` (~:322-331)

**Interfaces:**
- Consumes: Task 3 + `EditorScaffold` params from Task 4.
- Produces: `TransferAmount(..., calculator)`, `TransferKeypad(..., calculator)`.

- [ ] **Step 1:** `val calculator = rememberAmountCalculator(target)` next to the caret (one per side, fresh on side switch — the old side's amount is already live).
- [ ] **Step 2:** `TransferAmount`: error = `calculatorErrorText(calculator) ?: activeError`; expression line and caret as in Task 4. The side-switch pill's onClick calls `calculator.close()?.let(onActiveChange)` before `onTargetChange`.
- [ ] **Step 3:** `TransferKeypad` body → `AmountEntryPad(activeText, activeCurrency.scale, activeCurrency.symbol, caret, calculator, onActiveChange, layout.showQuickAmounts, layout.keyHeight)`.
- [ ] **Step 4:** CTA: create `EditorScaffold(ctaEnabled = !calculator.hasError, onBeforeNext = { calculator.close() })`; overlay `ctaEnabled = state.canSave && !calculator.hasError`, `onCta = { calculator.close(); controller.save() }`.
- [ ] **Step 5:** Build + tests PASS. Manual: same-currency transfer `300÷3` → 100; cross-currency: linked "They receive" follows while typing; switch to received side, `50%10` → 5 received; switch back keeps both amounts.
- [ ] **Step 6: Commit** — `git commit -m "Wire calculator into transfer editor"`

---

### Task 6: Recurring form

**Files:**
- Modify: `ui/recurring/RecurringFormComponents.kt` (`FormAmountSection` ~:55-100)
- Modify: `ui/recurring/RecurringEditScreen.kt` (~:200-222)

**Interfaces:**
- Consumes: Task 3.
- Produces: `FormAmountSection(..., calculator: AmountCalculatorState)` — state hoisted to the screen so the CTA can see `hasError`.

- [ ] **Step 1:** In `RecurringEditScreen` create `val calculator = rememberAmountCalculator()`; `FormCtaBar(enabled = cta is RecurringCta.Ready && !calculator.hasError, onClick = { calculator.close(); callbacks.onSave() })`.
- [ ] **Step 2:** `FormAmountSection`: error = `calculatorErrorText(calculator) ?: errorText`; `EditorAmount(expression = ..., caret = caret.takeUnless { calculator.active })`; replace `QuickAmountRow` + `NumberPad` with `AmountEntryPad(amountText, currencyScale, currencySymbol, caret, calculator, onAmountChange, showQuickAmounts = true)`.
- [ ] **Step 3:** Build + tests PASS. Manual: recurring expense, `100%20` → 20, scroll and edit name with calculator open, Save → schedule saved with 20; Back with calculator open closes only the calculator.
- [ ] **Step 4: Commit** — `git commit -m "Wire calculator into recurring form"`

---

### Task 7: Small screens, docs, final check

**Files:**
- Modify: `ui/operations/AmountEntryPad.kt` (only if the check below fails)
- Modify: `docs/ui-design-system.md`

- [ ] **Step 1: Small-screen check.** Emulator 360×640, 3-button nav, editor with `layout.showQuickAmounts == false`: the row with only the calculator pill must leave Next fully visible in both pads. If it does not, on `!showQuickAmounts` render the calculator pill next to the account pill instead (add `calculatorPill: @Composable () -> Unit` slot usage in `ExpenseIncomeAmount` / `TransferAmount`), and re-check.
- [ ] **Step 2: Long expression check.** Type 30+ keys: expression line shows its end; amount shrinks, nothing overlaps.
- [ ] **Step 3: Docs.** In `docs/ui-design-system.md`: `AppIcons.Calculator` in the icons note; a paragraph next to the `AmountKeypad` / `EditorShelf` mention (§ around line 171) describing `AmountEntryPad`, the calculator pill placement, the 4×5 pad, operator colour, `%` semantics, live result, CTA disabled on divide-by-zero, Back closes calculator first.
- [ ] **Step 4:** `./gradlew :app:testDebugUnitTest :app:lintDebug` — Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** — `git commit -m "Document amount calculator"`
