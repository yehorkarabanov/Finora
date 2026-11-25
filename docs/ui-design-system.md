# Finora UI design system: "Obsidian"

The reference for every screen. Dark tokens (obsidian surfaces, electric-mint accent) live in
`designsystem/theme/Color.kt`; light is the tonal counterpart. Both themes ship and are equal. The
original redesign spec and mockups are implemented and removed; this document replaces them.

All reusable visual building blocks live in `app/src/main/java/com/yehor/finora/designsystem/`. Screens (`ui/<feature>/`) compose them and own only feature logic.

---

## 1. Principles

1. **Fast entry first.** Adding an expense is the main job: quick actions on Home, a keypad-first editor, the FAB on lists.
2. **Privacy by default.** No total-wealth hero on Home (it is seen every time the user adds an expense). The Accounts tab owns the valuation.
3. **Dark, tonal, quiet.** Hierarchy comes from surface tone and 1px hairlines, not elevation. The only glows are the soft mint glow on the primary CTA/FAB and the live chart point.
4. **Money is honest.** See section 6.
5. **Motion is part of the feel**, and always has an instant fallback (section 5).
6. **Light and dark are equal.** Every component and screen has a light and a dark `@Preview`.
7. **No banking features:** no cards, Send, Exchange, yield, avatar, notifications; no search on Home.

---

## 2. Package map (`designsystem/`)

| Package | Contents | Rule of thumb |
|---|---|---|
| `theme/` | `Color.kt` (schemes), `FinanceColors.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt` (`FinoraSpacing`), `Theme.kt` (`FinoraTheme`), `Grain.kt`, `PreviewTheme.kt` | tokens only, no components |
| `motion/` | `Motion.kt`: `FinoraMotion`, `rememberReduceMotion()`, `Modifier.pressScale()` | every animation spec and the reduce-motion switch |
| `icon/` | `AppIcons`, `IconCatalog`, `IconKeys` | UI chrome icons come only from `AppIcons` |
| `chart/` | `WaveGeometry` (pure), `WaveChart`, `SplitBar`, `Charts.kt` (donut) | drawing only; data prep stays in `domain/` or `ui/<feature>/` |
| `component/button/` | `PrimaryButton`, `SecondaryButton`, `SoftButton`, `TextAction`, `RoundIconButton` | |
| `component/input/` | `SegmentedPill`, `FilterPill`, `SmallPill`, `SearchField` | |
| `component/list/` | `GroupedCard`, `ListRow`, `RoundIcon`, `SectionHeader`, `FinoraDivider`, `FinoraVerticalDivider`, `ActionTile`, `SwitchRow`, `SelectableRow` | |
| `component/navigation/` | `FinoraNavBar`, `AddFab`, `FabScroll` (pure), `TopBar` | |
| `component/sheet/` | `FinoraSheet`, `SheetHeader`, `CurrencyPickerSheet` (+ pure `filterCurrencies`), `RangeWheelsSheet`, `RangeWheelsLogic` (pure) | |
| `component/dialog/` | `FinoraDialogFrame`, `FinoraAlert` | |
| `component/display/` | `AmountText`, `FinoraSnackbar`, `FinoraBadge`, `TintedBadge` | |
| `catalog/` | `ComponentCatalog.kt`: `@Preview` gallery of every component, light + dark; sections in `Catalog*.kt` (`DisplaySection` for badges) | |

Boundary rules (enforced by `DesignSystemBoundaryTest`, which must stay green):
- `designsystem` never imports `ui.*`, `data.*` or ViewModels. It may import `domain` value types it renders (e.g. `Money`).
- Screens under `ui/` never hard-code colors (`Color(0x...)`). They use `MaterialTheme.colorScheme`, `MaterialTheme.finance` or the stored palette via `finance.accent(argb)`.
- Every public component takes `modifier: Modifier = Modifier`, reads colors only from the theme, and **is added to `catalog/ComponentCatalog.kt` with light + dark previews**. Adding a component without a catalog entry is incomplete.
- Naming: plain nouns (`PrimaryButton`, `GroupedCard`); a `Finora` prefix only where Material already has the name (`FinoraNavBar`, `FinoraSheet`).
- Feature-specific pure logic stays with its feature (`domain/analytics/NetSeries.kt`, `ui/analytics/HomePeriod.kt`, `ChartWindow.kt`, `TagRanking.kt`).
- User-visible strings go in `res/values/strings.xml` **and** `res/values-ru/strings.xml`.

