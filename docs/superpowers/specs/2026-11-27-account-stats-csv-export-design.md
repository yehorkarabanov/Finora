# Account statistics and CSV export redesign

Date: 2026-11-27. Status: draft for approval.
Mockup: `docs/mockups/account-stats-csv-export.html` (variant **B1** for the account, **A2** for export).
Rules: `docs/ui-design-system.md` (tokens, components, money rules). Nothing here overrides it.

## 1. Why

Two screens look worse than the rest of the app:

- **Statistics → Accounts → account** (`ui/analytics/AccountAnalyticsScreen.kt`; the same screen
  opens from Accounts → account → Statistics). It is one long column of label + number rows: a card
  holding only the initial balance, a 7–8 row figures card, a balance line, then a table that repeats
  every point of the line. Nothing stands out, and it doesn't answer the question you open it for:
  *why did this account's balance change?*
- **Transactions → Export to CSV** (`ui/data/CsvExportScreen.kt`). Filters are an unlabelled pile of
  chips that only shows what is set. With no filter you see an empty card, so you can't tell what
  the file will contain. The count, the notice, the button and the result are loose text lines.

Success: each screen reads at a glance in both themes, uses only design-system components, and
every new visual piece is a reusable design-system component rather than a private recipe in the
screen (project rule in `CLAUDE.md`).

## 2. Goals, non-goals, anti-goals

Goals
- Account screen: answer "start → end, and what moved it" with a waterfall. Show the end balance
  as the hero, and tap any flow to open its transactions.
