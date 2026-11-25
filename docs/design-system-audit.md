# UI overhaul audit (2026-11-25)

This replaces the 2026-11-21 design-system audit. It merges three sources into one plan:

1. the open issues in `issues/CATEGORIZED.md` (UI bugs, UI improvements, and UI-adjacent logic
   bugs),
2. `docs/ui-design-system.md` (the rules),
3. the current code (re-checked on 2026-11-25; line numbers will drift).

Paths under `ui/` and `designsystem/` are relative to `app/src/main/java/com/yehor/finora/`.

Status: audit only. No code changes until a plan and spec are written from this document. The one
exception already made is the Russian «метка» → «тег» string rename (D9).

---

## 0. What we want to achieve

- **Every screen built from `designsystem/` only.** No plain M3 `AlertDialog`, `ModalBottomSheet`,
  `ListItem`, `IconButton`, `OutlinedButton`, `Button`, `Card`, `TopAppBar`, `HorizontalDivider`,
  `DatePicker` or `TimePicker` in `ui/`.
- **DRY.** When a composable is always called with the same theme values or arguments, it becomes
  one
  Finora component with those values baked in. Screens pass only content and callbacks.
- **The open UI issues are closed** as a side effect of the above, not one by one.
- **`ui-design-system.md` matches the code**, and `DesignSystemBoundaryTest` enforces what the doc
  claims.

Done means: the issues listed in section 3 are closed, the boundary test bans the M3 components
above in
`ui/`, every new component is in `ComponentCatalog.kt` (light + dark), and the doc is updated.

---

## 1. Decisions (decided 2026-11-25)

