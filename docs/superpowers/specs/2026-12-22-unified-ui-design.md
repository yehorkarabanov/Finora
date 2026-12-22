# Unified UI: size and type scales, missing components, accessibility

Issues: #94 (raw Material components), #95 (tiny text, content descriptions), and leftovers of #96 (jumping amount
block, already closed). Size: project, delivered as **one PR**
from `feat/unified-ui`.

Items marked *(my call)* were not decided by the owner; they are proposals to check while reading.

## Intent

The owner wants one UI: no random constants and no one-off designs, except where they are really necessary. Values live
in shared token files and shared component files, so a new screen looks right by default. #106 did this for spacing,
radii and alpha. This change does it for sizes, text and the remaining hand-made elements, closes #94 and #95, and adds
a test that stops new random values.

## Goals

- Every size, text style and repeated element in `ui/` comes from `designsystem/`.
- No raw `DropdownMenu`, `TextField`, `OutlinedTextField`, `CircularProgressIndicator` or `BasicTextField` in `ui/`.
- No text below 11sp at font scale 1.0; text contrast at least 4.5:1 in both themes; main screens usable at 2.0x.
- A unit test fails when someone adds a raw size, text override, alpha or radius.
- In the editors, typing, errors, the calculator and switching sides never move the amount or the account pill.
- No deprecated API in `src/main`, except the documented touch-feedback setting in `Haptics.kt`.

## Non-goals and anti-goals

- No redesign: same layouts, colors, navigation and motion. Existing elements shift by a few dp at most, except for the
  changes listed under "What the user will see".
- No token for a number that is used once. A one-off stays a named constant next to its use, with a comment saying why.
- No schema, repository or view model changes. No new dependencies.

## Approaches

1. **One scale, snap to it, guard it with a test** (picked by the owner). Small visible shifts, and the inconsistency
   is really gone.
2. Name today's numbers without changing them. Nothing moves, but five icon sizes stay, now with names.
3. Only #94 and #95 as written. Fastest, but random sizes stay and come back.

## Current state (measured on `c10e95d`)

- 139 raw `dp` lines in `ui/`, 105 in `designsystem/` outside `theme/` and `catalog/`.
- Icon circles in rows are 34, 36, 38, 40 or 44dp. `ListRowIconInset` assumes 36dp, so dividers miss the title on rows
  that use any other size.
- Small caps labels use five letter spacings (0.2, 0.5, 1, 1.4, 1.5sp) and two weights. Some call `uppercase()` without
  the locale.
- Large amounts are 32, 34 or 40sp.
- `AmountText` draws decimals at 60% of the amount's size and 60% alpha: 9.6sp in list rows, at 2.5:1 to 4.4:1 in the
  light theme. #95 does not mention this, but it breaks its "no text below 11sp" criterion.
- Form hints (`onSurfaceVariant` at 60%) are about 3:1 in light and 4.4:1 in dark on cards.
- `DesignSystemBoundaryTest` guards colors, motion, icons and some M3 components. It does not check sizes, text,
  spacing, alpha or radii.

## 1. Tokens

### Sizes: new `theme/Size.kt`, `FinoraSize` *(values are my call)*

| Token | dp | Use for |
|---|---|---|
| `badgeSm` | 32 | icon circle of a nested row (third category level), account selector pill |
| `badge` | 36 | icon circle of every row and form field; `RoundIcon` / `IconBadge` default |
| `badgeLg` | 44 | icon circle of a header: dialogs, category drill-down, top category level |
| `badgeXl` | 64 | empty states and hero icons |
| `pill` | 32 | visible height of a pill or chip |
| `buttonSm` | 36 | visible height of `SoftButton` and `TextAction` |
| `button` | 52 | primary and secondary buttons |
| `touch` | 48 | minimum touch target and its placeholders |
| `row` | 64 | minimum height of a `ListRow`, built into it |
| `hairline` | 1 | lines and borders |
| `ring` | 2 | selection rings |

Mapping: 34, 38 and 40 become 36. Tag rows and `DetailRow` go from 44 to 36. The recurring detail header goes from 56 to
64. The category tree keeps 44/36/32, because the size shows the level. `ListRowIconInset` and `ShelfContentInset` are
both derived from `badge`, so dividers and notes line up everywhere. `IconBadge(size: Int)` and the other `Int` sizes
become `Dp`.

`IconSize` becomes `Tiny` 12 (inside badges), `Small` 16, `Medium` 20, `Default` 24. Glyphs of 14 and 18dp become 16.

### Text: `theme/Type.kt` *(values are my call)*

