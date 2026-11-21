# Design-system audit (2026-11-21)

Two checks:

1. Does `docs/ui-design-system.md` match the code in
   `app/src/main/java/com/yehor/finora/designsystem/`?
2. Does `ui/` use the design system, or does it re-implement parts of it?

Nothing has been fixed yet. Line numbers are from 2026-11-21 and will drift. Paths under `ui/` and
`designsystem/` are relative to `app/src/main/java/com/yehor/finora/`.

Suggested order of work:

1. Fix the doc (part A) and add the missing catalog entries (A.5).
2. Move `RecurringAlert` into the design system and add a shared `HairlineDivider` (C.1, C.2). Then
   move the dialogs and dividers over to them.
3. Replace the plain M3 components listed in B.1-B.3.
4. Extract the empty state, search field, badge pill and currency picker (C.3-C.6).

Open question: the doc says "dialogs only for destructive confirmation", but several of the 16+
dialogs in C.1 confirm actions that are not destructive. Either keep the rule and turn those dialogs
into sheets or inline UI, or relax the rule in the doc.

---

## A. `ui-design-system.md` vs code

Correct today:

- All color hex values (`theme/Color.kt`, `theme/FinanceColors.kt`), the hairline, grain alphas and
  fonts.
- The names `FinoraMotion.press`, `.sheet`, `.bouncy`, `CHART_DRAW_MS`, `rememberReduceMotion` and
  `pressScale`.
- `ShellFabClearance` = 72dp and `shellSnackbarBottom` = 76dp when no FAB is bound.
- The rows for PrimaryButton, RoundIconButton, SegmentedPill, FilterPill, ListRow, RoundIcon,
  SectionHeader, FinoraNavBar, FinoraSheet, FinoraSnackbar, RangeWheelsSheet and SplitBar.

### A.1 Missing from the doc

- `designsystem/component/sheet/DetailsSheet.kt`:
  `DetailsSheet(onDismiss, handleLabel, maxHeight, scroll, header, footer, modifier, content)` (:54)
  and `SheetScrim(onClick, modifier)` (:133). Neither is in the §2 package map or the §4 table.
- `designsystem/component/display/FinoraSnackbar.kt`: missing from the §2 package-map row for
  `component/display/`. It is in the §4 table.
- `chart/Charts.kt`: `TrendBars(bars, color, description, modifier, onBarClick, showLabels)` (:160)
  and `BalanceLine(values, color, description, modifier)` (:217).
- `theme/Shape.kt`: `FinoraShapes` (:14) and its scale (extraSmall 8, small 16,
  medium/large/extraLarge 24).
- `theme/Type.kt`: `KeypadNumStyle` (:72, grotesk 26/32 Medium) and `AmountStyle` (:75, grotesk
  16/22 SemiBold).
- `shellSnackbarBottom` when a FAB is bound: 84 + 52 + 8 = 144dp (`ui/navigation/ShellFab.kt:34`).
- Public helpers that are not mentioned (low priority):
    - `GroupedCardShape`
    - `AddFabBottomOffsetDp`, `AddFabHeightDp`
    - `SpeedDialItem`, `NavBarItem`
    - `WavePoint`, `CubicSegment`, `WaveLayout`
    - `RangeValidity`
    - `IconSize`, `IconEntry`, `IconGroup`
    - `grainPixels`

### A.2 Wrong in the doc

- **§7 "The amount display is a polite live region."** `AmountText` has no semantics. The only
  polite live region in the app is `ui/operations/EditFormComponents.kt:213` (the editor amount).
  Decide whether `AmountText` should get one, or reword the doc.
- **§5 "Sheets: slide up ... (`FinoraMotion.sheet`, 350ms)."** Only
  `ui/operations/EditorShelf.kt:102` uses `FinoraMotion.sheet`. `FinoraSheet` uses the
  `ModalBottomSheet` defaults, and `DetailsSheet` uses the default `animateTo`
  (`DetailsSheet.kt:99`).
- **§2 "enforced by `DesignSystemBoundaryTest`".** The test
  (`app/src/test/.../designsystem/DesignSystemBoundaryTest.kt`) only checks that `designsystem/` has
  no `ui.`/`data.`/ViewModel imports, that `ui/` has no `Color(0x`, and that the old theme/chart
  directories are gone. The catalog, `modifier`, naming and strings rules are not enforced. Either
  reword the doc or extend the test.