| #  | Question                                                                                                                              | Decision                                                                                                                                     | Affects                 |
|----|---------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------|-------------------------|
| D1 | Dialogs: the doc says "dialogs only for destructive confirmation", but many of the 16 `AlertDialog`s confirm non-destructive actions. | Keep dialogs for any confirm; relax the doc. One `FinoraAlert` with a `destructive` flag.                                                    | C1                      |
| D2 | Divider colour: `outlineVariant @ 50%` (10 sites) or `hairline()` (doc rule, 5 sites).                                                | `hairline()` everywhere.                                                                                                                     | C2                      |
| D3 | Date and time pickers: restyle M3 or build our own.                                                                                   | Our own pickers, in sheets. See D3 below.                                                                                                    | C9, #35 #48 #51 #61 #66 |
| D4 | "All accounts" semantics: empty set = all (today) or explicit full set.                                                               | Explicit full set, so one account can be unticked (#60). Store the **excluded** accounts, so accounts created later are included by default. | #60 #75                 |
| D5 | Speed dial: should Expense stay the highlighted (primary) item? (#30)                                                                 | Keep: Expense is the main job (doc §1.1). Close #30 as intended.                                                                             | #30                     |
| D6 | Nav bar labels on inactive tabs (#44).                                                                                                | Small `labelSmall` under every icon; active pill unchanged.                                                                                  | `FinoraNavBar`          |
| D7 | Connected card slices with 4dp inner corners (3 copies).                                                                              | Add to the design system as `GroupedCard` slices (`SliceShape(first, last)`).                                                                | C12                     |
| D8 | Screen margin: 18dp or 20dp (both used).                                                                                              | 20dp as `FinoraSpacing.screen`.                                                                                                              | spacing tokens          |
| D9 | Russian word for "tag".                                                                                                               | «Тег» everywhere, never «метка» (strings renamed 2026-11-25).                                                                                | `values-ru/strings.xml` |

### D3. Date and time pickers

Build our own pickers. The M3 `DatePicker`, `DateRangePicker` and `TimePicker` are no longer used in
`ui/` (`DesignSystemBoundaryTest` bans them). Reasons: M3 shows one-letter weekday names in Russian
(#48), its month navigation is weak, and its clock dial does not fit the app (#61).

Three components in `designsystem/component/`, all shown inside `FinoraSheet` (no dialogs: choosing
happens in sheets):

1. **`TimeWheel`: 24-hour time drum (Xiaomi style).**
    - Two snapping wheels, hours 00-23 and minutes 00-59. No AM/PM, no clock dial.
    - Built on the existing wheel in `RangeWheelsSheet` (snap, haptic tick per step, faded edges).
      First extract the private `Wheel` (`sheet/RangeWheelsSheet.kt:233`) into a shared
      `designsystem/component/input/Wheel.kt`.
    - Replaces `TimeSelectDialog` (`ui/common/DateTimePickerDialog.kt:245-275`). It is the only time
      picker in the app, so "all clocks" means this one component.

2. **`MonthWheels`: coarse period picker.** The existing `RangeWheelsSheet` (FROM / TO month +
   year),
   used for the Home and Statistics period.
    - New: an **"Exact dates"** text action (RU: «Точные даты») switches the sheet to
      `CalendarPicker`
      in range mode, prefilled with the current range (first day of FROM to last day of TO).

3. **`CalendarPicker`: our own calendar.** Used for every exact day or day range. Two modes:
    - `CalendarMode.Single`: transaction date, account opening date, recurring start date.
    - `CalendarMode.Range`: Transactions date filter, Statistics custom range, CSV export (one range
      instead of the two separate From/To `DateField`s).

   ```
    ‹     November 2026 ▾     ›
   Mo Tu We Th Fr Sa Su
                       1
    2  3  4  5  6  7  8
    9 [10 ━━━━━━━━━━ 14] 15
   ```

    - **Header:** `AppIcons.Previous` / `AppIcons.Next` as `RoundIconButton`s step one month; a
      horizontal swipe on the grid does the same. The month title with `AppIcons.Dropdown` opens the
      month grid.
    - **Month grid:** replaces the day grid in the same sheet. Year with Previous/Next arrows on
      top,
      12 months below in a 3 x 4 grid. Tapping a month returns to the day grid on that month.
    - **Weekday row:** two-letter names from the locale (RU: Пн Вт Ср Чт Пт Сб Вс; EN: Mo Tu ...);
      first day of week from the locale. Fixes #48.
    - **Selection:** single mode: one tap selects. Range mode: first tap = start, second tap = end;
      a
      tap before the start restarts the range. Start/end days are mint fills (`primaryContainer` +
      `finance.onMint`); days in between get a continuous `primary` tint band, visible in both
      themes (fixes #51). Today has a `primary` ring.
    - **Limits:** `minDate` / `maxDate`. Out-of-range days and months stay visible, dimmed to 38%,
      not selectable. Transaction date: max = today. Recurring start: no max.
    - **Footer:** `PrimaryButton` confirm; in range mode it shows the day count ("14 days"), like
      the month-count chip in `RangeWheelsSheet`.
    - Grid logic (weeks of a month, range state, limits) is pure Kotlin in `CalendarLogic.kt` with
      unit tests, same pattern as `RangeWheelsLogic.kt`.

4. **Date + time sheet (transaction editor):** `CalendarPicker` (single) on top, `TimeWheel` below,
   one confirm button. Replaces `DateTimePickerDialog`.

Icons: only existing `AppIcons` glyphs (`Previous`, `Next`, `Dropdown`, `Calendar`, `Time`).

Motion: month change slides horizontally, the month grid crossfades, both with a reduce-motion
fallback (`snap()` / fade). Haptic tick on wheel steps and on range end selection.

Call sites to migrate (verified 2026-11-25):

- `SingleDateDialog` (`ui/common/DatePickerDialogs.kt`): `AccountEditScreen.kt:443`,
  `RecurringFormComponents.kt:155`, `DateTimePickers.kt:70`.
- `DateTimePickerDialog`: `DateTimePickers.kt:137` (transaction date + time).
- `DateRangePickerDialog`: `StatisticsHeader.kt:281`, `AnalyticsComponents.kt:290`,
  `TransactionsFilters.kt:418`.
- CSV export: `TransactionFilterSheet.kt:245, 252` (two `DateField`s → one range).
- After migration delete `DatePickerDialogs.kt`, `DateRangePickerDialog.kt`,
  `DateTimePickerDialog.kt`.

Closes #35, #48, #51, #61, #66.

---

## 2. Component work (DRY)

### 2.1 Fix existing components first (these are bugs)

| Component                                                         | Problem (verified)                                                                                                                                                                                                                               | Fix                                                                                                                                                                                                                                                                                             | Issues             |
|-------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------|
| `FilterPill` (`designsystem/component/input/FilterPill.kt:51-53`) | `clip(PillShape)` + `clickable(indication)` sit on the outer 48dp box, so the ripple is a 48dp blob larger than the visible ~32dp pill. Active state also draws a `primary @ 40%` `BorderStroke`, which the doc's soft-chip style does not have. | Keep the 48dp `clickable(indication = null)` on the outer box and draw `Modifier.indication(interaction, ripple())` on the inner pill (same as `SegmentedPill.kt:91-98`). Drop the active border. Add optional `trailingIcon` (dropdown chevron) and `leadingIcon`. Fixed visual height (32dp). | #10, #11, #79, #80 |
| `RoundIconButton` (`button/RoundIconButton.kt:37-43`)             | Same: ripple clipped to the 48dp circle, visual is 40dp.                                                                                                                                                                                         | Ripple on the inner 40dp circle.                                                                                                                                                                                                                                                                | #9 class           |
| `SmallPill` (`ui/operations/EditFormComponents.kt:342-364`)       | Same: ripple on the 48dp box around a 32dp pill. Used for the +/- sign toggle.                                                                                                                                                                   | Replace with the fixed `FilterPill` or move into `designsystem/` as `SmallPill` with the inner-ripple fix.                                                                                                                                                                                      | #9                 |
| `FinoraNavBar` (`navigation/FinoraNavBar.kt:103-120`)             | Label shown only on the active tab.                                                                                                                                                                                                              | Per D6.                                                                                                                                                                                                                                                                                         | #44                |
| `GroupedCard`                                                     | No `color`; `RecurringCard` (`ui/recurring/RecurringUi.kt:36-46`) exists only to pass `errorContainer`.                                                                                                                                          | Add `color: Color = surfaceContainer`. Delete `RecurringCard`.                                                                                                                                                                                                                                  | -                  |
| `RoundIcon`                                                       | Fixed 16% tint; ~10 hand-made circles exist for neutral or other alphas.                                                                                                                                                                         | Add `container: Color = tint.copy(alpha = 0.16f)` and `shape` (circle default, 12dp rounded square for account tiles).                                                                                                                                                                          | -                  |
| `SegmentedPill`                                                   | Statistics uses a hand-built underline tab strip instead (`ui/analytics/StatisticsHeader.kt:111-175`, `Row` without `fillMaxWidth`, tabs not weighted).                                                                                          | Replace `StatsTabs` with `SegmentedPill` (4 equal segments), or give `StatsTabs` `fillMaxWidth` + `weight(1f)`. Recommend `SegmentedPill`: it also matches the Week/Month/Year control under it.                                                                                                | #42, #76, #40      |
| `AmountText`                                                      | Fine. But the recurring list row renders the amount with plain `Text(AmountStyle)` (`ui/recurring/RecurringScreen.kt:271`), so cents are full size.                                                                                              | Use `AmountText(..., animate = false)` there.                                                                                                                                                                                                                                                   | #20                |
| `FinoraSheet`                                                     | Uses `ModalBottomSheet` default motion, not `FinoraMotion.sheet` (doc §5).                                                                                                                                                                       | Pass the sheet spec, or reword the doc.                                                                                                                                                                                                                                                         | -                  |

### 2.2 New shared components

Ranked by copies removed. Every one goes in `designsystem/component/…`, takes `modifier`, reads
colours
only from the theme, and gets a catalog entry.

| #   | Component (proposed signature)                                                                                                                    | Replaces (current sites)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          | Issues                  |
|-----|---------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------|
| C1  | `FinoraAlert(title, text, confirmLabel, onConfirm, onDismiss, dismissLabel = cancel, destructive = false, modifier)` built on `FinoraDialogFrame` | 16 `AlertDialog`s, 14 of them with M3 defaults: `ui/accounts/AccountDetailScreen.kt:325, 363`; `ui/categories/CategoriesScreens.kt:341`; `ui/operations/TransactionEditScreen.kt:266, 296, 314`; `ui/operations/TransferForm.kt:272, 292, 315`; `ui/recurring/RecurringDetailScreen.kt:451, 464, 486, 507, 520`; `ui/tags/TagsScreen.kt:535`. Template: private `RecurringAlert` (`ui/recurring/RecurringEditScreen.kt:490`). Also removes the 17 copy-pasted `TextButton { Text(action_cancel) }`.                                                                                               | #19 needs it            |
| C2  | `FinoraDivider(modifier, startInset = 0.dp)`                                                                                                      | ~16: `HorizontalDivider(outlineVariant@50%)` at `AccountDetailScreen.kt:311`, `AccountsScreen.kt:233`, `CategoriesScreens.kt:196`, `DataContent.kt:169`, `RestoreDialogs.kt:331`, `RecurringDetailScreen.kt:268, 347`, `RecurringScreen.kt:234`, `SettingsScreen.kt:214`, `TagsScreen.kt:217`; plain `HorizontalDivider()` at `AccountAnalyticsScreen.kt:129, 159, 167`, `AnalyticsComponents.kt:410`; hand-made hairlines `TransactionsFilters.kt:144` and `AccountsScreen.kt:232` (both private `RowDivider`), `EditFormComponents.kt:437`, `TransactionsList.kt:367`, `StatisticsTags.kt:304`. | -                       |
| C3  | `FinoraBadge(text, modifier, color = onSurfaceVariant, container = surfaceContainerHighest, icon = null)` + `tinted(color)` variant               | ~9 pill badges with 4+ different paddings: `AccountComponents.kt:49` (`AccountPill`), `CategoryComponents.kt:40`, `EntityPickers.kt:121`, `TransactionRow.kt:187` (`TagChip`, name also clashes with `TagComponents.kt:48`), `SettingsScreen.kt:218`, `RecurringUi.kt:74`, `AnalyticsSections.kt:230`, "Restore" pills `AccountsScreen.kt:386`, `RestoreDialogs.kt:284`                                                                                                                                                                                                                           | -                       |
| C4  | `SelectableRow(title, selected, onClick, control = Check/Radio/TriState/None, icon, subtitle, enabled, modifier)` on top of `ListRow`             | ~15: `Checkbox(onCheckedChange = null)` at `AnalyticsComponents.kt:408, 420`, `StatisticsHeader.kt:353, 361`, `CategoryFilterSheet.kt:254, 307`, `TagFilterSheet.kt:179`, `TransactionFilterSheet.kt:389, 428 (TriState), 430`; `RadioButton(onClick = null)` at `AnalyticsComponents.kt:276`, `CategoriesScreens.kt:501`, `TransactionsFilters.kt:101, 434`; `ListItem` at `AnalyticsComponents.kt:270, 399, 412`, `TransactionFilterSheet.kt:387, 421`. A disabled row must still accept a tap that explains why (#45).                                                                         | #45, #49, #60, #75      |
| C5  | `SheetHeader(title, trailing = null)` (title with `heading()` + optional Done/Clear)                                                              | `FilterSheetComponents.kt:45`, `TransactionsFilters.kt:132`, `AnalyticsComponents.kt:381-396`, bare titles in `SettingsScreen.kt:300-311, 389`, `TagsScreen.kt:442`. Trailing slot keeps a fixed size whether or not "Clear" shows.                                                                                                                                                                                                                                                                                                                                                               | #47                     |
| C6  | `SearchField(query, onQueryChange, placeholder, modifier)` (pill, `surfaceContainer`, hairline, search icon, clear button as `RoundIconButton`)   | `TransactionsFilters.kt:155`, `FilterSheetComponents.kt:71` (`FilterSearchField`, also used by `TagComponents.kt:129`), `TagsScreen.kt:239` (own `TextFieldDefaults.colors` at :254), `SettingsScreen.kt:314`                                                                                                                                                                                                                                                                                                                                                                                     | #62                     |
| C7  | `EmptyState(icon, title, body, actionLabel = null, onAction = null, modifier)`                                                                    | `AccountComponents.kt:62` (also uses plain `Button` :108), `CategoriesScreens.kt:221`, `TransactionsList.kt:390`, `RecurringScreen.kt:195`, `TagsScreen.kt:291, 312`, `DashboardScreen.kt:351`                                                                                                                                                                                                                                                                                                                                                                                                    | #67 (empty tag list)    |
| C8  | `StatusBanner(text, tone = Info/Warning/Error, icon, action = null, modifier)`                                                                    | `AccountDetailScreen.kt:220-235`, `AccountAnalyticsScreen.kt:92` (`Card`), `RecurringScreen.kt:177`, `RecurringDetailScreen.kt:412`                                                                                                                                                                                                                                                                                                                                                                                                                                                               | -                       |
| C9  | `TimeWheel`, `CalendarPicker(mode = Single/Range)`, `MonthWheels` (existing `RangeWheelsSheet` + "Exact dates" switch), shared `Wheel`. See D3.   | `DatePickerDialogs.kt`, `DateRangePickerDialog.kt`, `DateTimePickerDialog.kt`, `DateTimePickers.kt:42-75`, CSV From/To fields                                                                                                                                                                                                                                                                                                                                                                                                                                                                     | #35, #48, #51, #61, #66 |
| C10 | `CurrencyPickerSheet(selected, onSelect)` with a "most used" section                                                                              | `SettingsScreen.kt:300` and `AccountEditScreen.kt:393`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | #70 later               |
| C11 | `FinoraDialogFrame(content)` (28dp, `surfaceContainer`, hairline)                                                                                 | `RestoreDialogs.kt:61-91`, `CategoriesScreens.kt:559`, and the date dialogs (gone after C9)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       | -                       |
| C12 | `GroupedCard` slices: `sliceShape(index, count)`                                                                                                  | `CategoryComponents.kt:19-35`, `FilterSheetComponents.kt:37-41`, `TransactionsList.kt:175-190`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | -                       |
| C13 | `TopBar(title, onBack, actions)` (extend `OrganizeTopBar`)                                                                                        | `TopAppBar` + `IconButton` at `AccountDetailScreen.kt:121-135`, `AccountAnalyticsScreen.kt:68-75`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                 | #64                     |
| C14 | `TextAction(label, onClick)` (pill-shaped `TextButton`, `primary` text)                                                                           | ~12 non-dialog `TextButton`s: `DashboardScreen.kt:392`, `AccountDetailScreen.kt:235, 284`, `AccountAnalyticsScreen.kt:177`, `AnalyticsComponents.kt:396`, `CategoriesScreens.kt:416`, `ExpenseIncomeDetails.kt:73`, `FilterSheetComponents.kt:56`, `TransactionFilterSheet.kt:261, 292, 367`, `EditFormComponents.kt:725`, `RecurringUi.kt:67`                                                                                                                                                                                                                                                    | -                       |
| C15 | `SecondaryButton` (outlined pill with `hairline()`)                                                                                               | `OutlinedButton` at `RecurringDetailScreen.kt:441`, `RestoreDialogs.kt:258`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       | -                       |
| C16 | `ActionTile(icon, label, onClick)`                                                                                                                | `MoreSheet.kt:82`, `RecurringDetailScreen.kt:203` (different radii today)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         | -                       |
| C17 | `SwitchRow(title, checked, onCheckedChange, subtitle)`                                                                                            | `StatisticsHeader.kt:342`, `EditFormComponents.kt:772`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | -                       |

Not worth a component (checked): `Text` style + colour combos (most common pair repeats only 7
times), text
field / checkbox / switch `colors =` blocks (none are repeated; they use theme defaults). Add
`FinoraSpacing`
tokens instead (`screen` 20, `card` 16, `row` 14) after D8.

### 2.3 Press feedback everywhere

`pressScale` is used in `ui/` only at `DashboardScreen.kt:267`. Once C3/C4/C14/C16 and the fixed
`FilterPill` are in, most tappable chips get it for free. The remaining hand-made `clickable`s to
move onto a
component (or add `pressScale`): `HomeHeader.kt:148, 214`, `AnalyticsComponents.kt:231, 341`,
`AnalyticsSections.kt:211, 282, 466`, `StatisticsHeader.kt:221`, `StatisticsTagRanking.kt:194`,
`StatisticsTags.kt:279`, `TagsScreen.kt:273`, `EditFormComponents.kt:305, 349, 386, 579`,
`Pickers.kt:138, 237, 268`,
`MoreSheet.kt:88`, `RecurringDetailScreen.kt:210, 394`, `RecurringScreen.kt:316`,
`AccountsScreen.kt:312, 381, 424`,
`TransactionRow.kt:94` (high traffic), `CategoryFilterSheet.kt:249, 300`, `TagFilterSheet.kt:141`,
`DetailsAmountHeader.kt:66`, `TagComponents.kt:70`.

---

## 3. Open issues mapped to work

Grouped by shared cause. "C#" refers to section 2.2.

### 3.1 Filters (Transactions, Statistics, CSV export)

| #      | Problem (verified in code unless marked)                                                                                                                                                            | Fix                                                                                                                                             |
|--------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------|
| 79, 80 | Three chip recipes in one row: `FilterPill`, custom `AccountSelector` (`AnalyticsComponents.kt:317-352`, 36dp min height, `BorderStroke`), Clear-all pill. "Все" is taller and wider than the rest. | All chips are `FilterPill` with fixed height; accounts chip first with a dropdown `trailingIcon`. `AccountSelector` sheet → `FinoraSheet` + C4. |
| 10, 11 | Ripple larger than the pill.                                                                                                                                                                        | `FilterPill` fix (2.1).                                                                                                                         |
| 46     | "Применить фильтры" in the amount sheet: with mixed currencies `onApply` forces `amount = null` (`TransactionFilterSheet.kt:297-300`), so nothing changes.                                          | Disable the "Сумма" pill and section when `scopeCurrency == null`; a hint under the row explains why (same as #45).                             |
| 45     | Disabled sort options (`TransactionsFilters.kt:88-131`, alpha .38) give no feedback on tap.                                                                                                         | C4 `enabled = false` shows the reason as a hint under the row (decided; no snackbar).                                                           |
| 47     | Category sheet jumps on first selection: header gains a "Clear" button and tabs gain a "· N" suffix (`CategoryFilterSheet.kt:119-144`, `FilterSheetComponents.kt:45-59`). Unverified on device.     | C5 with a fixed trailing slot; tab label width constant.                                                                                        |
| 49     | Child category rows look disabled (`CategoryFilterSheet.kt:277-330`: darker surface, smaller icon, no affordance).                                                                                  | C4 + C12 child rows at full contrast with an indent line.                                                                                       |
| 62     | Tag search is a raw M3 `TextField`.                                                                                                                                                                 | C6.                                                                                                                                             |
| 67     | CSV export "Теги" section renders a label with an empty chip row (`TransactionFilterSheet.kt:227-240`). Whether the tag list is empty or not loaded is unverified (`CsvExportViewModel.kt:66-73`).  | Check the tag flow; show C7 inline when there are no tags.                                                                                      |
| 77     | Sort glyph (`AppIcons.kt:91`, Material `Sort`).                                                                                                                                                     | Swap glyph in `AppIcons` (one place; also used in `TagsScreen.kt:281, 376`).                                                                    |
| 35     | Transactions date filter uses presets + M3 range dialog; Home/Statistics use `RangeWheelsSheet`. Note: the screenshot shows the date+time dialog.                                                   | One range flow (C9).                                                                                                                            |

### 3.2 Statistics

| #      | Problem                                                                                                                                                                    | Fix                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
|--------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 42, 76 | Top tabs are a content-sized `Row` (`StatisticsHeader.kt:116-124`); the Week/Month/Year control below is full width. #42 and #76 are the same issue.                       | `SegmentedPill` or weighted tabs (2.1).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                 |
| 40     | Page feels off: tabs vs segmented control mismatch, chart card, category list.                                                                                             | Mostly solved by #42/#76; re-check after.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| 60     | "Все счета" clears the selection (empty = all), so you cannot exclude one account (`StatisticsHeader.kt:349-355`, `AnalyticsComponents.kt:407`).                           | D4.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| 75     | "Все счета" row has an empty 36dp `Box` as icon (`StatisticsHeader.kt:351`).                                                                                               | `RoundIcon(AppIcons.Account)` via C4.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| 55     | "Все > Health" breadcrumb and "Напрямую в «Health»" row (`AnalyticsSections.kt:82`, `CrumbChip` :466) are confusing.                                                       | Redesign approved 2026-11-25; mockup `docs/mockups/category-drilldown.html` (B, C). (1) `CrumbChip` breadcrumb → a «‹ Все категории» back pill (at depth > 1 it names the parent) plus a category header: icon, name, share of all expenses, operation count, readable `AmountText` total. (2) The direct row is titled «Без подкатегории» with subtitle «N операций · прямо в %1$s» and the category's own muted icon instead of the dashed one; the category name stays out of the title so it never truncates. (3) Subcategories with zero in the period fold into one row «Ещё N без расходов». (4) `ListRow` titles wrap to 2 lines instead of ellipsis. Open: when everything is direct, show an explanation + «Показать операции» (C) or open the transactions without drilling. |
| 22     | "No tag" is shown as a breakdown row (`StatisticsTags.kt:404-420`).                                                                                                        | Decided: hide it completely (drop the `id == null` line in `tagBreakdown`). Shares are not recomputed and need not add up to 100%: a transaction can carry several tags, so the tag view is approximate.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| 56     | Under a category drill, "By tag" shows every tag of the category's transactions, not only the selected tag. Unverified whether this is a bug or intended.                  | Decided: in an opened category the by-tag section lists all tags of that category's transactions, titled "Tags in this category" (RU «Теги в этой категории»). Category → tag already opens the filtered transaction list, so nothing else changes.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| 64     | Account statistics screen (`AccountAnalyticsScreen.kt:68-171`) is all plain M3: `Scaffold`, `TopAppBar`, `IconButton`, `Card`, `HorizontalDivider`, flat label/value list. | Rebuild with C13, C8, `GroupedCard` + `ListRow` + `AmountText`, `SectionHeader`.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 44     | Nav icons without labels.                                                                                                                                                  | D6.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |

### 3.3 Editors (transaction, transfer, recurring, account)

| #              | Problem                                                                                                                                                                        | Fix                                                         |
|----------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------|
| 9              | Ripple on the +/- sign pill larger than the pill (`EditFormComponents.kt:342-364`, used at `AccountEditScreen.kt:317`).                                                        | `SmallPill` fix (2.1).                                      |
| 36             | Kind ("Доход") shown twice: tab pill and header label (`DetailsAmountHeader.kt:51`, `EditOverlay.kt:216`).                                                                     | Remove the header label; keep the tab (decided).            |
| 37             | New recurring schedule form does not look like the transaction editor (own `FormKindTabs`, own header: `RecurringFormComponents.kt:42-48`, `RecurringEditScreen.kt:165, 178`). | Reuse the transaction editor's kind tabs and header shell.  |
| 31             | Transfer shows the first registry currency (AED) when no account is picked (`TransferForm.kt:78-79`, `CurrencyRegistry.all.first()`).                                          | Logic: fall back to the default display currency (decided). |
| 34             | With one account it is not preselected (`TransactionRepository.kt:142` `latestAccountId()` is null with no transactions).                                                      | Logic: fall back to the only active account.                |
| 30             | Expense is highlighted in the speed dial (`TransactionsScreen.kt:126`, `primary = true`).                                                                                      | Intended (D5). Close the issue.                             |
| 61, 48, 51, 66 | Stock M3 date/time pickers.                                                                                                                                                    | C9.                                                         |
| 19             | No confirm before discarding unsaved changes on swipe down.                                                                                                                    | Feature; uses C1.                                           |
| 20             | Recurring list amount without small cents (`RecurringScreen.kt:271`).                                                                                                          | `AmountText` (2.1).                                         |

### 3.4 Not in this overhaul

New features (#12, #13, #14, #21/#43, #23, #26, #41, #50, #54, #68, #69, #70, #71, #72), performance
(#16,
#25), chores (#17, #73, #74) and docs (#39, #82). #70 gets easier after C10, #19 after C1.

---

## 4. Design-system doc and test fixes

Still open from the previous audit (all re-checked 2026-11-25):

- **Missing from the doc:** `DetailsSheet` / `SheetScrim` (`sheet/DetailsSheet.kt:54, 133`);
  `FinoraSnackbar` in the §2 `display/` row; `TrendBars`, `BalanceLine`
  (`chart/Charts.kt:160, 217`);
  `FinoraShapes` (`theme/Shape.kt:14`); `KeypadNumStyle`, `AmountStyle` (`theme/Type.kt:72, 75`);
  `shellSnackbarBottom` = 144dp with a FAB bound (`ui/navigation/ShellFab.kt:33`); all new
  components
  from section 2.
- **Wrong in the doc:**
    - §7 "the amount display is a polite live region": only `EditFormComponents.kt:226` has one.
      Reword.
    - §5 "sheets use `FinoraMotion.sheet`": only `EditorShelf.kt:102` does. Fix `FinoraSheet` or
      reword.
    - §2 "enforced by `DesignSystemBoundaryTest`": the test checks imports, `Color(0x` and old dirs
      only. **Extend it** to fail on the M3 components banned in section 0 (allow-list
      `designsystem/`).
    - §3 "fixed Obsidian schemes": `Theme.kt:32-34` still has a dynamic-colour branch. Remove it or
      document it.
    - §2/§1.6 "every component has light and dark previews": it is one gallery preview per theme
      (`ComponentCatalog.kt:389, 393`). Reword.
- **§4 table rows:** `DonutChart` full signature (`Charts.kt:53`); `AddFab` `onToggle`, `label`;
  `WaveChart` `label`, `live` (`WaveChart.kt:117, 122`); `AmountText` `modifier`; `BindShellFab` is
  also
  used by Recurring (`RecurringScreen.kt:96`).
- **Catalog:** add `FinoraSheet`, `RangeWheelsSheet`, `DonutChart`, `TrendBars`, `BalanceLine`.

Fixed since 2026-11-21: swatch check mark uses `finance.inkOn` (`Pickers.kt:284`); Settings section
titles
use `SectionHeader`.

Other leftovers:

- `ModalBottomSheet` bypassing `FinoraSheet`: `AnalyticsComponents.kt:259` (`PeriodSelector`),
  `:381`
  (`AccountSelector`).
- Plain `Button`: `AccountComponents.kt:108` → `PrimaryButton`; `CategoriesScreens.kt:357` →
  `PrimaryButton(destructive = true, fillWidth = false)`.
- `IconButton` → `RoundIconButton`: `AnalyticsComponents.kt:223, 250`,
  `CategoriesScreens.kt:283, 292`,
  `EntityPickers.kt:219`, `CategoryFilterSheet.kt:334`, `TagsScreen.kt:248, 360`; trailing-icon
  slots go
  away with C6.
- `RoundedCornerShape(50)` / `CircleShape` on pills → `PillShape`: `AccountComponents.kt:55`,
  `CategoryComponents.kt:46`, `CategoryFilterSheet.kt:359`, `AnalyticsComponents.kt:218`,
  `TransactionsFilters.kt:162, 175`, `FilterSheetComponents.kt:89`, `SettingsScreen.kt:332`.
- Hand-made cards → `GroupedCard`: `HomeChartPager.kt:88`, `RecurringDetailScreen.kt:210`,
  `RestoreDialogs.kt:83` (`RestoreCard`), `AccountsScreen.kt:416`, `AccountDetailScreen.kt:392`,
  `AccountComponents.kt:72`.
- Hand-made section titles → `SectionHeader`: `AnalyticsSections.kt:187`, `RecurringUi.kt:50`,
  `HomeHeader.kt:175`, `TransactionsList.kt:223` (`DayHeader`; keep if smaller on purpose).
- Duplicate names: `AmountText` in `AnalyticsComponents.kt:158` → rename `CellAmount`; `AccountPill`
  in
  `AccountComponents.kt:49` (becomes C3) vs `EditFormComponents.kt:294` (rename
  `AccountSelectorPill`);
  `RowDivider` ×2 and `TagChip` ×2 disappear with C2/C3.
- Motion: move the duplicated editor specs (`EditorShelf.kt:123-137`, `EditOverlay.kt:330-350`) into
  `FinoraMotion`; replace ad-hoc `tween`/`spring` at `AnalyticsSections.kt:159, 371`,
  `StatisticsTagRanking.kt:237`, `StatisticsTrendCard.kt:158`, `StatisticsHeader.kt:154`,
  `HomeChartPager.kt:228`, `AmountKeypad.kt:303`, `AccountsScreen.kt:457`. All already have a
  reduce-motion fallback.

---

## 5. Order of work

Each phase is one PR: implement (Sonnet), review against this doc and `ui-design-system.md` (Opus),
unit
tests + `DesignSystemBoundaryTest` green, light/dark previews checked.

1. **Foundation fixes** (2.1): `FilterPill`, `RoundIconButton`, `SmallPill` ripple;
   `GroupedCard.color`,
   `RoundIcon.container/shape`; spacing tokens. Closes #9, #10, #11, #20.
2. **Basic components**: C1 `FinoraAlert` + C11 frame, C2 `FinoraDivider`, C3 `FinoraBadge`,
   C14 `TextAction`, C15 `SecondaryButton`. Migrate every call site. Extend the boundary test to ban
   `AlertDialog`, `HorizontalDivider`, `OutlinedButton`, `Button(`.
3. **Lists and sheets**: C4 `SelectableRow`, C5 `SheetHeader`, C6 `SearchField`, C7 `EmptyState`,
   C12 slices; move `PeriodSelector`/`AccountSelector` to `FinoraSheet`. Ban `ListItem`,
   `ModalBottomSheet`, `Checkbox`/`RadioButton` outside `designsystem/`. Closes #45, #47, #49, #62,
   #67, #75.
4. **Filters redesign**: one chip row, accounts chip first, D4 all-accounts, amount filter guard.
   Closes #46, #60, #77, #79, #80.
5. **Statistics**: tabs, account statistics screen (C8, C13), nav labels, No-tag logic, drill-down
   (mockup approved). Closes #22, #40, #42, #44, #55, #56, #64, #76.
6. **Date and time** (C9): own calendar and time wheel; one range flow everywhere. Closes #35, #48,
   #51, #61, #66. Ban `DatePicker`, `TimePicker` in `ui/`.
7. **Editors**: #31, #34, #36, #37, then #19 on top of C1. Close #30 (D5).
8. **Doc sync** (section 4) and catalog entries. Closes #24.

---

## 6. Still open (resolve while writing the plan and spec)

- **#55, all expenses directly in the category:** show screen C of the mockup (an explanation and
  «Показать операции») or open the transactions without drilling in.
- **#47:** the cause (header and tab label width change with the selection count) is read from the
  code; confirm on a device.
- **#67:** find out whether the CSV export tag list is empty or not loaded
  (`CsvExportViewModel.kt:66-73`).
- **Order of phases:** section 5 is a proposal. Phases 1-3 (components) block the rest; 4-7 can be
  reordered.
