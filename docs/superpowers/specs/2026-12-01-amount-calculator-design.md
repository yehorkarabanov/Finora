# Amount calculator: design

Date: 2026-12-01. Status: draft for approval.

## Intent

When entering an amount, the user sometimes has to compute it first: add up several items, double something,
split by three, take 20% of a sum. Today that means leaving the app for a calculator and retyping the result.
The goal is a calculator mode built into the amount keypad: type an expression, press `=`, the result becomes
the amount. It must look and feel like the rest of the editor (docs/ui-design-system.md), not a bolted-on
calculator widget.

## Goals

- A calculator button on every amount keypad: Expense, Income, Transfer (both the sent amount and the
  separately entered "They receive" amount), the edit overlay of an existing transaction, and the recurring
  payment form.
- Operators `+ − × ÷`, parentheses, and `%`.
- `%` is a binary "percent of" operator: `A % B = A × B / 100`. `100 % 20 = 20`. Either side may be a number or
  a parenthesised expression: `(80 + 20) % 20 = 20`, `100 % (10 + 10) = 20`.
- One key (`=`) evaluates and puts the result into the amount.

## Non-goals

- No other percent modes (no "`100 + 20%` = 120", no bare `20%` = 0.2).
- No unary minus or negative numbers, no memory keys, no history, no scientific functions.
- No change to how amounts are stored, validated or saved: the calculator only produces amount text.

## Anti-goals

- The normal (non-calculator) keypad must not get slower or more cluttered. Calculator keys show only after
  the button is pressed.
- The calculator must never push the Next CTA off screen or change the keypad height (no layout jump).
- A typo in an expression must never be saved silently as a wrong amount.

## Constraints

- Keypad code: `ui/operations/AmountKeypad.kt` (`AmountKeypad` pure rules, `AmountCaret`, `NumberPad`,
  `KeypadKey`). Used by `ExpenseIncomeKeypad` (TransactionEditScreen.kt), `TransferKeypad` (TransferForm.kt), both
  also reached through `EditOverlay.kt`, and `FormAmountSection` (ui/recurring/RecurringFormComponents.kt).
- Screen heights: `editorLayoutFor` (EditorShelf.kt) gives key heights 58/52/48dp; below 600dp the quick-amount
  row is hidden so Next fits on 360×640.
- Design system: icons only through `AppIcons` (Material Icons Outlined, `material-icons-extended`), pills via
  `SmallPill`, digits in `KeypadNumStyle`, strings in `values/` and `values-ru/`, haptics and press motion as on
  the existing keys, reduce-motion fallbacks. Follow CLAUDE.md: reuse components, extract new ones when DRY
  demands, update docs/ui-design-system.md.

## Approaches considered

- **A. Calculator mode in place of the keypad (chosen by the user).** The button switches the keypad to a calculator pad on the
  same screen; the amount area shows the expression and the live result; `=` writes the result and returns to the
  normal pad. Account pill and transfer side switch stay visible. Cost: more keys in the same space.
- **B. Calculator in its own bottom sheet** with its own display and an "Insert" button. Clean separation, more
  room, but it covers the amount and account, stacks a sheet over the editor's own details shelf, and adds an
  open/close to every calculation. Rejected.
- **C. Operators always on the keypad, no button.** Rejected: the user asked for a button, and the everyday pad
  must stay as simple as it is.

## The design

### Entering and leaving calculator mode

- A calculator button: an icon-only `SmallPill` with `AppIcons.Calculator` (new entry,
  `Icons.Outlined.Calculate`) at the end of `QuickAmountRow`, after the +10/+25/+50 pills and the clear pill.
- Pressing it starts calculator mode with the expression seeded from the current amount (`45` → expression `45`,
  empty amount → empty expression), so "45, then + 30" works without retyping.