- **§3 Theme:** "uses the fixed Obsidian schemes". `theme/Theme.kt:25-27` switches to dynamic color
  when `dynamicColor = true`.
- **§3 intro:** "the `DESIGN.md` set verbatim". There is no `DESIGN.md` at the repo root; the file
  is `docs/stitch_finora_personal_finance_app/finora/DESIGN.md`. Give the path.

### A.3 Wrong or incomplete rows in the §4 table

- "Donut" should be
  `DonutChart(slices, description, modifier, diameter, strokeWidth, selectedIndex, onSliceClick, center)`
  (`chart/Charts.kt:53`).
- `AddFab` is missing the required `onToggle` and `label` (`navigation/AddFab.kt:74-79`).
- `WaveChart` is missing the required `label: (Int) -> String` (:112) and `live: Boolean = true` (:
  117).
- `AmountText` is missing `modifier` (`display/AmountText.kt:28-34`).
- `BindShellFab` is also used by Recurring (`ui/recurring/RecurringScreen.kt:96`), not only
  Transactions and Accounts.

### A.4 Catalog rule wording

§2 says every component has light and dark previews. In practice there is one light and one dark
`@Preview` for the whole gallery (`catalog/ComponentCatalog.kt`). Reword the rule to match.

### A.5 Missing from `ComponentCatalog.kt`

- `FinoraSheet` (`sheet/FinoraSheet.kt:21`)
- `RangeWheelsSheet` (`sheet/RangeWheelsSheet.kt:68`). The catalog shows only the internal
  `RangeWheelsContent`.
- `DonutChart`, `TrendBars`, `BalanceLine` (`chart/Charts.kt`)
- `FinoraSnackbarHost` (OK to skip; it is the stateful wrapper, and the stateless `FinoraSnackbar`
  is in the catalog)

---

## B. Design-system usage in `ui/`

Clean today:

- No `Color(0x...)`.
- No `androidx.compose.material.icons` imports.
- Every snackbar goes through `FinoraSnackbarHost`.
- Every `Brush.*Gradient` uses `grainyBackground`.
- No `FilterChip`, `AssistChip`, `SegmentedButton`, `TabRow`, `NavigationBar` or
  `FloatingActionButton`.

### B.1 Plain M3 components that have a Finora replacement (high confidence)

| Where                                                                 | Now                                                                                                      | Should be                                                                  |
|-----------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------|
| `ui/analytics/AnalyticsComponents.kt:246` (`PeriodSelector`)          | `ModalBottomSheet` + `ListItem` + `RadioButton`                                                          | `FinoraSheet` + `GroupedCard`/`ListRow`                                    |
| `ui/analytics/AnalyticsComponents.kt:359` (`AccountSelector`)         | `ModalBottomSheet` + `ListItem` + `Checkbox` + `HorizontalDivider`                                       | the same; `ui/analytics/StatisticsHeader.kt:287-345` already does it right |
| `ui/operations/TransactionFilterSheet.kt:382, 416`                    | `ListItem`                                                                                               | `ListRow`                                                                  |
| `ui/analytics/AccountAnalyticsScreen.kt:68-167`                       | the whole screen: `Scaffold`, `TopAppBar`, `IconButton`, `Card(secondaryContainer)`, `HorizontalDivider` | `OrganizeTopBar`, `RoundIconButton`, `GroupedCard`, an archived banner     |
| `ui/accounts/AccountDetailScreen.kt:121-135` (`AccountDetailLoading`) | `TopAppBar` + `IconButton`                                                                               | the same back button as the loaded screen (`RoundIconButton`, :176)        |
| `ui/accounts/AccountComponents.kt:103` (`AccountsEmptyState`)         | `Button`                                                                                                 | `PrimaryButton`                                                            |
| `ui/categories/CategoriesScreens.kt:357`                              | `Button` with error colors                                                                               | `PrimaryButton(destructive = true, fillWidth = false)`                     |
| `ui/common/Pickers.kt:270`                                            | `tint = Color.White` on the swatch check mark                                                            | a theme token readable on all 28 palette colors                            |

`IconButton` → `RoundIconButton`:

- `ui/analytics/AnalyticsComponents.kt:214, 237`
- `ui/categories/CategoriesScreens.kt:283, 292`
- `ui/common/EntityPickers.kt:219`
- `ui/operations/CategoryFilterSheet.kt:334`
- `ui/tags/TagsScreen.kt:248, 360`
- In TextField `trailingIcon` slots (lower priority): `ui/settings/SettingsScreen.kt:324`,
  `ui/operations/FilterSheetComponents.kt:84`, `ui/operations/TransactionsFilters.kt:160`