---

## 3. Foundations (tokens)

### Theme
`FinoraTheme(themeMode)` (`theme/Theme.kt`) always uses the fixed Obsidian schemes from `theme/Color.kt` (no dynamic / Material You color); every M3 role is set explicitly. `LocalFinanceColors` is always provided. `PreviewTheme(dark)` wraps previews with the same schemes.

| Role | Light | Dark |
|---|---|---|
| `primary` / `onPrimary` | `#006C46` / `#FFFFFF` | `#6DFFBA` / `#003822` |
| `primaryContainer` / `onPrimaryContainer` | `#4DFFB2` / `#002112` | `#00E599` / `#00613E` |
| `secondary` | `#5D5E63` | `#C6C6CB` |
| `error` / `errorContainer` | `#BA1A1A` / `#FFDAD6` | `#FFB4AB` / `#93000A` |
| `background` = `surface` | `#F8F8F9` | `#121314` |
| `surfaceContainer` Lowest / Low / base / High / Highest | `#FFFFFF` / `#F2F2F3` / `#ECECED` / `#E6E6E7` / `#E0E0E1` | `#0D0E0F` / `#1B1C1D` / `#1F2021` / `#292A2B` / `#343536` |
| `onSurface` / `onSurfaceVariant` | `#1B1C1D` / `#3B4A41` | `#E3E2E3` / `#BACBBE` |
| `outline` / `outlineVariant` | `#6B7B70` / `#BACBBE` | `#849589` / `#3B4A41` |

Mint `#00E599` is the accent for primary CTAs, selected states, positive numbers and chart lines.

**One mint fill.** Every solid mint fill uses the same pair: container `colorScheme.primaryContainer` (`#4DFFB2` light / `#00E599` dark) and content `MaterialTheme.finance.onMint` (`#003822` in both themes; 10.24:1 light, 7.97:1 dark). That covers `PrimaryButton`, the FAB and its primary speed-dial item, the nav bar active pill, the Home Expense quick action, date-picker day/year selection, the time-picker selector and the Accounts empty-state card. Never fill with `colorScheme.primary`. `primary` is only for mint text, icons, thin indicators, cursors, rings and the soft-chip tint (`primary` content on `primary` @ 12%, used by `FilterPill` active, Restore, Resume and the accounts chip). `finance.income` is for positive numbers and chart lines, never fills.

### Finance colors: `MaterialTheme.finance` (`theme/FinanceColors.kt`)
| Token | Light | Dark | Use |
|---|---|---|---|
| `income` | `#006C46` | `#00E297` | positive amounts, income icons, net > 0 |
| `incomeContainer` | `#C6F7DD` | `#0B3324` | income tile/icon background |
| `expense` | `#BA1A1A` | `#FFB4AB` | expense amounts/icons |
| `expenseContainer` | `#FFDAD6` | `#3F1D1B` | expense tile/icon background |
| `negative` | `#C2362B` | `#FF7A6B` | below-zero balances and net, soft coral |
| `accentGlow` | `#00A36C` @ 25% | `#00E599` @ 35% | shadow color of the primary CTA/FAB and live point |
| `isDark` | false | true | pick hairline / grain alpha |

- Never use `colorScheme.error` to mean expense or negative; `error` is for validation and failures.
- `finance.accent(argb)` draws a stored category/account color (lifted 25% toward white in dark).
  Stored values never change. Use it for dots, icons, circles, bars and tints, not for text.
- `MaterialTheme.textAccent(color, base, tintAlpha)` is the text version of a palette or money
  color: it moves `color` toward `onSurface` until it reaches 4.5:1 on `base` (with the color's own
  tint at `tintAlpha` composited on top, for text inside a tinted chip). Pass the surface the text
  actually sits on.
- `finance.inkOn(color)` picks a light or dark ink for an icon drawn on a raw user color (the swatch
  check mark).
- The status and navigation bar icons follow the app theme (`FinoraTheme` sets them), not the system
  night mode.
- Contrast (checked): `negative` 5.13:1 / 7.31:1 on `surface` (light/dark), 4.87 / 6.70 on
  `surfaceContainerLow` (on its own 10% tint chip it drops to 4.43 in light, so chips use
  `textAccent`); `onSurfaceVariant` 8.8 / 11.0 on `surface`; `finance.onMint` on `primaryContainer`
  10.24 / 7.97 (the mint fill); `onPrimaryContainer` is not used on fills (only 4.6:1 in dark). Text
  must stay >= 4.5:1 in both themes.