- `=` evaluates, writes the result to the amount and leaves calculator mode.
- **The result is live (builder's call, see below).** On every key press in calculator mode the evaluated result
  of the expression (of its longest valid prefix while incomplete) is written to the amount through the existing
  `onAmountChange` / `onSentChange` / `onReceivedChange`, as plain amount text. So the ViewModel's validation, the
  CTA's enabled state and label, the linked "They receive" conversion and the unsaved-changes guard all keep
  working unchanged, and `=` only formalises the result and closes the mode. A zero or negative result is written
  as "0" (negative text cannot be shown by the amount formatter) and the existing "must be positive" error shows.
- **While the expression has an error that has no amount** (division by zero), the amount is not updated and the
  keypad CTA (Next, or Save in the edit overlay; Save on the recurring form) is disabled with the calculator error
  shown under the amount. Nothing is ever saved from an expression that shows an error.
- Pressing the calculator button again closes calculator mode, keeping the live amount; if the expression has an
  error, the amount goes back to what it was before calculator mode started (the user sees it change).
- Next, switching the transfer side (sent ↔ received) and switching Expense/Income/Transfer close calculator mode
  and keep the live amount. Edit overlay Save: same, then saves.
- System Back while calculator mode is on (create editor, edit overlay, recurring form): first press only closes
  calculator mode, like the button. ✕ in the top bar is unchanged (it cancels/closes the editor as now; the edit
  overlay's `cancelAmount` snapshot restore still applies).
- Recurring form: calculator mode stays open while the user scrolls or taps other fields; the amount is already
  live, so nothing needs applying.
- Calculator mode state (on/off, expression, pre-calculator amount) survives rotation and process death like
  `AmountCaret` (`rememberSaveable`). For transfers it is per side, keyed like the caret.

### Calculator pad

Same height as the normal pad: 4 rows, 5 columns (each column still ≥ 48dp wide at 360dp screens).

```
 1   2   3   ÷   (
 4   5   6   ×   )
 7   8   9   −   %
 .   0   ⌫   +   =
```

- Same `KeypadKey` visuals (wash, press scale, `KeyboardTap` haptic, reduce-motion); `NumberPad` is generalised so
  both pads share one key implementation, not a copy.
- Operator, parenthesis, `%` and `=` glyphs are text in `KeypadNumStyle`, in `colorScheme.primary` so they read as
  a separate group; digits stay `onSurface`. ⌫ keeps `AppIcons.Backspace`. No new fills.
- The decimal key uses the locale separator as now. It is enabled in calculator mode even for zero-decimal
  currencies (so `1000 % 12.5` works); the result is rounded to the currency scale.
- Long-press ⌫ clears the whole expression (as it clears the amount now).
- Quick-amount pills (+10/+25/+50) are hidden in calculator mode; the row keeps the calculator button (and the
  clear pill while the expression is non-empty, clearing the expression).

### Display in calculator mode

- Above the big amount: the expression on one line, `bodyLarge`, `onSurfaceVariant`, numbers grouped and with the
  locale decimal separator like the amount, operators with thin spaces around them; when too long it keeps the end
  visible (clip from the start).
- The big amount (`EditorAmount`) shows the live result of the expression so far, with the usual sign and
  currency. While the expression is incomplete (trailing operator, open parenthesis) it shows the result of the
  longest valid prefix. The tap-to-place caret is not shown in calculator mode; editing happens only at the end.
- Errors use the existing error text slot under the amount: division by zero ("Can't divide by zero"), and the
  existing amount errors for a result that is zero/negative or out of range. While a division-by-zero error shows,
  `=` and the keypad CTA are disabled.

### Input rules (pure, unit-tested, like `AmountKeypad`)

A new pure object next to `AmountKeypad` (e.g. `AmountCalculator`) owns typing rules and evaluation:

- Tokens: numbers, `+ − × ÷ %`, `(`, `)`. Keys that would make the expression invalid are ignored (same spirit as
  `AmountKeypad.applyKey`), with these specifics:
  - An operator after another operator replaces it. An operator at the start or right after `(` is ignored.
  - `(` after a number or `)` inserts `× (`.
  - `)` only when there is an unclosed `(` and the last token is a number or `)`.
  - A digit right after `)` inserts `×` first.
  - Each number: at most `AmountKeypad.MAX_INTEGER_DIGITS` integer digits, one separator, at most 4 fraction
    digits, no leading zeros (same rules as the amount).
- ⌫ removes the last character (an auto-inserted `×` goes with the token that triggered it).
- Evaluation: `BigDecimal`; precedence `× ÷ %` above `+ −`, all left-associative; `A % B = A × B / 100`;
  unclosed parentheses are closed automatically and a trailing operator is dropped when evaluating. Division uses
  enough precision (e.g. `MathContext.DECIMAL64`), and the final result is rounded to the currency scale with
  `RoundingMode.HALF_UP`, then written as plain amount text that `AmountParser` accepts.
- Examples to test: `100 % 20 = 20`; `(80 + 20) % 20 = 20`; `100 % (10 + 10) = 20`; `200 + 100 % 20 = 220`;
  `(120 + 45) × 2 = 330`; `100 ÷ 3 = 33.33` (scale 2); `10 ÷ 0` → error; `5 −` → `5`; `(2 + 3` → `5`;
  `2(3)` typed as `2`,`(`,`3` → `2 × (3)` = 6.

### Strings (en + ru)

Calculator button description ("Calculator" / "Калькулятор"), divide-by-zero error, and accessible names for the
operator keys (plus, minus, multiply, divide, open/close parenthesis, percent of, equals).

### Docs and catalog

- `AppIcons.Calculator` added.
- docs/ui-design-system.md: the editor/keypad section gets the calculator mode (button placement, pad layout,
  operator colour, behaviour on Next / side switch). `NumberPad` stays a feature composition in `ui/operations/`
  (the recurring form already imports it from there), so no catalog entry unless it moves to `designsystem/`.

### Reuse rule (user's instruction)

DRY over workarounds: when a piece is needed in more than one place (the generalised keypad key/pad, the
calculator state holder, the expression line), make it a proper component instead of copying or special-casing.
If it is reused across features, move it to `designsystem/component/` with a catalog entry (light + dark) and a
row in docs/ui-design-system.md.

## Left to the builder

- Exact composable split (state holder class, how `NumberPad` takes its key set), file names.
- Animation when switching pads (a quick crossfade with the existing `FinoraMotion.fade()` / reduce-motion snap
  is the expectation).
- Whether the calculator button fits on screens under 600dp, where the quick-amount row is hidden today: show the
  row with only the calculator (and clear) pill if Next still fits at 360×640 with 3-button nav; otherwise put the
  icon-only pill next to the account pill on those screens. Verify on a small emulator.
- Previews: light/dark `@Preview` of the editor in calculator mode.