`OutlinedButton` (medium confidence; the design system has no secondary button yet):

- `ui/recurring/RecurringDetailScreen.kt:441`
- `ui/data/RestoreDialogs.kt:258-261` (also uses a hand-made `BorderStroke` instead of `hairline()`)

### B.2 Hand-made shapes, borders and cards

- `RoundedCornerShape(50)` → `PillShape`:
    - `ui/accounts/AccountComponents.kt:54`
    - `ui/categories/CategoryComponents.kt:46`
    - `ui/operations/CategoryFilterSheet.kt:359`
- `CircleShape` on pill-shaped surfaces → `PillShape`:
    - `ui/analytics/AnalyticsComponents.kt:209`
    - `ui/operations/TransactionsFilters.kt:155, 168`
    - `ui/operations/FilterSheetComponents.kt:89`
    - `ui/settings/SettingsScreen.kt:332`
- `BorderStroke` instead of `hairline()`: `ui/analytics/AnalyticsComponents.kt:333`. This is a
  `primary @ 40%` outline on the active selector, but the soft-chip style has no outline.
  `ui/common/Pickers.kt:228` is a 2dp selection ring, which is fine.
- Hand-made cards (clip + `surfaceContainer` + hairline) → `GroupedCard`:
    - `ui/analytics/HomeChartPager.kt:86-88`
    - `ui/recurring/RecurringUi.kt:36-46` (`RecurringCard`; differs only in `color`, used with
      `errorContainer` at `RecurringDetailScreen.kt:418` and `RecurringScreen.kt:178`).
      `GroupedCard` may need a `color` parameter.
    - `ui/recurring/RecurringDetailScreen.kt:210-214`
    - `ui/data/RestoreDialogs.kt:86-90` (`RestoreCard`)
    - `ui/accounts/AccountsScreen.kt:416-422` (20dp)
- Connected card slices with small 4dp inner corners, implemented three times. This style is not in
  the design system; decide whether to add it or drop it.
    - `ui/categories/CategoryComponents.kt:17-36`
    - `ui/operations/FilterSheetComponents.kt:34-41` (`filterGroupShape`)
    - `ui/operations/TransactionsList.kt:176-216` (may be needed for paging)
- Hand-made tinted icon circles instead of `RoundIcon` (medium/low):
    - `ui/common/Pickers.kt:66-70` (`IconBadge`, 18%)
    - `ui/operations/TagFilterSheet.kt:146`
    - `ui/accounts/AccountComponents.kt:79-88`
    - `ui/recurring/RecurringUi.kt:100`
    - `ui/accounts/AccountsScreen.kt:319`
    - Neutral discs: `ui/operations/EditFormComponents.kt:373`,
      `ui/operations/CategoryFilterSheet.kt:256`, `ui/common/TransactionRow.kt:179`
- Hand-made section titles instead of `SectionHeader` (medium; some are bigger on purpose):
    - `ui/analytics/AnalyticsSections.kt:186`
    - `ui/recurring/RecurringUi.kt:50`
    - `ui/accounts/AccountsScreen.kt:249-252`
    - `ui/analytics/StatisticsHeader.kt:365-372`
    - `ui/analytics/HomeHeader.kt:160-166`
    - `ui/operations/TransactionsList.kt:223` (`DayHeader`)
    - `ui/settings/SettingsScreen.kt` (~120)

### B.3 Motion

- Ad-hoc `tween`/`spring` instead of `FinoraMotion` (the doc says "do not invent ad-hoc durations"):
    - `ui/analytics/AnalyticsSections.kt:158, 361-362`
    - `ui/analytics/StatisticsTagRanking.kt:196`
    - `ui/analytics/StatisticsTrendCard.kt:157`
    - `ui/analytics/StatisticsHeader.kt:144`
    - `ui/analytics/HomeChartPager.kt:227`
    - `ui/operations/AmountKeypad.kt:161`
    - `ui/operations/EditorShelf.kt:123-137` and `ui/operations/EditOverlay.kt:320-335`. These are
      the same set of specs, duplicated; move them into `FinoraMotion`.
    - `ui/accounts/AccountsScreen.kt:457-458` (default expand/shrink)
    - `ui/navigation/NavTransitions.kt:21` (`tween(700)`; documented as intentional)