- Hairlines: `hairline(isDark)` is 1px white @ 8% (dark) / black @ 6% (light). Cards and pills use it instead of shadows.
- User colors come from `ColorPalette.colors` (`ui/common/ColorPalette.kt`, 28 entries). Tinted circles are the color at ~14-18% alpha behind an icon in the color.

### Grain (`theme/Grain.kt`)
Every **visible gradient** (chart fills, card gradients, fades over content) also draws the shared film grain, subtle: `rememberGrainAlpha()` = 5% dark, 3.5% light.
- Backgrounds: `Modifier.grainyBackground(brush, shape)`.
- Inside a Canvas: `DrawScope.drawGrain(GrainBrush, alpha, path)` (the canvas must be an offscreen layer; it paints with `SrcAtop`, so it is invisible where the gradient is transparent).
- Masks used only for alpha (e.g. the wheel edge fade) are exempt.

### Type (`theme/Type.kt`)
Space Grotesk for amounts, headings and keypad digits (tabular numerals); Manrope for everything else. Big money: integer part full weight, decimals in the amount's own colour at 70% alpha and ~60% size, currency suffix at full size (see `AmountText`).

### Shape and spacing (`theme/Shape.kt`, `theme/Spacing.kt`)
`PillShape` for every button, chip, segmented control, nav bar and FAB. Cards 22-24dp. Sheets 28dp top corners. Spacing tokens in `FinoraSpacing`: `screen` 20dp (horizontal screen-edge margin, decision D8), `card` 16dp, `row` 14dp. Grouped lists: one card, rows separated by 1px dividers, ~12dp vertical row padding.

### Icons (`icon/`)
Line icons, no emoji. UI chrome icons come only from `AppIcons` (call sites never import `androidx.compose.material.icons.*`); add a named property there before using a new glyph. Category/account icons come from `IconCatalog` keyed by `IconKeys`; every key needs `icon_<key>` and `icon_group_<id>` strings.

---

## 4. Components

Path prefix: `designsystem/component/` unless noted.