| Style | Spec | Replaces |
|---|---|---|
| `OverlineStyle` | Manrope 11/14 Bold, 1sp tracking | every small caps label, including day headers (12sp today) |
| `AmountHeroStyle` | Space Grotesk 40/48 | `HeroStyle`: Home, Statistics, account analytics |
| `headlineLarge` (exists) | Space Grotesk 32/40 | Accounts total (32) and account card balance (34) |
| `AmountStyle` (exists) | Space Grotesk 16/22 | money in rows |
| `AmountSmallStyle` | Space Grotesk 14/18 | `AmountStyle.copy(fontSize = 14.sp)`, account list balances |
| `titleLarge` (exists) | Space Grotesk 18/26 | Statistics section titles (16 Bold today) |
| `WordmarkStyle` | Space Grotesk 20/28 Bold, 0.5sp tracking | the "FINORA" wordmark on Home, unchanged |

`Overline(text, modifier, heading = false)` in `component/display/` does the locale-aware uppercasing in one place.
Emphasis inside a screen is `FontWeight.SemiBold` only; redundant overrides on styles that are already SemiBold go away.

### Amount decimals

Decimals and the small currency symbol keep the 60% size but never go below 11sp, and take the amount's full color. At
60% alpha no money color passes in light. The size alone still sets them apart. The symbol becomes part of `AmountText`, so the
three screens that shrink it by hand stop doing so. When the account analytics balance is too wide for
`AmountHeroStyle`, it drops to `headlineLarge` instead of a computed 75%.

### Alpha

`FinoraAlpha.MUTED` is no longer allowed on text. Hints use plain `onSurfaceVariant` (7.9:1), like `SearchField`.
Archived accounts, archived statistics and faded recurring rows keep `MUTED` on their icon, and their text becomes
`onSurfaceVariant`. The mint empty card body uses `onMint` at full strength.

## 2. Components

**New, from #94:**
- `FinoraMenu(expanded, onDismiss, items)` in `component/menu/`, with `MenuAction(label, icon, onClick, destructive)`.
  `FinoraShape.lg`, `surfaceContainerHigh`, hairline. Choosing an item closes the menu. Every item has an icon, and
  Delete is red everywhere; today only some menus do this. `MoreMenuButton(items)` is the "⋯" button plus the menu,
  which is what all six places build by hand.
- `FinoraTextField(value, onValueChange, label, error, ...)` in `component/input/`: boxed field, `FinoraShape.lg`,
  `surfaceContainerHigh`, no underline, error text below. For the amount range in the filter sheet and the tag name.
- `InlineTextField` in `component/input/`: the bare field with a hint used inside form rows. `FormTextRow`,
  `NoteShelfRow` and the recurring interval field use it, so `BasicTextField` leaves `ui/`. `NoteShelfRow` becomes a
  `FormTextRow`.
- `FinoraProgress(size = Default | Small)` in `component/display/`: 40dp with a 3dp stroke, or 16dp with 2dp.

**Hand-made elements that move to shared ones:**

| Today | Becomes |
|---|---|
| Home period chip, tag sort pill, category scope pill (28dp) | `FilterPill` with an icon; it gains `onClickLabel` |
| Outlined "Back up first" button in restore | `SecondaryButton` with a new `icon` slot |
| Figure under a caps label (Transactions summary, tag statistics) | one `LabeledFigure` in `component/display/` |
| `SettingsRow`, `DataActionRow`, More sheet rows | one `NavigationRow` in `component/list/` |
| `StatRow`'s own row layout | `ListRow` with the amount and share in `trailing` |
| Three tag icons ("#" in a circle, "#" in a square, tag glyph) | one `TagBadge` in `ui/common/` (tag glyph) |
| Header copied from `FinoraAlert` in restore dialogs | one shared dialog header |

`AccountSelectorPill`, the keypad, the color and icon swatches and the tab pager dots are single-use. They stay where
they are and take tokens where one fits.

## 3. Accessibility (#95)

- **Nav bar.** `MinLabelSize` and the shrinking go away; labels are always 11sp. At that size "Transactions" (72dp) and
  "Статистика" (65dp) do not fit the 61dp a tab has on a 412dp phone. So the nav bar gets its own short labels, screen
  titles stay as they are, and the 4dp side padding of an inactive label goes away.

  | | Home | Transactions | Accounts | Statistics |
  |---|---|---|---|---|
  | EN | Home | History | Accounts | Stats |
  | RU | Обзор | Операции | Счета | Отчёты |

  These fit from 360dp up. TalkBack still reads the full screen name. If a larger font scale makes any label too wide,
  all inactive tabs show only their icon, with the name as its description; nothing is cut off.
- **Charts.** `TrendBars` labels use `labelSmall`. No screen uses `TrendBars` or `DonutChart` today, only the catalog.
  They stay; removing them is a separate decision.
- **Content descriptions.** Review all 58 `contentDescription = null` plus the five `Icon(x, null)`. `null` stays only
  when a text or an accessible parent says the same. Icon-only actions get a string resource in EN and RU.