- Reduce motion: every animation found has a fallback. `NavTransitions.kt` ignores the animator
  scale, but it is a crossfade, which the doc allows.
- Missing `pressScale` on tappable pills and tiles (only `DashboardScreen` uses it in `ui/`):
    - `ui/analytics/HomeHeader.kt:~137`
    - `ui/analytics/AnalyticsComponents.kt:~205, 324`
    - `ui/analytics/AnalyticsSections.kt:451`
    - `ui/tags/TagsScreen.kt:271`
    - `ui/operations/EditFormComponents.kt:229, 283`
    - `ui/common/Pickers.kt` (swatches)
    - `ui/navigation/MoreSheet.kt:83`
    - `ui/recurring/RecurringDetailScreen.kt:210`
    - `ui/accounts/AccountsScreen.kt:416`

### B.4 Duplicate names

- `AmountText` is defined twice: `designsystem/component/display/AmountText.kt` and
  `ui/analytics/AnalyticsComponents.kt:150` (`AmountText(cell: Cell?, ...)`, with no split/roll
  behavior). Rename the second.
- `AccountPill` is defined twice: `ui/accounts/AccountComponents.kt:46` (badge) and
  `ui/operations/EditFormComponents.kt:223` (selector).

### B.5 Hand-made versions of existing components (medium)

- Filter or selector chips that copy `FilterPill`. `FilterPill` has no trailing dropdown icon;
  adding one would cover these:
    - `ui/analytics/HomeHeader.kt:137-150`
    - `ui/analytics/AnalyticsComponents.kt:324-340`
    - `ui/tags/TagsScreen.kt:271-277`
    - `ui/operations/EditFormComponents.kt:229-233, 283-286`
    - `ui/analytics/AnalyticsSections.kt:451-466` (`CrumbChip`, the soft-chip style)
- Soft-chip pills that bypass `FilterPill` (low): `ui/operations/CategoryFilterSheet.kt:356-362`
  (`ScopePill`), `ui/data/RestoreDialogs.kt:~295` (`BackedUpChip`).
- `ui/analytics/StatisticsHeader.kt:120-160`: a hand-built underlined tab strip that does the same
  job as `SegmentedPill`.
- Icon button with a label underneath: `ui/analytics/DashboardScreen.kt:225-260` (quick actions) and
  `ui/accounts/AccountComponents.kt:145` (`AccountRoundAction`).

---

## C. Candidates for new shared components