| Component                                              | File                         | Key parameters / behavior                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
|--------------------------------------------------------|------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `PrimaryButton`                                        | `button/PrimaryButton.kt`    | mint (`primaryContainer` / `finance.onMint`) 52dp pill CTA with accent glow. `destructive` switches to error colors (irreversible actions); `fillWidth = false` for dialog slots; `enabled` removes the glow. `inverted` is the dark pill (`finance.onMint` fill, `primaryContainer` text, no glow) for use on a mint `primaryContainer` surface such as the Accounts empty-state card; it ignores `destructive`. Springy press.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| `SecondaryButton` | `button/SecondaryButton.kt` | `label`, `onClick`, `enabled`. 52dp outlined pill (same height as `PrimaryButton`): transparent fill, `hairline` outline, `onSurface` text; width from `modifier`. Press scale and ripple on the pill. |
| `SoftButton` | `button/SoftButton.kt` | `label`, `onClick`, `icon: ImageVector? = null`. 36dp pill of `primary` on `primary` @ `SOFT_TINT_ALPHA` in a 48dp hit box (Restore, Resume). Press scale and ripple on the pill. |
| `TextAction` | `button/TextAction.kt` | `label`, `onClick`, `destructive`, `enabled`. Text-only pill, `primary` text (`error` when destructive, 38% alpha when disabled), `labelLarge`, 48dp hit box; replaces `TextButton` in dialogs. |
| `RoundIconButton`                                      | `button/RoundIconButton.kt`  | 40dp circle in a 48dp hit area (press scale and ripple on the circle); `contentDescription` is required in practice; `enabled = false` dims to 38% and ignores taps.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `SegmentedPill`                                        | `input/SegmentedPill.kt`     | `options`, `selected`, `onSelect`. `enabled = false` fixes the choice (selected stays readable, others dim). `selected = -1` shows no selection. 48dp segments.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                 |
| `FilterPill`                                           | `input/FilterPill.kt`        | `label`, `active`, `onClick`; 32dp pill in a 48dp target, press scale and ripple on the pill; `onClear` adds a separate 48dp clear target while active; optional 16dp `leadingIcon` / `trailingIcon`.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `SmallPill`                                            | `input/SmallPill.kt`         | `label: String?`, `onClick`, `icon: ImageVector? = null`. 32dp visible pill in a 48dp hit box; press scale and ripple drawn on the pill. `label = null` with an `icon` is the icon-only pill, the caller sets `contentDescription` via `modifier.semantics`. |
| `SearchField` | `input/SearchField.kt` | `query`, `onQueryChange`, `placeholder`, `onSearch: (() -> Unit)? = null`. The one search input for every screen and sheet: `TextField` in a `PillShape` on `surfaceContainer` (all states), hairline border, no indicator line, leading `AppIcons.Search`, single line. `RoundIconButton(AppIcons.Close)` clears while the query is not empty. Keyboard action is Search: `onSearch`, or drops focus when null. Focus requesters and padding go through `modifier`. |
| `GroupedCard`, `ListRow`, `RoundIcon`, `SectionHeader` | `list/`                      | `GroupedCard(color = surfaceContainer)` = one rounded hairline card of rows (`color` is the fill; a tinted notice is a `StatusBanner`); `ListRow(icon, title, subtitle, trailing, onClick, onLongClick)` is tappable (with press scale) only when a handler is given; `RoundIcon(icon, tint, size, container = tint at 16%, shape = CircleShape)` is the icon badge (glyph = half of `size`; pass `container = surfaceContainerHighest` for a neutral badge, `TileIconShape` for account tiles); `SectionHeader(title, trailing)`.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| `FinoraDivider`, `FinoraVerticalDivider` | `list/FinoraDivider.kt` | `FinoraDivider(modifier, start = 0.dp, end = 0.dp)` is the one horizontal separator: 1dp `hairline` line, full width minus the insets (62/14 under an icon row, 14/14 or 14/0 in cards, 16/16, none). `FinoraVerticalDivider(modifier, height)` is the 1dp line between side-by-side figures (36dp); pass `Modifier.align(...)` in a `Row`. Never `HorizontalDivider` / `VerticalDivider` or a private divider. |
| `sliceShape` | `list/GroupedCard.kt` | `sliceShape(index, count): RoundedCornerShape`: shape of one slice of a stack of connected rows (D7): `SliceOuterRadius` (22dp, same as `GroupedCardShape`) on the first slice's top and the last slice's bottom corners, `SliceInnerRadius` (4dp) on every corner facing a neighbour; a single slice is fully rounded. Replaces the per-screen copies (`categoryGroupShape`, `filterGroupShape`, the Transactions segment shape). |
| `ActionTile`, `SwitchRow` | `list/ActionTile.kt`, `list/SwitchRow.kt`, `list/SelectableRow.kt` | `ActionTile(icon, label, onClick, modifier)`: `surfaceContainer` + hairline, `shapes.small` (16dp), `RoundIcon` in `primary` above a `labelLarge` label of up to two lines (ellipsis); press scale and ripple on the tile, `Role.Button`. `SwitchRow(title, checked, onCheckedChange, modifier, subtitle = null)`: an icon-less `ListRow` with the M3 `Switch(onCheckedChange = null)` trailing; the whole row is `toggleable(role = Role.Switch)`. M3 `Switch` is used only here. `SelectableRow(title, selected, onClick, modifier, control = RowControl.Check, controlAtStart = false, icon = null, subtitle = null, enabled = true, locked = false, disabledReason = null)`: a `ListRow` with an M3 `Checkbox` / `RadioButton` / `TriStateCheckbox` (`onClick = null`) or, for `RowControl.None`, a `primary` check mark only when selected; the control sits at the end, or at the start before the icon. `rowLook` gives the look: disabled dims title and control to `DISABLED_ALPHA`, locked dims only the control; both stop toggling, a tap shows `disabledReason` (`bodySmall`, `onSurfaceVariant`) under the row and it stays shown. |
| `FinoraNavBar`                                         | `navigation/FinoraNavBar.kt` | floating 56dp pill, 4 tabs; inactive = 20dp icon with a one-line `labelSmall` label under it (icon decorative, label is the accessible name), active = mint pill with icon and label side by side.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `TopBar`                                               | `navigation/TopBar.kt`       | `TopBar(title, onBack, modifier, actions: RowScope.() -> Unit)`: round back `RoundIconButton`, `titleLarge` one-line heading, then round `actions` (each a `RoundIconButton` with a `contentDescription`). Consumes the status-bar inset itself (Scaffold leaves it to its `topBar`). The one top bar of every pushed screen; never `TopAppBar`. Every icon-only button in the app is a `RoundIconButton`, never M3 `IconButton`. |
| `AddFab`                                               | `navigation/AddFab.kt`       | `mode` (`EXTENDED` / `COLLAPSED` / `HIDDEN`), `expanded`, `speedDial: List<SpeedDialItem>?`. Open: scrim, icon rotates to X, staggered spring dial, haptic. `null` dial = plain add (Accounts). Scroll logic is pure in `FabScroll.kt`.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `BindShellFab`                                         | `ui/navigation/ShellFab.kt`  | screen-side hook: `BindShellFab(listState, items, label, onClick)` registers the screen's list state and actions with the shell-hosted `AddFab`. Used by Transactions and Accounts. Not on Home or Statistics. A screen that binds the FAB adds `ShellFabClearance` (72dp) to its list's bottom content padding so the last row scrolls clear of the FAB, and lifts its own `SnackbarHost` by the same amount; the shell snackbar sits at `shellSnackbarBottom(fabBound)` (over the FAB while one is bound, 76dp otherwise) and is drawn above it.                                                                                                                                                                                              |
| `FinoraSheet`                                          | `sheet/FinoraSheet.kt`       | Obsidian bottom sheet on M3 `ModalBottomSheet` (M3's own motion and drag-to-dismiss): 28dp top corners, grab handle, 55% black scrim, content inset by `FinoraSpacing.screen`. Use for choosing; dialogs for confirmations (`FinoraAlert`), choosing in sheets.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| `FinoraDialogFrame`, `FinoraAlert` | `dialog/` | `FinoraDialogFrame(onDismiss, modifier, properties, content)`: platform `Dialog` (`properties`: `DialogProperties`, default platform behaviour) around a 28dp `surfaceContainer` card with hairline and 24dp padding; back and outside tap call `onDismiss` unless `properties` turns them off. `FinoraAlert(title, onConfirm, onDismiss, confirmLabel, text, dismissLabel = Cancel, destructive, icon, body)`: optional `RoundIcon` (`primary`, `error` when destructive), `headlineSmall` heading, `text`/`body` in a scrolling column so the actions stay visible, `TextAction` dismiss (omitted when `dismissLabel` is null) and confirm. Replaces `AlertDialog`. |
| `FinoraSnackbarHost`, `FinoraSnackbar`                 | `display/FinoraSnackbar.kt`  | the only snackbar host; never use M3 `SnackbarHost` directly (its default is `inverseSurface`, which flips the theme). Container `surfaceContainerHigh`, text `onSurface`, action ("Undo") in `primary`, 16dp corners, hairline.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| `SheetHeader` | `sheet/SheetHeader.kt` | `SheetHeader(title, modifier, trailing: (@Composable () -> Unit)? = null)`: the one sheet title row, 48dp minimum height, `titleLarge` `onSurface` heading with `weight(1f)`, then a trailing slot (a `TextAction` such as "Clear" or "Done") that is always laid out at 48dp minimum height, present or not, so the sheet does not jump when the action appears (#47). At large font scale the row grows instead of clipping. Every sheet title uses it; never a private title `Text` or a `FilterSheetHeader` / `SheetTitle` recipe. |
| `CurrencyPickerSheet` | `sheet/CurrencyPickerSheet.kt` | `CurrencyPickerSheet(selected: Currency?, onSelect, onDismiss, modifier, currencies = CurrencyRegistry.all, title)`: the one currency chooser (Settings display currency, account currency): `FinoraSheet` + `SheetHeader` + `SearchField` + one `LazyColumn` of `SelectableRow(control = RowControl.Radio)` titled "CODE · Name". `filterCurrencies` (internal, pure): trimmed, case-insensitive match on code or name, blank keeps all, exact code first, then code prefix. The caller closes the sheet in `onSelect`. The body is `CurrencyPickerContent` (catalog). Every selector sheet (period, accounts, currency, language) is `FinoraSheet` + `SheetHeader` + `SelectableRow`; `ModalBottomSheet`, `ListItem`, `Checkbox`, `RadioButton` are banned in `ui/`. |
| `RangeWheelsSheet`                                     | `sheet/RangeWheelsSheet.kt`  | FROM / TO month wheels with snap and a haptic tick per step, month-count chip, quick options, confirm CTA. Validation is pure in `RangeWheelsLogic.kt`.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `AmountText`                                           | `display/AmountText.kt`      | `AmountText(text, style, color, animate = true, onTextLayout = {})` (`onTextLayout` lets the keypad editor place its caret). `splitAmount` rule: whole + fraction + optional currency suffix (`^(.*?)([.,]\d{1,2})(\s*\D+)?$`). A `.` or `,` is the decimal separator only when 1-2 digits follow it and nothing but a non-digit suffix comes after, so `1,234` and `1.234.567` stay whole while `48.20 $`, `1 234,56 ₴`, `-48.20` and `$48.20` split. The fraction renders in the amount's own colour at 70% alpha and 60% size (no size change when the style's font size is unspecified); the suffix stays full size and colour. A changed value rolls vertically (bigger from below, smaller from above) unless `animate = false` (list rows) or reduce-motion. Hero amounts (Home, Statistics) keep `animate = true`. |
| `FinoraBadge`, `TintedBadge` | `display/Badges.kt` | the one read-only badge, one size: `labelSmall`, padding 8dp x 3dp, `PillShape`, optional 12dp icon + 4dp gap. `FinoraBadge(text, modifier, icon)`: neutral, `onSurfaceVariant` on `surfaceContainerHighest` ("Archived", "+2", currency code, recurrence). `TintedBadge(text, color, modifier, icon)`: fill `color` at `SOFT_TINT_ALPHA`, text `finance.textAccent(color, surfaceContainer, tintAlpha = SOFT_TINT_ALPHA)`; use it when an accent colours the badge (category kind, percent share, tag color). Never a private pill/badge recipe. A removable tag is `TagChip(tag, onRemove)`: a badge plus `RoundIconButton`. |
| `StatusBanner`, `BannerTone` | `display/StatusBanner.kt` | `StatusBanner(text, modifier, tone = Neutral, icon, action)`: status or error note in a `GroupedCard`, `FinoraSpacing.card` padding, 20dp icon, `bodyMedium` text; `Neutral` = `secondaryContainer`/`onSecondaryContainer`, `Error` = `errorContainer`/`onErrorContainer` (also set as `LocalContentColor`). `action` (a `TextAction` or button) sits at the end of the text row and wraps below it when narrow. Never `Card` or a hand-made `Surface` notice. |
| `EmptyState`, `EmptyCard` | `display/EmptyState.kt` | `EmptyState(icon, title, body, modifier, actionLabel = null, onAction = null)`: fills the area and centers a 64dp `RoundIcon` in `primary`, a `titleMedium` heading, a centered `bodyMedium` `onSurfaceVariant` body and, when both action params are set, a `PrimaryButton(fillWidth = false)`; used for an empty screen or list (Transactions, filtered Transactions, Categories, Recurring, Tags). In a lazy list give it a bounded height (`fillParentMaxHeight`). `EmptyCard(text, modifier, icon = null, actionLabel = null, onAction = null)`: a one-line note in a `GroupedCard`, `FinoraSpacing.card` padding, optional 20dp icon, `bodyMedium` `onSurfaceVariant`, `TextAction` when the action is set; used inside a screen for an empty section (Dashboard upcoming, filter sheet tags) or a search without results (Tags). Never a private empty column or `EmptyLine` / `NoResults` recipe. The Accounts mint empty card stays in its feature. |
| `WaveChart`                                            | `chart/WaveChart.kt`         | smooth area chart: `values`, `compare`, `zeroLine`, `selectedIndex`/`onSelect` (tap or hold-drag scrubs), `color`. `gestures: WaveGestures?` adds horizontal pan and pinch (vertical drags stay with the parent scroll); `sparkline = true` draws a bare 2dp line; `slide: (() -> Float)?` shifts the drawing sideways by a fraction of the width every frame, so paging can move the wave with the fingers. The canvas extends a 16dp **bleed** beyond its bounds so glow, halos and caps are never clipped; do not clip the parent. Draws in over 500ms, instantly when data changes during a gesture.                                                                                                                                        |
| `SplitBar`                                             | `chart/SplitBar.kt`          | `parts: List<Pair<Float, Color>>` normalised, rounded segments, 3dp gaps.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| Donut                                                  | `chart/Charts.kt`            | category ring with selection; legend rows always repeat the numbers as text.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |

Screen-level compositions that are reused inside one feature stay in that feature (e.g. `HomeChartPager`, `AmountKeypad`, `EditorShelf`). When a second feature needs one, move it into `designsystem/component/` with a catalog entry.

---

## 5. Motion

Motion is wanted; it is part of the Obsidian feel. All specs live in `FinoraMotion`; do not invent ad-hoc durations.

- **Named specs** (all in `FinoraMotion`, generic ones are functions so one name serves any type): `press`, `settle()` (critically damped spring, page dots), `tabSlide()` (spring, stiffness 500, Statistics tab underline), `bouncy`, `sheet`, `editorEnter()` (380ms), `editorExit()` (300ms; also the scrim fade-in), `fade()` (250ms), `reducedFade()` (150ms, the reduce-motion stand-in for a slide), `keyWash()` (220ms), `grow()` (450ms, ranking and split bars), `drill()` (280ms) and `drillOut()` (140ms). Only `navigation/NavTransitions.kt` keeps its own specs; a test fails on any other `tween(` / `spring(` in `ui/`.
- **Press**: `Modifier.pressScale(interactionSource)` scales to 0.96 with `FinoraMotion.press`. Applied to `PrimaryButton`, `SecondaryButton`, `SoftButton`, `TextAction`, `RoundIconButton`, `FilterPill`, `SmallPill`, `SegmentedPill` segments, clickable `ListRow`, Home quick actions and the FAB / speed-dial items. Keypad keys scale with their own circular wash.
- **Sheets**: `FinoraSheet` uses M3's `ModalBottomSheet` motion (slide + scrim fade, drag to dismiss). `FinoraMotion.sheet` (decelerating, 350ms) is used only by the editor shelf, which drags down to the keypad.
- **FAB**: extend/collapse on scroll, hide on fast fling, rotate + staggered speed dial (`FinoraMotion.bouncy`).
- **Charts**: wave draws in left to right (`CHART_DRAW_MS` = 500) on first show and data change; paging slides; the scrub marker glides on a spring; the live point pulses.
- **Numbers**: hero `AmountText` rolls on value change.
- **Lists**: Statistics drill-down slides horizontally; archived section and category tree expand in height; chevrons rotate with a spring; ranking bars and split bars grow.
- **Nav**: the active pill morphs between tabs; page dots stretch.
- **Haptics** (`LocalHapticFeedback`): tick on each wheel step, FAB open, Home page snap, keypad taps, and a confirm on editor save.
- **Reduce motion**: `rememberReduceMotion()` is true when `Settings.Global.ANIMATOR_DURATION_SCALE == 0`. Every animation must then be instant or a crossfade: use `snap()`, `EnterTransition.None` / `ExitTransition.None`, or a short fade. Previews render the final state (`LocalInspectionMode`). A new animation without this fallback is a bug.

---

## 6. Money rules (kept)

- **Native currency first.** If the shown accounts share one currency, amounts are exact and native. With mixed currencies the screen shows the display currency and marks every converted figure `≈` (the `resolveScope` rule). Converted values are always estimates (PRD 10.6 / NFR-14).
- **Every summary number is tappable** and opens the filtered transaction list or the detail behind it (income/expense/net, legend rows, account tiles, "See all").
- Amount colors: `finance.income` for positive, `finance.expense` for expense, `finance.negative` for below-zero totals.
- Warnings sit next to what they concern (outdated rates, partial conversion, schedules needing attention).
- A chart is never the only carrier of a number; it also has a `contentDescription` summary.

---

## 7. Accessibility

- Touch targets >= 48dp (`RoundIconButton` and segments have a 48dp hit area around a smaller visual; filter and color swatches likewise).
- Icon-only buttons have a `contentDescription`; decorative icons use `null`.
- Text contrast >= 4.5:1 in both themes (values in section 3).
- Section titles use `semantics { heading() }`; selectable rows expose `selected`, with `Role.Tab` / `Role.RadioButton` / `Role.Checkbox` as appropriate. `SelectableRow` stays clickable when disabled or locked so the reason can be revealed: it still reports `selected`, and its `stateDescription` is the `disabledReason`.
- The amount display is a polite live region.
- Motion respects the system animator scale (section 5).

---

## 8. Product decisions that override the PRD / templates

- No total balance on Home. Home shows the net-over-time wave with paging, quick actions, upcoming and recent activity.
- No greeting, avatar, notifications or "live sync" (local-only app).