- Export screen: every filter is a labelled row that always shows its value ("All accounts", "Any
  tag"). Type is multi-select inline. Picked values are removable in place. A live summary says
  what goes in the file.
- Two new design-system components, `WaterfallChart` and `ChipsRow`, with catalog entries and docs.

Non-goals
- No change to the CSV format, the exporter, file naming or the SAF save flow.
- No share action after export.
- No new filter dimensions on export (amount and text stay out, as today).
- No change to the Transactions filter bar or its sheets. Export reuses them as they are.
- No change to `AccountDetailScreen` (Accounts tab), only to the analytics screen.

Anti-goals (it would fail even if it worked)
- A hard-coded colour, emoji, private pill/row/card recipe or new mint fill in `ui/`.
- A chart that is the only carrier of a number (§6: every waterfall number is also text).
- Export showing a filter state that differs from what the file will contain.

## 3. Constraints (from the code)

- `AccountFigures` (`domain/analytics/Buckets.kt`): `balanceAtStart`, `income`, `expense`,
  `transfersIn`, `transfersOut`, `initialBalanceInPeriod` (non-zero only when the opening balance is
  dated inside the period), `balanceAtEnd`, `netChange` (null on overflow). Figures are null when the
  account is missing or on `MoneyOverflowException`. They always reconcile:
  start + income − expense + in − out + initial = end.
- `balanceAtEnd` is the balance before `period.toExclusive`. Operations can't be in the future, so
  for a period that contains today it equals the current balance.
- `TransactionFilter` can't tell incoming from outgoing transfers. "Transfers in" and "Transfers
  out" both open the account's transfers for the period.
- `TransactionFilter.types` is a set and empty means all types, so type stays multi-select.
- Export keeps the explicit-id account filter (`TransactionFilter.accountIds`; `NO_ACCOUNT` means
  every account was deselected). The shared `AccountsSheet` works on the excluded set, and
  `AccountSelection` converts between the two, as Transactions already does.
- Screens draw edge to edge under the floating nav bar. Bottom content and anything pinned to the
  bottom adds `shellBottomPadding` (`ui/navigation/ShellInsets.kt`).
- `DesignSystemBoundaryTest` must stay green. Strings go in `values/` and `values-ru/` (Russian uses
  «тег»), with plurals for counts. Every animation needs a reduce-motion fallback.

## 4. Approaches considered

Account screen
- **A · Dashboard-style:** balance hero, scrubbable wave, four flow tiles. Clean, but it shows
  totals without explaining the change.
- **B · "Where the money went":** start → end plus a waterfall of the flows. **Picked.** Three
  variants:
  - **B1 · waterfall rows** (hero end balance + net badge, waterfall card, small wave). **Picked.**
  - B2 · bridge column chart + ledger card: two blocks saying the same thing.
  - B3 · money in vs money out columns: no new component, but the start → end bridge is implicit.

Export screen
- **A · "What goes in the file" form** of labelled rows. **Picked.** Three variants:
  - A1 · rows with the value on the right: long values get cut off, and type needs a sheet.
  - **A2 · type as toggle pills + rows with removable chips + summary.** **Picked.**
  - A3 · file card first, sliced filter stack below.
- B · the Transactions filter-pill row plus a preview: familiar, but filters you haven't set are
  grey pills, so "everything" isn't obvious. That was the main complaint.

## 5. Design: account statistics (B1)

Top to bottom, in a vertically scrolling column with `FinoraSpacing.screen` margins. The bottom
padding includes `shellBottomPadding`.

1. **`TopBar`**, with the account name as the title (today it reads "Account statistics").
2. **`StatusBanner`** "archived" when the account is archived. Unchanged.
3. **`PeriodSelector(arrows = true)`**, full width. Unchanged behaviour (sheet, custom range,
   forward disabled at the current period).
4. **Hero.**
   - Label (`labelMedium`, `onSurfaceVariant`): "Balance now" when the period contains today,
     otherwise "Balance on {last day of period}" (for example "Balance on 31 Oct").
   - `AmountText` of `balanceAtEnd`, in the same hero style and with the same roll animation as the
     Statistics hero. `finance.negative` when below zero.
   - Beside it, the net change: `TintedBadge` "+2 440.55" in `finance.income` when positive,
     `finance.negative` when negative, and a neutral `FinoraBadge` "±0" when zero. Hidden when
     `netChange` is null.
   - Subtitle line (`bodySmall`, `onSurfaceVariant`): "UAH · opened 3 Jan 2025 with 5 000.00 ₴", or
     "UAH · no initial balance". This replaces the "Initial balance" card.
   - The hero amount is tappable (`Role.Button`) and opens the account + period filter with no type,
     the same as "Show transactions" (§6: every summary number is tappable).
   - When `figures == null`, the hero falls back to `detail.balance` labelled "Balance now", with no
     net badge. This is an overflow edge case, and the current balance is the one figure still known.
5. **`SectionHeader` "How it changed"** + **`WaterfallChart`** (new, §7.1). Steps in this order:

   | Step | Kind | Value | Bar colour | Amount colour | Tap opens |
   |---|---|---|---|---|---|
   | "{start date}" (for example "1 Nov") | total | `balanceAtStart` | `surfaceContainerHighest` | `onSurface` | account + period |
   | Initial balance (only if `initialBalanceInPeriod ≠ 0`) | delta | `+initialBalanceInPeriod` | `outline` | `onSurface` | account + period |
   | Income | delta | `+income` | `finance.income` | `finance.income` | account + period + INCOME |
   | Transfers in | delta | `+transfersIn` | `outline` | `onSurface` | account + period + TRANSFER |
   | Expenses | delta | `−expense` | `finance.expense` | `finance.expense` | account + period + EXPENSE |
   | Transfers out | delta | `−transfersOut` | `outlineVariant` | `onSurface` | account + period + TRANSFER |
   | "{end date}" (bold) | total | `balanceAtEnd` | `primary` | `onSurface` | account + period |

   "Account + period" is the screen's existing `loaded.filter`, the same filter "Show transactions"
   uses. Every row is tappable. Date labels include the year when it isn't the current year
   ("1 Nov 2025").
   Income, expenses and both transfer rows always show, even at zero (a zero bar draws nothing).
   Amounts are signed, in the account currency, through `Money.format()` / `signedMoney`. Taps go
   through the screen's existing `onShowAll(TransactionFilter)` with the step's `types` added.
   When `figures == null`: `EmptyCard(valuation_unavailable)` in place of the chart, as today.
6. **`SectionHeader` "Balance"** + a small **`WaveChart`** (about 72dp, `live = false`, no gestures,
   no selection) of the elapsed `series`. Its `label` speaks each point ("21 Nov, 23 480.00 ₴").
   `WaveChart` has no description parameter, so the call site wraps it in `Modifier.semantics` with
   a summary of the start and end values. Hidden when `series` is empty. This replaces
   `BalanceLine` and the per-point table.
7. **`SectionHeader` "Recent"** with the action "Show transactions" + the recent `TransactionRow`s.
   Unchanged.

`BalanceLine` then has no screen caller left. Remove it, its catalog entry and its doc row.

## 6. Design: CSV export (A2)

Scrolling column, plus a pinned bottom bar.

1. **`TopBar`** "Export as CSV". Unchanged.
2. **`SectionHeader` "Type"**, with the action "Reset all" while `filter.isActive` (it resets to
   `TransactionFilter()`).
3. **Type pills:** three `FilterPill`s (Expenses, Income, Transfers) in a `FlowRow`. Each is
   `active` with `leadingIcon = AppIcons.Check` when included. `types` empty shows all three
   active. Tapping toggles through a pure `toggleType(types, type)`:
   - all on (empty) → the set without that type;
   - adding the third type → empty (all);
   - **the last active pill can't be turned off** (the tap is ignored; its `stateDescription` says
     "At least one type").