| #    | Component                                                       | Copies                                                                                                                                                                                                                                                                                                                                                           | Notes                                                                                                                                                                                                                                                                                     |
|------|-----------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| C.1  | **Confirm dialog** (`FinoraAlert`)                              | 16+ M3 `AlertDialog`s: `ui/accounts/AccountDetailScreen.kt:325, 363`; `ui/operations/TransactionEditScreen.kt:254, 284, 302`; `ui/operations/TransferForm.kt:258, 278, 301`; `ui/recurring/RecurringDetailScreen.kt:451, 464, 486, 507, 520`; `ui/tags/TagsScreen.kt:535`; `ui/categories/CategoriesScreens.kt:341`                                              | The styled version already exists as the private `RecurringAlert` (`ui/recurring/RecurringEditScreen.kt:490`): 28dp corners, `surfaceContainer`, `PrimaryButton` confirm, `TextButton(PillShape)` dismiss. Move it to `designsystem/component/`. Delete dialogs use `destructive = true`. |
| C.2  | **`HairlineDivider(startInset)`**                               | 9: `ui/accounts/AccountsScreen.kt:232`, `ui/recurring/RecurringDetailScreen.kt:268, 347`, `ui/recurring/RecurringScreen.kt:234`, `ui/tags/TagsScreen.kt:217`, `ui/categories/CategoriesScreens.kt:196`, `ui/settings/SettingsScreen.kt:213`, `ui/data/DataContent.kt:167`, `ui/operations/TransactionsFilters.kt:143`, `ui/operations/EditFormComponents.kt:364` | 5 of them use `outlineVariant @ 50%` instead of `hairline()`.                                                                                                                                                                                                                             |
| C.3  | **Empty state** (icon, title, body, actionLabel, onAction)      | 6: `ui/accounts/AccountComponents.kt:61`, `ui/operations/TransactionsList.kt:386`, `ui/recurring/RecurringScreen.kt:195`, `ui/tags/TagsScreen.kt:312` (+ `NoResults` :291), `ui/categories/CategoriesScreens.kt:221`, `ui/analytics/DashboardScreen.kt:351`                                                                                                      |                                                                                                                                                                                                                                                                                           |
| C.4  | **Search field**                                                | 4: `ui/operations/TransactionsFilters.kt:150`, `ui/operations/FilterSheetComponents.kt:68`, `ui/tags/TagsScreen.kt:232`, `ui/settings/SettingsScreen.kt:314`                                                                                                                                                                                                     | Base it on `FilterSearchField`.                                                                                                                                                                                                                                                           |
| C.5  | **Badge pill** (labelSmall in a `surfaceContainerHighest` pill) | 7: `ui/accounts/AccountComponents.kt:46`, `ui/categories/CategoryComponents.kt:40`, `ui/settings/SettingsScreen.kt:218`, `ui/common/EntityPickers.kt:122`, `ui/recurring/RecurringUi.kt:72`, `ui/analytics/AnalyticsSections.kt:222` (tinted), `ui/common/TransactionRow.kt:190-193`                                                                             |                                                                                                                                                                                                                                                                                           |
| C.6  | **Currency picker sheet**                                       | 2: `ui/settings/SettingsScreen.kt:300-380`, `ui/accounts/AccountEditScreen.kt:396-420`                                                                                                                                                                                                                                                                           | Same search, filter and rows.                                                                                                                                                                                                                                                             |
| C.7  | **Dialog frame** (28dp `surfaceContainer`)                      | 5: `ui/data/RestoreDialogs.kt:61-91`, `ui/common/DateRangePickerDialog.kt:122-125`, `ui/common/DateTimePickerDialog.kt:115-118, 242-245`, `ui/common/DatePickerDialogs.kt:55-57`                                                                                                                                                                                 | Could share a surface with C.1.                                                                                                                                                                                                                                                           |
| C.8  | **Selectable row** (`ListRow` + check/radio)                    | ~6: `ui/operations/CategoryFilterSheet.kt:238-340`, `ui/operations/TagFilterSheet.kt:135`, `ui/operations/TransactionFilterSheet.kt:382-440`, `ui/categories/CategoriesScreens.kt:486`, `ui/operations/TransactionsFilters.kt:100, 427`, `ui/analytics/AnalyticsComponents.kt:255-394`                                                                           | `ui/analytics/StatisticsHeader.kt:316-345` already uses `ListRow`.                                                                                                                                                                                                                        |
| C.9  | **Sheet header** (title + Done/Clear)                           | 3: `ui/operations/FilterSheetComponents.kt:45`, `ui/analytics/AnalyticsComponents.kt:359-370`, `ui/operations/TransactionsFilters.kt:133`                                                                                                                                                                                                                        | Other sheets add a title by hand: `ui/settings/SettingsScreen.kt:311, 389`, `ui/tags/TagsScreen.kt:442`.                                                                                                                                                                                  |
| C.10 | **Status banner**                                               | 2: `ui/accounts/AccountDetailScreen.kt:220-235`, `ui/analytics/AccountAnalyticsScreen.kt:92`                                                                                                                                                                                                                                                                     |                                                                                                                                                                                                                                                                                           |
| C.11 | **Tile card** (icon + label)                                    | 2: `ui/navigation/MoreSheet.kt:80-100`, `ui/recurring/RecurringDetailScreen.kt:205-225`                                                                                                                                                                                                                                                                          |                                                                                                                                                                                                                                                                                           |
| C.12 | **Switch row**                                                  | 2: `ui/analytics/StatisticsHeader.kt:316-322`, `ui/operations/EditFormComponents.kt:689`                                                                                                                                                                                                                                                                         |                                                                                                                                                                                                                                                                                           |
| C.13 | **Top bar outliers**                                            | `ui/operations/TransactionsScreen.kt:266` (larger on purpose), `ui/analytics/StatisticsHeader.kt:89`, `ui/accounts/AccountDetailScreen.kt:176`                                                                                                                                                                                                                   | `OrganizeTopBar` is shared and has 8 users.                                                                                                                                                                                                                                               |

These are already single implementations, with nothing to do: `IconPicker`/`ColorPicker`
(`ui/common/Pickers.kt`) and `AmountKeypad`.