- **Contrast.** A unit test checks text colors against the surfaces they are used on, in both themes.
- **Font scale.** Dashboard, Transactions, Accounts, Statistics, the editor and Settings at 1.3x and 2.0x: nothing
  overlaps, actions stay reachable. Fixed heights around text become minimum heights.

## 4. Stable amount block (#96)

#106 fixed the reported case: `EditorAmount` reserves the calculator's expression line, in Expense, Income, Transfer and
the recurring form. Nothing tests it, and three other things still move the account pill in the same block:

| Cause | Where | Shift |
|---|---|---|
| The error line appears between the amount and the pill | all editors | 24-28dp |
| The "They receive" caption appears above the amount | Transfer, received side | 18dp |
| The amount's font steps down (56, 46, 38, 30sp) as digits are typed | all editors | 9-11dp per step |

Fix *(my call)*: one `AmountBlock` used by all four editors, with fixed slots.
- Line above the amount: the caption, or the expression while the calculator is open.
- Amount: always as tall as the layout's largest size; smaller text is centered in it.
- Line below the amount: the error. It is always reserved and replaces the gap that is there now.

An instrumented test compares the pill's position across empty, long amount, error, calculator and received side, for
each editor. The Statistics hero (its comparison pill appears only when there is a previous period) and the Home hero
(its "In / Out" pill appears once data loads) follow the same pattern; confirm on the emulator and reserve their line
too if the content below jumps.

## 5. Deprecated APIs

A full recompile on Compose 1.13.1 reports one deprecation in `src/main`: the three `BasicTextField(value,
onValueChange)` calls that `InlineTextField` replaces anyway. The new `InlineTextField` and `FinoraTextField`, and
`SearchField`, are built on `TextFieldState`. View models keep plain strings: one helper inside `component/input/` syncs
the state with the string, and has tests for typing, cursor position and outside resets *(my call)*.

`activity-compose` goes from 1.13.0 to 1.13.1, the only library behind its latest stable version. The comment in
`libs.versions.toml` that says Kotlin is held below 2.5 is removed, because Kotlin is already 2.5.0.

Not in this PR: the v2 Compose test rule, Room 3, and replacing `material-icons-extended` with Material Symbols.

## 6. Guard test

`DesignSystemBoundaryTest` gains checks over `ui/` and `designsystem/component/`:

- No `N.dp` or `N.sp` except `0.dp`. One exception: a top-level `val Name = N.dp` with a comment directly above it. This
  is how the keypad geometry, editor breakpoints, chart heights, gesture thresholds and column widths stay.
- No `letterSpacing`, `fontSize`, `fontFamily` or `fontFeatureSettings` in `ui/`, and no `FontWeight` other than
  `SemiBold`. The editor's auto-sizing amount is exempt by name.
- No alpha literal in `ui/` apart from 0f and 1f, and no `RoundedCornerShape(` outside `theme/` and `sliceShape`.
- `BANNED_M3` gains `DropdownMenu`, `DropdownMenuItem`, `TextField`, `OutlinedTextField`, `CircularProgressIndicator` and
  `LinearProgressIndicator`; `BasicTextField` is banned in `ui/`.
- `RETIRED_RECIPES` gains the names removed above.

`theme/`, `catalog/`, `chart/`, `gesture/`, `motion/`, `icon/` and preview code are exempt. The matchers get their own
tests, as the existing ones do.

## What the user will see

- Icons in lists and forms are the same size; dividers line up with titles.
- Decimals in amounts are slightly larger and no longer grey.
- Short nav bar labels at a readable size.
- All "⋯" menus look the same: icons on every item, red Delete.
- Clearer hints and archived rows; caps labels with one spacing.
- The amount and account pill stay still while typing, on errors and when switching sides of a transfer.

## Testing and verification

- JVM tests: the guard and its matchers, contrast, amount decimals floor.
- Instrumented tests, like the other components have: `FinoraMenu`, `FinoraTextField`, `FinoraProgress`, `FilterPill`
  label, `SecondaryButton` icon, nav bar at 360dp and at 2.0x, the amount block (section 4).
- Emulator screenshots before and after: main screens, light and dark, EN and RU, font scale 1.0, 1.3 and 2.0.
- CI green (unit and instrumented). The final TalkBack pass is done by the owner on a real phone; the semantics are
  covered by tests before that.

## Order of work inside the PR

Tokens → new components → move screens, one feature folder per commit → accessibility → guard test last, when it can
pass → docs. `docs/ui-design-system.md` (sections 2, 3, 4 and 7) and the component catalog are updated in the same PR.
The PR closes #94 and #95.

## Left to the builder

Names of one-off constants, exact component parameters, wording of the new content descriptions, and how `ListRow`
exposes the title color that `StatRow` and archived rows need.