4. **Filter rows:** one `GroupedCard` of four **`ChipsRow`s** (new, §7.2), with dividers at 62dp
   start.

   | Row | Icon | Empty text | Chips when set (each `RemovableChip`, tap removes) | Tap row opens |
   |---|---|---|---|---|
   | Period | `AppIcons.Calendar` | "All time" | one chip, the `dateLabel(filter)` text; removing clears `from`/`toExclusive` | `DateFilterSheet` |
   | Accounts | `AppIcons.Account` | "All accounts" (`NO_ACCOUNT` → "No accounts", no chips) | one per account name | `AccountsSheet` |
   | Categories | `AppIcons.Category` | "All categories" | one per category ("Name (direct only)" when exact) + "Uncategorized" | `CategoryFilterSheet` |
   | Tags | `AppIcons.Tag` | "Any tag" | one per tag, tinted with the tag colour as `TagChip` does; supporting line "Must have all" when `tagMode == ALL` | `TagFilterSheet` |

   Removing a chip only drops that one value. **Removing the last chip of a row clears that
   filter**, so the row reads "All accounts", "All categories" or "Any tag" (for accounts:
   `accountIds` becomes empty, never `NO_ACCOUNT`). A chip means "limit to this", so removing the
   last one lifts the limit. "No accounts" can only be reached through `AccountsSheet`. Each chip's
   `removeLabel` is "Remove {name}". This is one pure helper per row, JVM-tested.
   While an export is running, rows, chips and type pills ignore taps.
   The sheets are the ones the Transactions filter bar already opens, wired the same way.
   `TransactionFilterSheet` is no longer used by export.
5. **`SectionHeader` "In the file"** + `GroupedCard` with one `ListRow`:
   - icon `RoundIcon(AppIcons.Export)` neutral;
   - title: the plural "412 transactions", or "No transactions match the selected filter";
   - subtitle: "3 Jan – 26 Nov 2026 · UAH, USD · without initial balances". The span is the first and
     last matching operation date. The currencies are the distinct currencies of the matching
     operations' accounts, sorted by code (for a transfer, both legs, as the CSV writes both). The span and currencies are dropped when the count is 0.
     The initial-balance notice moves into this subtitle, so there's no separate banner.
6. **Result:** after a successful export, `StatusBanner(icon = AppIcons.Success)` "Saved 412
   transactions · finora-2026-11-27.csv". On failure, `StatusBanner(tone = Error, icon =
   AppIcons.Error)` with the existing failure text. Both clear on the next filter change, as today.
7. **Pinned bottom:** `PrimaryButton`, padded by `FinoraSpacing.screen` plus `shellBottomPadding`.
   Label "Export 412 transactions" (plural). While busy it's disabled and reads "Exporting…". With
   0 matches it's disabled and reads "Export CSV". The scrolling column gets enough bottom padding
   that the last row clears the button.

ViewModel and data: `CsvExportUiState.matchingCount` becomes `summary: ExportSummary(count, firstAt:
Long?, lastAt: Long?, currencies: List<String>)`. One new repository call (for example
`TransactionRepository.exportSummary(filter)`) does the count, the min and max of `occurredAt`, and
the distinct account currency codes for the same filter in one query. It is recalculated on every
filter change, as the count is today.

## 7. New design-system components

### 7.1 `WaterfallChart` (`designsystem/chart/WaterfallChart.kt`)

```kotlin
data class WaterfallStep(
    val label: String,
    val amount: String,          // formatted, shown as text (§6)
    val value: Long,             // minor units: the total for TOTAL, the signed change for DELTA
    val kind: WaterfallKind,     // TOTAL or DELTA
    val barColor: Color,
    val amountColor: Color,
    val emphasized: Boolean = false, // bold label (end total)
    val onClick: (() -> Unit)? = null,
)

@Composable
fun WaterfallChart(steps: List<WaterfallStep>, modifier: Modifier = Modifier)
```

- Renders its own `GroupedCard`: one row per step, `FinoraDivider(14, 14)` between rows. Each row
  is 48dp minimum, laid out as label (`bodyMedium`, up to 2 lines) / bar track / `AmountText`
  (`AmountStyle`, `animate = false`, end-aligned). The label and amount columns get fixed widths
  sized to fit, and the track takes the rest.
- Bars are 12dp `PillShape`. Geometry lives in a pure function in `chart/WaterfallGeometry.kt`,
  `waterfallSpans(steps): List<ClosedFloatingPointRange<Float>>`. A TOTAL spans
  [min(0, v), max(0, v)] and sets the running value to v. A DELTA spans [running, running + Δ] and
  moves the running value. The domain is [min(0, all running values), max(0, all running values)],
  mapped to 0..1. A 1dp `outlineVariant` zero line is drawn when the domain crosses zero. A zero
  span draws nothing. JVM-tested: positive only, negative balances, crossing zero, zero deltas,
  totals that reset the running value.
- Bars grow from their start edge with `FinoraMotion.grow()` on first show and on data change, and
  snap under reduce motion. Previews show the final state.
- A row with `onClick` is clickable with `pressScale` and `Role.Button`. Each row merges into one
  semantics node: "{label}, {amount}".
- Catalog entry (light and dark), plus a row in `docs/ui-design-system.md` §4 and its name in §5
  Motion ("ranking, split and waterfall bars grow").

### 7.2 `ChipsRow` (`designsystem/component/list/ChipsRow.kt`)

```kotlin
data class RowChip(val label: String, val removeLabel: String, val onRemove: () -> Unit, val color: Color? = null)

@Composable
fun ChipsRow(
    icon: ImageVector,
    title: String,
    emptyText: String,
    chips: List<RowChip>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    maxChips: Int = 6,
    enabled: Boolean = true, // false ignores row and chip taps without dimming (export while busy)
)
```

- A `ListRow`-shaped row: a neutral `RoundIcon` (36dp, `container = surfaceContainerHighest`), then
  a column with the title (same style as the `ListRow` title) and under it either `emptyText`
  (`bodyMedium`, `onSurfaceVariant`) or a `FlowRow` (6dp gaps) of `RemovableChip`s. Chips past
  `maxChips` collapse into a `FinoraBadge` "+N". An optional `supporting` line comes last.
  Trailing `AppIcons.Next` in `onSurfaceVariant`, top-aligned with the title when chips wrap.
- The whole row is clickable (`pressScale`, `Role.Button`) and calls `onClick`. Chips keep their own
  48dp remove targets. The row's `stateDescription` is `emptyText` or the chip labels joined.
- Reusable wherever a row summarises a removable multi-value choice (filter sheets, editors' tags).
  Catalog entry (light and dark) and a §4 row in the doc.

## 8. Strings (en + ru)

New: account "Balance now", "Balance on %1$s", "How it changed", "Balance", "%1$s · opened %2$s
with %3$s", "%1$s · no initial balance". Export: "Type", "Reset all" (reuse `filter_clear_all` if the
wording fits), "All time", "All accounts" (reuse `filter_all_accounts_selected`), "All categories",
"Any tag", "Must have all", "In the file", plural "%d transactions", "without initial balances",
plural "Export %d transactions", plural "Saved %1$d transactions · %2$s", "At least one type".
Existing strings that lose their callers are removed from both files.

## 9. Tests and checks

- JVM: `waterfallSpans`, `toggleType`, the hero label choice ("now" vs "on {date}"), the export
  summary query (count, span, currencies, `NO_ACCOUNT`), and the waterfall step list built from
  `AccountFigures` (initial balance row only when non-zero; taps carry the right types).
- Compose previews: both screens in light and dark (archived account, negative balance, figures
  unavailable; export with no filter, full filter, 0 matches, busy, success, error).
- `DesignSystemBoundaryTest` stays green, and the catalog shows both new components.

## 10. Calls I made (check these)

- The end bar uses `primary` as a chart mark (like the wave line). The start bar is neutral
  `surfaceContainerHighest`, and transfers are `outline` / `outlineVariant`, because the design
  system has no transfer colour.
- The currency badge from the mockup's top bar moves into the hero subtitle, because `TopBar`
  actions are only `RoundIconButton`s.
- The last active type pill can't be turned off. It's ignored rather than resetting to all.
- Accounts and categories chips are neutral. Only tags carry their colour, as elsewhere.
- No share action, and the busy state lives in the button label, not a separate spinner row.
- Removing the last chip of an export row means "no limit" (All accounts / categories / Any tag),
  not "nothing". Only `AccountsSheet` can set "No accounts".
- Every account number is tappable. Totals and the hero open the account + period list, the same
  as "Show transactions".
- If the figures overflow, the hero falls back to the current balance ("Balance now", no badge).

## 11. Left to the builder

The exact hero text style (match the Statistics hero), the label and amount column widths in
`WaterfallChart`, the summary query shape, and the order of the plan tasks.
