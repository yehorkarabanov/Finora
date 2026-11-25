# UI Components and Screen Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development
> (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox
> (`- [ ]`) syntax for tracking.

**Goal:** Every repeated UI recipe in `ui/` becomes one Finora component in `designsystem/`, every
call site is migrated, and `DesignSystemBoundaryTest` bans the bare M3 components so it stays that
way.

**Architecture:** Five PRs (A1-A5), one Part each below. Each Part adds a group of components,
migrates all their call sites in the same PR, and adds the bans to `DesignSystemBoundaryTest` once
the last site is gone. Behaviour that can be unit-tested on the JVM (source-scan bans, pure shape
and state helpers) is tested there; component interaction (taps, semantics, sizes) is tested with
Compose UI tests in `androidTest`; the look is checked in `ComponentCatalog` previews and on a
device.

**Tech Stack:** Kotlin 2.4.21, Jetpack Compose (BOM 2026.11.01), Material 3 (only inside
`designsystem/`), JUnit 4 (JVM), `ui-test-junit4` (androidTest), Gradle Kotlin DSL.

**Spec:** `docs/superpowers/specs/2026-11-25-ui-components-design.md` (facts and call-site
inventory: `docs/design-system-audit.md`; rules: `docs/ui-design-system.md`).

All source paths below are relative to `app/src/main/java/com/yehor/finora/`; test paths to
`app/src/`. Line numbers drift: find sites by the grep given, not by line.

## Global Constraints

- Colors only from `MaterialTheme.colorScheme`, `MaterialTheme.finance`, `finance.accent(...)`. No
  new colors.
- Mint fill only as `primaryContainer` + `finance.onMint`. `primary` is for text, icons, rings and
  the 12% soft tint.
- Dividers and outlines only `hairline(isDark)` (D2).
- Icons only from `AppIcons` (Material Icons Outlined; active tab icons Filled). A new glyph is a
  new `AppIcons` property from the same set and style.
- No knob parameters (`compact`, `inCard`, `style = 1..5`). Variants that look different are
  separate components.
- Every public component: `modifier: Modifier = Modifier`, theme colors only, 48dp touch target,
  `contentDescription` on icon-only buttons, semantics (`heading()`, `Role.*`, `selected`).
- `pressScale` and ripple are drawn on the visible shape, never on the 48dp hit box.
- Every animation has a reduce-motion fallback (`rememberReduceMotion()` → `snap()` / `None` /
  fade).
- Every new public component has an entry in the catalog (rendered from `ComponentCatalog()` in
  `catalog/ComponentCatalog.kt`), shown in both the light and the dark gallery preview.
- Strings in `res/values/strings.xml` and `res/values-ru/strings.xml`. Russian uses «тег», never
  «метка» (D9).
- `docs/ui-design-system.md` is updated in the same task that adds or changes a component.
- No visible change that does not follow from the spec (no layout shifts, no off-token spacing).
- Out of scope, do not touch: `ui/common/DatePickerDialogs.kt`, `DateRangePickerDialog.kt`,
  `DateTimePickerDialog.kt` (spec B); filter/statistics behaviour, D4, #46, #55, #56, #60, #77 (spec
  C); editor behaviour #19, #31, #34, #36, #37 (spec D). `TextField` (except search fields) and
  `Scaffold` stay.
- Gate for every PR: `./gradlew :app:testDebugUnitTest` green; catalog previews checked light and
  dark; touched screens checked on a device in both themes.
- Commits: conventional prefix as in history (`feat(ui):`, `refactor(ui):`, `test(ui):`); no
  `Co-Authored-By` trailer (owner's standing rule, see
  `docs/superpowers/plans/2026-11-11-ci-lint-hooks.md`).

## Review Focus

- **Long Russian nav labels** («Транзакции», «Статистика») under inactive icons: labels stay on one
  line (ellipsis if needed) and the bar stays 56dp. Test: Task 3 `long labels keep the bar at 56dp`.
- **Tapping a disabled or locked row more than once:** the reason stays visible (it must not toggle
  closed), and the value never changes. Test: Task 18 `second tap keeps the reason`.
- **Dismissing a destructive dialog with Back or a tap outside:** calls `onDismiss`, never
  `onConfirm`. Test: Task 10 `back dismisses without confirming`.
- **A `FinoraAlert` body taller than the screen** (`DeleteCategoryDialog` with many categories): the
  body scrolls and both buttons stay visible. Test: Task 10 `long body keeps actions visible`.
- **Large font scale (2.0) in a sheet header:** the header grows instead of clipping, and its height
  is still the same with and without the trailing action (#47). Test: Task 20
  `header height ignores trailing at font scale 2`.

---

## File Structure

New in `designsystem/`:

| File                                                                                                         | Holds                                                                                                                                          |
|--------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| `theme/Spacing.kt`                                                                                           | `FinoraSpacing`                                                                                                                                |
| `component/input/SmallPill.kt`                                                                               | `SmallPill`                                                                                                                                    |
| `component/input/SearchField.kt`                                                                             | `SearchField`                                                                                                                                  |
| `component/button/TextAction.kt`, `SecondaryButton.kt`, `SoftButton.kt`                                      | text, outlined and soft-tint buttons                                                                                                           |
| `component/dialog/FinoraDialogFrame.kt`                                                                      | `FinoraDialogFrame`, internal `DialogSurface`                                                                                                  |
| `component/dialog/FinoraAlert.kt`                                                                            | `FinoraAlert`, internal `FinoraAlertContent`                                                                                                   |
| `component/list/FinoraDivider.kt`                                                                            | `FinoraDivider`, `FinoraVerticalDivider`                                                                                                       |
| `component/list/SelectableRow.kt`                                                                            | `SelectableRow`, `RowControl`, internal `rowLook`                                                                                              |
| `component/list/SwitchRow.kt`, `ActionTile.kt`                                                               | rows and tiles                                                                                                                                 |
| `component/display/Badges.kt`                                                                                | `FinoraBadge`, `TintedBadge`                                                                                                                   |
| `component/display/StatusBanner.kt`                                                                          | `StatusBanner`, `BannerTone`                                                                                                                   |
| `component/display/EmptyState.kt`                                                                            | `EmptyState`, `EmptyCard`                                                                                                                      |
| `component/sheet/SheetHeader.kt`, `CurrencyPickerSheet.kt`                                                   | sheet parts                                                                                                                                    |
| `component/navigation/TopBar.kt`                                                                             | `TopBar` (moved from `ui/common/OrganizeTopBar.kt`)                                                                                            |
| `catalog/CatalogButtons.kt`, `CatalogDialogs.kt`, `CatalogDisplay.kt`, `CatalogLists.kt`, `CatalogSheets.kt` | catalog sections, each an `internal fun …Section()` called from `ComponentCatalog()`; keeps `ComponentCatalog.kt` from growing past ~400 lines |

Modified in `designsystem/`: `FilterPill.kt`, `RoundIconButton.kt`, `PrimaryButton.kt`,
`GroupedCard.kt` (+ `sliceShape`), `RoundIcon.kt`, `FinoraNavBar.kt`, `Motion.kt`, `Theme.kt`,
`FinanceColors.kt` (`SOFT_TINT_ALPHA`), `ComponentCatalog.kt` (new section calls; raise the two
previews' `heightDp` as sections are added).

Tests: `test/java/com/yehor/finora/designsystem/DesignSystemBoundaryTest.kt` (extended every Part),
`test/.../designsystem/component/list/SliceShapeTest.kt`, `RowLookTest.kt`,
`test/.../designsystem/component/sheet/CurrencyFilterTest.kt`, and Compose tests under
`androidTest/java/com/yehor/finora/designsystem/component/<package>/`.

Run a single Compose test class (device or emulator attached):
`./gradlew :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=<fqcn>"`

Compose tests wrap content in `PreviewTheme(dark = false) { … }` and use `createComposeRule()`, like
`androidTest/.../ui/navigation/FinoraNavDisplayTest.kt`.

---

## Part A1: Foundation (PR A1)

Closes #9, #10, #11, #20, #44. No new bans (table §6).

### Task 1: Boundary-test helpers and `SmallPill`

**Files:**

- Modify: `test/java/com/yehor/finora/designsystem/DesignSystemBoundaryTest.kt`
- Create: `designsystem/component/input/SmallPill.kt`
- Modify: `ui/operations/EditFormComponents.kt` (delete `SmallPill`),
  `ui/accounts/AccountEditScreen.kt`, `ui/operations/DetailsAmountHeader.kt`,
  `ui/operations/TransferDetails.kt`, `ui/operations/TransferForm.kt`,
  `ui/recurring/RecurringEditScreen.kt`
- Modify: `designsystem/catalog/ComponentCatalog.kt` (`ControlsSection`), `docs/ui-design-system.md`
  §2, §4

**Interfaces:**

- Produces (test file, private): `const val UI = "src/main/java/com/yehor/finora/ui"`,
  `uiFiles(): List<File>` (= `kt(UI)`), `BANNED_M3: List<String>` (empty now),
  `SPEC_B_EXEMPT: Map<String, Set<String>>`, `RETIRED_RECIPES: List<String>`,
  `m3ImportViolations(banned, exempt): List<String>` (entries `"File.kt: Name"`),
  `declaringFiles(name): List<String>` (ui files containing `fun <name>(`, any visibility, optional
  type params). Every later task appends to `BANNED_M3` / `RETIRED_RECIPES`.
- Produces:
  `fun SmallPill(label: String?, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null)`
  in `designsystem.component.input`. `label = null` with an `icon` is the icon-only pill; the caller
  then sets `contentDescription` via `modifier.semantics` (the clear-amount pill in
  `QuickAmountRow`).

- [ ] **Step 1: Add the helpers and the failing tests**

```kotlin
private val BANNED_M3 = listOf<String>()
// Spec B owns the picker dialogs; their TextButtons go when those files are deleted.
private val SPEC_B_EXEMPT = mapOf(
    "TextButton" to setOf(
        "DatePickerDialogs.kt",
        "DateRangePickerDialog.kt",
        "DateTimePickerDialog.kt"
    ),
)
private val RETIRED_RECIPES = listOf("SmallPill")

@Test
fun `ui imports no banned material3 components`() =
    assertEquals(emptyList<String>(), m3ImportViolations(BANNED_M3, SPEC_B_EXEMPT))

@Test
fun `ui declares no retired recipes`() =
    assertEquals(
        emptyList<String>(),
        RETIRED_RECIPES.flatMap { n -> declaringFiles(n).map { "$it: $n" } })

@Test
fun `ui imports no material icons`() =
    assertEquals(
        emptyList<String>(),
        uiFiles().filter { f ->
            f.readLines().any { it.trim().startsWith("import androidx.compose.material.icons") }
        }.map { it.name })
```

`m3ImportViolations` matches whole lines `import androidx.compose.material3.<Name>` exactly (so
`ButtonDefaults` never matches `Button`). `declaringFiles` uses
`Regex("""\bfun\s+(<[^>]+>\s*)?${Regex.escape(name)}\s*\(""")`.

- [ ] **Step 2: Run, expect `ui declares no retired recipes` to FAIL with
  `EditFormComponents.kt: SmallPill`**

Run:
`./gradlew :app:testDebugUnitTest --tests "com.yehor.finora.designsystem.DesignSystemBoundaryTest"`

- [ ] **Step 3: Implement `SmallPill` and move the 8 call sites**

Outer box: `heightIn(min = 48.dp)` +
`clickable(interactionSource, indication = null, role = Role.Button)`. Inner pill:
`heightIn(min = 32.dp)`, `pressScale(interaction)`, `clip(PillShape)`, `surfaceContainerLow`,
`hairline`, `indication(interaction, ripple())`, 14dp horizontal padding; text
`AmountStyle.copy(fontSize = 14.sp)` `onSurface`; icon 16dp (`IconSize.Small`) after the text. Same
pattern as `SegmentedPill`.

- [ ] **Step 4: Add `SmallPill("+10 ₴")` and an icon-only `SmallPill(null, icon = AppIcons.Close)`to
  `ControlsSection`; add `SmallPill` to doc §2 `input/` and a §4 row**

- [ ] **Step 5: Run the boundary test, expect PASS; then `./gradlew :app:testDebugUnitTest` green**

- [ ] **Step 6: Commit** `feat(ui): SmallPill in the design system with inner ripple (#9)`

### Task 2: `FilterPill` and `RoundIconButton` press feedback on the visible shape

**Files:**

- Modify: `designsystem/component/input/FilterPill.kt`,
  `designsystem/component/button/RoundIconButton.kt`, `designsystem/theme/FinanceColors.kt`
- Create test: `androidTest/java/com/yehor/finora/designsystem/component/input/FilterPillTest.kt`
- Modify: `ComponentCatalog.kt` `ControlsSection`, doc §4 rows

**Interfaces:**

- Produces:
  `FilterPill(label, active, onClick, modifier, onClear: (() -> Unit)? = null, leadingIcon: ImageVector? = null, trailingIcon: ImageVector? = null)`.
- Produces: `const val SOFT_TINT_ALPHA = 0.12f` in `designsystem.theme` (used by `FilterPill`active,
  `SoftButton`, `TintedBadge`).

- [ ] **Step 1: Write the failing Compose test**

```kotlin
@Test
fun `pill has a 48dp touch target`() {
    rule.setContent { PreviewTheme(false) { FilterPill("Food", active = false, onClick = {}) } }
    rule.onNodeWithText("Food").assertTouchHeightIsEqualTo(48.dp)
}
@Test
fun `clear is a separate target`() {
    var clicks = 0;
    var clears = 0
    rule.setContent {
        PreviewTheme(false) {
            FilterPill(
                "Food",
                true,
                { clicks++ },
                onClear = { clears++ })
        }
    }
    rule.onNodeWithContentDescription(context.getString(R.string.filter_clear)).performClick()
    assertEquals(0, clicks); assertEquals(1, clears)
}
@Test
fun `trailing icon shows`() {
    rule.setContent {
        PreviewTheme(false) {
            FilterPill(
                "Accounts",
                false,
                {},
                trailingIcon = AppIcons.Dropdown
            )
        }
    }
    rule.onNodeWithText("Accounts").assertIsDisplayed()  // and no crash with icon slot
}
```

`context` = `InstrumentationRegistry.getInstrumentation().targetContext`.

- [ ] **Step 2: Run `FilterPillTest`, expect FAIL** (`trailingIcon` does not compile)

- [ ] **Step 3: Implement**

`FilterPill`: outer 48dp box `clickable(interaction, indication = null, role = Role.Button)` with no
`clip`/`pressScale`; inner pill `height(32.dp)`, `pressScale(interaction)`, `clip(PillShape)`,
`indication(interaction, ripple())`; active fill `primary.copy(alpha = SOFT_TINT_ALPHA)` with **no**
border; inactive `surfaceContainer` + `hairline`. Icons 16dp, tinted like the label, 4dp from it.
`RoundIconButton`: move `pressScale`, `clip`, ripple onto the inner 40dp circle; the 48dp box keeps
`clickable(indication = null)` and the 38% alpha.

- [ ] **Step 4: Run `FilterPillTest`, expect PASS; catalog shows FilterPill with leading and
  trailing icons**

- [ ] **Step 5: Commit**
  `fix(ui): FilterPill and RoundIconButton ripple on the visible shape (#10, #11)`

### Task 3: `FinoraNavBar` labels under inactive icons (D6, #44)

**Files:**

- Modify: `designsystem/component/navigation/FinoraNavBar.kt`
- Create test: `androidTest/.../designsystem/component/navigation/FinoraNavBarTest.kt`
- Modify: doc §4 `FinoraNavBar` row

**Interfaces:** `FinoraNavBar` signature unchanged.

- [ ] **Step 1: Write the failing test**

```kotlin
private val ru = listOf("Обзор", "Транзакции", "Счета", "Статистика").map {
    NavBarItem(
        it,
        AppIcons.NavDashboard,
        AppIcons.NavDashboardSelected
    )
}

@Test
fun `every tab shows its label`() {
    rule.setContent { PreviewTheme(false) { FinoraNavBar(ru, selectedIndex = 0, onSelect = {}) } }
    ru.forEach { rule.onNodeWithText(it.label).assertIsDisplayed() }
}
@Test
fun `long labels keep the bar at 56dp`() {
    rule.setContent {
        PreviewTheme(false) {
            Box(Modifier.width(360.dp)) {
                FinoraNavBar(
                    ru,
                    0,
                    {},
                    Modifier.testTag("bar")
                )
            }
        }
    }
    rule.onNodeWithTag("bar").assertHeightIsEqualTo(56.dp)
}
@Test
fun `inactive label is read once`() {
    rule.setContent { PreviewTheme(false) { FinoraNavBar(ru, 0, {}) } }
    rule.onAllNodesWithText("Счета").assertCountEquals(1)
    rule.onAllNodesWithContentDescription("Счета").assertCountEquals(0)  // icon is decorative now
}
```

- [ ] **Step 2: Run, expect `every tab shows its label` to FAIL** (inactive tabs have no text)

- [ ] **Step 3: Implement**: inactive item = `Column` of the 20dp icon (`contentDescription = null`)
  and `Text(label, labelSmall, maxLines = 1, overflow = Ellipsis)`; active pill unchanged. Bar
  height stays 56dp. Update the KDoc.

- [ ] **Step 4: Run, expect PASS; check the nav bar on a device in both themes (FAB, content padding
  unchanged)**

- [ ] **Step 5: Commit** `feat(ui): nav bar labels under inactive tabs (#44)`

### Task 4: `GroupedCard(color)`; delete `RecurringCard`

**Files:**

- Modify: `designsystem/component/list/GroupedCard.kt`, `ui/recurring/RecurringUi.kt` (delete
  `RecurringCard`), `ui/recurring/RecurringScreen.kt`, `ui/recurring/RecurringDetailScreen.kt`,
  `DesignSystemBoundaryTest.kt`, doc §4

**Interfaces:** Produces
`GroupedCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable ColumnScope.() -> Unit)`.

- [ ] **Step 1: Append `"RecurringCard"` to `RETIRED_RECIPES`; run the boundary test, expect FAIL
  `RecurringUi.kt: RecurringCard`**
- [ ] **Step 2: Add `color` to `GroupedCard`; replace every `RecurringCard` use (grep
  `RecurringCard`): default-color ones → `GroupedCard(Modifier.fillMaxWidth())`, `errorContainer`
  ones → `GroupedCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.errorContainer)` (
  they become `StatusBanner` in Task 15). Delete `RecurringCard`.**
- [ ] **Step 3: Run the boundary test, expect PASS; Recurring list and detail look unchanged on
  device**
- [ ] **Step 4: Commit** `refactor(ui): GroupedCard color replaces RecurringCard`

### Task 5: `RoundIcon(container, shape)`; hand-made icon circles

**Files:**

- Modify: `designsystem/component/list/RoundIcon.kt`, `ComponentCatalog.kt` `ListSection`, doc §4
- Modify (icon-in-a-tinted-circle sites): `ui/accounts/AccountComponents.kt`, `ui/common/Pickers.kt`
  (the icon circle near :69, not the color swatches), `ui/common/TagComponents.kt`,
  `ui/operations/CategoryFilterSheet.kt`, `ui/operations/TagFilterSheet.kt`, plus any other
  `Box(size + background(…, CircleShape)) { Icon }` found by `grep -rn "CircleShape" ui`

**Interfaces:** Produces
`RoundIcon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 38.dp, container: Color = tint.copy(alpha = 0.16f), shape: Shape = CircleShape)`
and `val TileIconShape = RoundedCornerShape(12.dp)` in `RoundIcon.kt` (account tiles).

- [ ] **Step 1: Add the parameters and `TileIconShape`; catalog shows a neutral (
  `container = surfaceContainerHighest`) circle and a `TileIconShape` tile**
- [ ] **Step 2: Replace each hand-made circle with `RoundIcon`, passing its current size, container
  and shape, so it looks the same. Color swatches and the swatch check mark are not icon badges:
  leave them.**
- [ ] **Step 3: `./gradlew :app:testDebugUnitTest` green; affected screens look unchanged on
  device**
- [ ] **Step 4: Commit** `refactor(ui): RoundIcon container and shape replace hand-made circles`

### Task 6: Recurring amounts through `AmountText` (#20)

**Files:** Modify `ui/recurring/RecurringScreen.kt`, `ui/recurring/RecurringDetailScreen.kt`,
`DesignSystemBoundaryTest.kt`

- [ ] **Step 1: Write the failing test**

```kotlin
@Test
fun `recurring renders amounts with AmountText`() =
    assertEquals(
        emptyList<String>(),
        kt("$UI/recurring").filter { "AmountStyle" in it.readText() }.map { it.name })
```

- [ ] **Step 2: Run, expect FAIL listing `RecurringScreen.kt`, `RecurringDetailScreen.kt`**
- [ ] **Step 3: Replace each `Text(…, style = AmountStyle…)` with
  `AmountText(text, style = <same style>, color = <same color>, animate = false)`; drop the
  `AmountStyle` imports**
- [ ] **Step 4: Run, expect PASS; cents render small in the recurring list and detail on device**
- [ ] **Step 5: Commit** `fix(ui): recurring amounts with small cents (#20)`

### Task 7: `PrimaryButton(inverted)`

**Files:** Modify `designsystem/component/button/PrimaryButton.kt`,
`ui/accounts/AccountComponents.kt` (empty-state `Button`), catalog `ControlsSection` (on a
`primaryContainer` box), doc §4

**Interfaces:** Produces
`PrimaryButton(text, onClick, modifier, enabled = true, destructive = false, fillWidth = true, inverted = false)`.
Inverted: container `finance.onMint`, content `colorScheme.primaryContainer`, no glow shadow.

- [ ] **Step 1: Add `inverted`; replace the `Button` in the Accounts empty-state card with
  `PrimaryButton(…, inverted = true)` keeping its current width**
- [ ] **Step 2: `./gradlew :app:testDebugUnitTest` green; Accounts empty state on device in both
  themes: dark pill, mint text**
- [ ] **Step 3: Commit** `feat(ui): inverted PrimaryButton for the Accounts empty state`

### Task 8: `FinoraSpacing`, drop dynamic color, A1 doc sync

**Files:**

- Create: `designsystem/theme/Spacing.kt`
- Modify: `designsystem/theme/Theme.kt`; screen-margin sites (candidates from `grep -rn "18.dp" ui`:
  `DashboardScreen`, `StatisticsScreen`, `StatisticsHeader`, `TransactionsList`,
  `TransactionsScreen`, `TransactionsFilters`, `AccountsScreen`, `AccountDetailScreen`,
  `CategoriesScreens`, `FormComponents`, `CsvExportScreen`, `DataContent`, `MoreSheet`,
  `RecurringScreen`, `RecurringDetailScreen`, `SettingsScreen`, `TagsScreen`, `KeypadScreen`,
  preview files)
- Modify: `docs/ui-design-system.md` §2 (`Spacing.kt`), §3 Theme (fixed schemes, no `dynamicColor`),
  §3 Shape and spacing, §4 `FinoraSheet` row, §5 Sheets

**Interfaces:** Produces
`object FinoraSpacing { val screen: Dp = 20.dp; val card: Dp = 16.dp; val row: Dp = 14.dp }` and
`FinoraTheme(themeMode: ThemeMode, content: @Composable () -> Unit)`.

- [ ] **Step 1: `grep -rn "dynamicColor" app/src` shows only `Theme.kt`; remove the parameter and
  the dynamic branch (and the now-unused imports)**
- [ ] **Step 2: Add `FinoraSpacing`; replace 18dp and 20dp *horizontal screen margins* (padding /
  `contentPadding` against the screen edge) with `FinoraSpacing.screen`. Other 18dp values (icon
  sizes, radii, gaps) stay.**
- [ ] **Step 3: Doc: §3 spacing → `FinoraSpacing.screen` 20 / `card` 16 / `row` 14; §5 →
  `FinoraMotion.sheet` is used only by the editor shelf, `FinoraSheet` uses M3's motion; §4
  `FinoraSheet` behaviour wording (D1 wording comes in Task 11)**
- [ ] **Step 4: `./gradlew :app:testDebugUnitTest` green; screens that moved from 18 to 20dp checked
  on device**
- [ ] **Step 5: Commit** `feat(ui): FinoraSpacing tokens and fixed theme schemes`

---

## Part A2: Dialogs and actions (PR A2)

Bans after this Part: `AlertDialog`, `TextButton` (spec-B pickers exempt), `OutlinedButton`,
`Button`.

### Task 9: `TextAction`, `SecondaryButton`, `SoftButton`

**Files:**

- Create: `designsystem/component/button/TextAction.kt`, `SecondaryButton.kt`, `SoftButton.kt`,
  `designsystem/catalog/CatalogButtons.kt`
- Create test: `androidTest/.../designsystem/component/button/ButtonsTest.kt`
- Modify: `ComponentCatalog.kt` (call `ButtonsSection()`), doc §2, §4

**Interfaces:**

-
`fun TextAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, destructive: Boolean = false, enabled: Boolean = true)`:
pill-shaped text button, `primary` text (`error` when destructive), `labelLarge`, 48dp min height.
-
`fun SecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true)`:
52dp pill (same height as `PrimaryButton`), transparent fill, `hairline()` outline, `onSurface`text;
width from `modifier`.
-
`fun SoftButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null)`:
36dp visible pill in a 48dp target, `primary` content on `primary.copy(alpha = SOFT_TINT_ALPHA)`,
ripple and `pressScale` on the pill.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test
fun `actions have 48dp targets and fire`() {
    var n = 0
    rule.setContent {
        PreviewTheme(false) {
            Column {
                TextAction("Undo", { n++ }); SecondaryButton("Skip", { n++ }); SoftButton(
                "Restore",
                { n++ },
                icon = AppIcons.Resume
            )
            }
        }
    }
    listOf("Undo", "Skip", "Restore").forEach {
        rule.onNodeWithText(it).assertHeightIsAtLeast(48.dp).performClick()
    }
    assertEquals(3, n)
}
@Test
fun `disabled TextAction ignores taps`() {
    var n = 0
    rule.setContent { PreviewTheme(false) { TextAction("Undo", { n++ }, enabled = false) } }
    rule.onNodeWithText("Undo").assertIsNotEnabled().performClick(); assertEquals(0, n)
}
```

- [ ] **Step 2: Run `ButtonsTest`, expect FAIL (unresolved references)**
- [ ] **Step 3: Implement the three buttons; `ButtonsSection` shows each (TextAction also
  destructive and disabled)**
- [ ] **Step 4: Run `ButtonsTest`, expect PASS; catalog light/dark checked**
- [ ] **Step 5: Commit** `feat(ui): TextAction, SecondaryButton and SoftButton`

### Task 10: `FinoraDialogFrame` and `FinoraAlert`

**Files:**

- Create: `designsystem/component/dialog/FinoraDialogFrame.kt`, `FinoraAlert.kt`,
  `designsystem/catalog/CatalogDialogs.kt`
- Create test: `androidTest/.../designsystem/component/dialog/FinoraAlertTest.kt`
- Modify: `ComponentCatalog.kt`, doc §2 (`dialog/`), §4

**Interfaces:**

-
`fun FinoraDialogFrame(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)`:
`androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss)` around
`internal fun DialogSurface(modifier, content)`: `RoundedCornerShape(28.dp)`, `surfaceContainer`,
`hairline`, 24dp padding.
-
`fun FinoraAlert(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit, confirmLabel: String, modifier: Modifier = Modifier, text: String? = null, dismissLabel: String? = stringResource(R.string.action_cancel), destructive: Boolean = false, icon: ImageVector? = null, body: (@Composable () -> Unit)? = null)`.
Content is `internal fun FinoraAlertContent(…)` (same parameters) so the catalog can draw it without
a window. Layout: optional `RoundIcon(icon, primary or error)`, title `headlineSmall` with
`heading()`, `text` (`bodyMedium`, `onSurfaceVariant`) and/or `body` in a
`weight(1f, fill = false)` + `verticalScroll` column, then a bottom-end row:
`TextAction(dismissLabel, onDismiss)` (omitted when null) and
`TextAction(confirmLabel, onConfirm, destructive = destructive)`. Back, outside tap and the cancel
button all call `onDismiss`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test
fun `cancel calls onDismiss`() { /* FinoraAlert("Delete?", onConfirm = { c++ }, onDismiss = { d++ }, confirmLabel = "Delete", destructive = true); click "Cancel" → d == 1, c == 0 */
}
@Test
fun `null dismissLabel removes the second button`() { /* dismissLabel = null → onNodeWithText("Cancel").assertDoesNotExist() */
}
@Test
fun `back dismisses without confirming`() { /* Espresso.pressBack() → d == 1, c == 0 */
}
@Test
fun `long body keeps actions visible`() {
    rule.setContent {
        PreviewTheme(false) {
            FinoraAlert(
                "Pick",
                {},
                {},
                "OK",
                body = { Column { repeat(80) { Text("Row $it") } } })
        }
    }
    rule.onNodeWithText("OK").assertIsDisplayed(); rule.onNodeWithText("Cancel").assertIsDisplayed()
}
```

Write the three commented tests out in full in the same style as the last one ("Cancel" is
`R.string.action_cancel` from `targetContext`).

- [ ] **Step 2: Run `FinoraAlertTest`, expect FAIL (unresolved)**
- [ ] **Step 3: Implement; `DialogsSection` shows `FinoraAlertContent` plain, destructive with icon,
  and with `dismissLabel = null`**
- [ ] **Step 4: Run, expect PASS**
- [ ] **Step 5: Commit** `feat(ui): FinoraDialogFrame and FinoraAlert`

### Task 11: Migrate every dialog

**Files:**

- Modify: `ui/accounts/AccountDetailScreen.kt` (2), `ui/categories/CategoriesScreens.kt`
  (delete-category dialog with radio list → `body`; custom dialog near :559 → `FinoraDialogFrame`),
  `ui/operations/TransactionEditScreen.kt` (3), `ui/operations/TransferForm.kt` (3),
  `ui/recurring/RecurringDetailScreen.kt` (5, incl. the error dialog with `dismissLabel = null` and
  the Resume dialog), `ui/recurring/RecurringEditScreen.kt` (delete `RecurringAlert`, 4 uses),
  `ui/tags/TagsScreen.kt` (1), `ui/data/RestoreDialogs.kt` (frame from `surfaceContainerHigh` →
  `FinoraDialogFrame`)
- Modify: `DesignSystemBoundaryTest.kt`; doc §4 `FinoraSheet` row → "dialogs for confirmations
  (`FinoraAlert`), choosing in sheets" (D1)

- [ ] **Step 1: Append `"AlertDialog"` to `BANNED_M3` and `"RecurringAlert"` to `RETIRED_RECIPES`;
  run the boundary test, expect FAIL listing the 7 files and `RecurringAlert`**
- [ ] **Step 2: Replace each `AlertDialog` with `FinoraAlert` (title, text, labels, `destructive`for
  delete/discard actions) keeping current callbacks. Where cancel and dismiss must differ, add
  `onCancel: (() -> Unit)? = null` to `FinoraAlert` and a test for it in `FinoraAlertTest`;
  otherwise do not add it.**
- [ ] **Step 3: Resume dialog in `RecurringDetailScreen`: `FinoraDialogFrame` + a private
  `DialogActionsColumn` in that file (`PrimaryButton`, `SecondaryButton`, `TextAction`, stacked,
  full width). Keep it private unless a second 3-action dialog turns up (then promote it to
  `component/dialog/` with catalog and doc).**
- [ ] **Step 4: Run the boundary test, expect PASS; open every migrated dialog on device in both
  themes**
- [ ] **Step 5: Commit** `refactor(ui): all dialogs on FinoraAlert and FinoraDialogFrame`

### Task 12: Migrate `TextButton`, `OutlinedButton`, `Button`; soft actions

**Files:**

- Modify (TextButton outside dialogs, grep `import androidx.compose.material3.TextButton`):
  `DashboardScreen`, `AccountDetailScreen`, `AccountAnalyticsScreen`, `AnalyticsComponents`,
  `CategoriesScreens`, `ExpenseIncomeDetails`, `FilterSheetComponents`, `TransactionFilterSheet`,
  `EditFormComponents`, `RecurringUi`, `RestoreDialogs`, `TransactionEditScreen`, `TransferForm`,
  `RecurringDetailScreen`, `RecurringEditScreen`, `TagsScreen`
- Modify: `ui/data/RestoreDialogs.kt`, `ui/recurring/RecurringDetailScreen.kt` (`OutlinedButton` →
  `SecondaryButton`); `ui/categories/CategoriesScreens.kt` (`Button` →
  `PrimaryButton(destructive = true, fillWidth = false)`); `ui/accounts/AccountsScreen.kt` "Restore"
  and `ui/recurring/RecurringUi.kt` "Resume" chips → `SoftButton`
- Modify: `DesignSystemBoundaryTest.kt`

- [ ] **Step 1: Append `"TextButton", "OutlinedButton", "Button"` to `BANNED_M3`; run, expect FAIL
  listing the files above (the three spec-B picker files are exempt)**
- [ ] **Step 2: Replace each with the matching component (`TextAction` keeps `destructive` where the
  text was `error`), keeping labels and callbacks**
- [ ] **Step 3: Run the boundary test, expect PASS; `./gradlew :app:testDebugUnitTest` green;
  touched screens checked on device**
- [ ] **Step 4: Commit** `refactor(ui): text, outlined and soft actions from the design system`

---

## Part A3: Display (PR A3)

Bans after this Part: `HorizontalDivider`, `VerticalDivider`, `Card`, `TopAppBar`, `IconButton`,
`Switch`.

### Task 13: `FinoraDivider`, `FinoraVerticalDivider`

**Files:**

- Create: `designsystem/component/list/FinoraDivider.kt`, `designsystem/catalog/CatalogLists.kt`
- Modify: all `HorizontalDivider` files (grep the import: `AccountDetailScreen`, `AccountsScreen`,
  `AccountAnalyticsScreen`, `AnalyticsComponents`, `CategoriesScreens`, `DataContent`,
  `RestoreDialogs`, `EditFormComponents`, `RecurringDetailScreen`, `RecurringScreen`,
  `SettingsScreen`, `TagsScreen`); retire `ShelfDivider` (`EditFormComponents`, used in
  `AccountEditScreen`, `CategoryFormScreen`, `EntityPickers`, `ExpenseIncomeDetails`,
  `TransferDetails`, `RecurringEditScreen`), `SettingsDivider` (`SettingsScreen`), `RowDivider`
  (`AccountsScreen`, `TransactionsFilters`, used in `TransactionsList`), `FigureDivider`
  (`StatisticsTags`), `SummaryDivider` (`TransactionsList`)
- Modify: `DesignSystemBoundaryTest.kt`, `ComponentCatalog.kt`, doc

**Interfaces:** `fun FinoraDivider(modifier: Modifier = Modifier, start: Dp = 0.dp, end: Dp = 0.dp)`
(1px `hairline` color, full width minus insets);
`fun FinoraVerticalDivider(modifier: Modifier = Modifier, height: Dp)` (1px wide).

- [ ] **Step 1: Append `"HorizontalDivider", "VerticalDivider"` to `BANNED_M3` and
  `"ShelfDivider", "SettingsDivider", "RowDivider", "FigureDivider", "SummaryDivider"` to
  `RETIRED_RECIPES`; run, expect FAIL**
- [ ] **Step 2: Implement both; catalog shows a `GroupedCard` of three `ListRow`s with
  `FinoraDivider(start = 62.dp, end = 14.dp)` and a row of figures split by`FinoraVerticalDivider`**
- [ ] **Step 3: Migrate every site, carrying over its current insets (none, 14/14, 16/16, 14/0,
  62/14). Color changes to `hairline` (D2); nothing else moves.**
- [ ] **Step 4: Run, expect PASS; touched screens on device**
- [ ] **Step 5: Commit** `refactor(ui): one hairline divider everywhere`

### Task 14: `FinoraBadge`, `TintedBadge`

**Files:**

- Create: `designsystem/component/display/Badges.kt`, `designsystem/catalog/CatalogDisplay.kt`
- Modify: `ui/accounts/AccountComponents.kt` (`AccountPill`), `ui/common/EntityPickers.kt`
  (`PickerBadge`), `ui/settings/SettingsScreen.kt` (`SettingsBadge`),`ui/recurring/RecurringUi.kt` +
  `RecurringDetailScreen.kt` (`RecurringPill`),`ui/common/TransactionRow.kt` (private `TagChip`),
  `ui/categories/CategoryComponents.kt`(`CategoryPill`), `ui/analytics/AnalyticsSections.kt`
  (`PercentBadge`),`ui/common/TagComponents.kt` (`TagChip` with `onRemove` → drawn on a badge +
  `RoundIconButton`)
- Modify: `ui/operations/EditFormComponents.kt`: rename its `AccountPill` → `AccountSelectorPill`
  (spec 4.3, done now so `AccountPill` can be retired)
- Modify: `DesignSystemBoundaryTest.kt`, `ComponentCatalog.kt`, doc

**Interfaces:**

- `fun FinoraBadge(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null)`:
  `onSurfaceVariant` on `surfaceContainerHighest`, `PillShape`, `labelSmall`, padding 8dp × 3dp,
  icon 12dp + 4dp gap. One size.
-
`fun TintedBadge(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null)`:
same geometry; fill `color.copy(alpha = SOFT_TINT_ALPHA)`; text
`MaterialTheme.textAccent(color, base = <surface it sits on, default surfaceContainer>, tintAlpha = SOFT_TINT_ALPHA)`.

- [ ] **Step 1: Append
  `"AccountPill", "PickerBadge", "SettingsBadge", "RecurringPill", "PercentBadge", "CategoryPill"`to
  `RETIRED_RECIPES`, and add the test below; run, expect FAIL**

```kotlin
@Test
fun `transaction row has no own TagChip`() =
    assertFalse("TransactionRow.kt" in declaringFiles("TagChip"))
```

- [ ] **Step 2: Implement; catalog shows both badges with and without icon, `TintedBadge` in three
  palette colors**
- [ ] **Step 3: Migrate the sites. `StatisticsTags.TagChip`: if it is a read-only badge, migrate it
  too; if it is interactive, leave it.**
- [ ] **Step 4: Run, expect PASS; badges on device in both themes**
- [ ] **Step 5: Commit** `refactor(ui): FinoraBadge and TintedBadge replace local badges`

### Task 15: `StatusBanner`

**Files:**

- Create: `designsystem/component/display/StatusBanner.kt`
- Modify: `ui/accounts/AccountDetailScreen.kt` (archived banner),
  `ui/analytics/AccountAnalyticsScreen.kt` (`Card`), `ui/recurring/RecurringScreen.kt`,
  `ui/recurring/RecurringDetailScreen.kt` (the two `errorContainer` `GroupedCard`s from Task 4),
  `ui/data/RestoreDialogs.kt` (`BackedUpChip`)
- Modify: `DesignSystemBoundaryTest.kt`, `CatalogDisplay.kt`, doc

**Interfaces:** `enum class BannerTone { Neutral, Error }`;
`fun StatusBanner(text: String, modifier: Modifier = Modifier, tone: BannerTone = BannerTone.Neutral, icon: ImageVector? = null, action: (@Composable () -> Unit)? = null)`.
Neutral: `secondaryContainer` / `onSecondaryContainer`; Error: `errorContainer` /`onErrorContainer`.
`GroupedCardShape`, `FinoraSpacing.card` padding, icon 20dp, `action` (a`TextAction` or
`PrimaryButton`) at the end, wrapping below the text when narrow.

- [ ] **Step 1: Append `"Card"` to `BANNED_M3` and `"BackedUpChip"` to `RETIRED_RECIPES`; run,
  expect FAIL**
- [ ] **Step 2: Implement; catalog shows both tones with icon and with a `TextAction`**
- [ ] **Step 3: Migrate the 5 sites**
- [ ] **Step 4: Run, expect PASS; banners on device**
- [ ] **Step 5: Commit** `feat(ui): StatusBanner for status and error notes`

### Task 16: `ActionTile`, `SwitchRow`

**Files:**

- Create: `designsystem/component/list/ActionTile.kt`, `SwitchRow.kt`
- Modify: `ui/navigation/MoreSheet.kt` (`OrganizeTile`), `ui/recurring/RecurringDetailScreen.kt`
  (tiles), `ui/analytics/StatisticsHeader.kt`, `ui/operations/EditFormComponents.kt` (`Switch`)
- Modify: `DesignSystemBoundaryTest.kt`, `CatalogLists.kt`, doc

**Interfaces:**

-
`fun ActionTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier)`:
`surfaceContainer` + `hairline`, `MaterialTheme.shapes.small` (16dp), `RoundIcon(icon, primary)`
above `labelLarge`, `pressScale` + ripple on the tile, `Role.Button`.
-
`fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, subtitle: String? = null)`:
`ListRow` with the M3 `Switch(checked, onCheckedChange = null)` trailing; the whole row is
`toggleable(role = Role.Switch)`.

- [ ] **Step 1: Append `"Switch"` to `BANNED_M3` and `"OrganizeTile"` to `RETIRED_RECIPES`; run,
  expect FAIL**
- [ ] **Step 2: Implement; catalog entries; migrate the sites**
- [ ] **Step 3: Run, expect PASS; More sheet and Recurring detail on device**
- [ ] **Step 4: Commit** `feat(ui): ActionTile and SwitchRow`

### Task 17: `TopBar`; `IconButton` → `RoundIconButton`

**Files:**

- Create: `designsystem/component/navigation/TopBar.kt` (body of `ui/common/OrganizeTopBar.kt`);
  delete `ui/common/OrganizeTopBar.kt`
- Modify (`OrganizeTopBar` users): `CategoriesScreens`, `FormComponents`, `CsvExportScreen`,
  `DataContent`, `RecurringDetailScreen`, `RecurringScreen`, `SettingsScreen`, `TagsScreen`;
  (`TopAppBar`): `AccountDetailScreen`, `AccountAnalyticsScreen`
- Modify (`IconButton`, grep the import): `AccountDetailScreen`, `AccountAnalyticsScreen`,
  `AnalyticsComponents` (incl. period switch), `CategoriesScreens`, `EntityPickers`,
  `CategoryFilterSheet`, `EditFormComponents`, `FilterSheetComponents`, `TransactionsFilters`,
  `SettingsScreen`, `TagsScreen`. Search-field clear buttons become
  `RoundIconButton(AppIcons.Close, …)` now; `SearchField` replaces them in Task 21.
- Modify: `DesignSystemBoundaryTest.kt`, catalog `NavigationSection`, doc §2, §4

**Interfaces:**
`fun TopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {})`
in `designsystem.component.navigation` (consumes the status-bar inset, as today).

- [ ] **Step 1: Append `"TopAppBar", "IconButton"` to `BANNED_M3` and `"OrganizeTopBar"` to
  `RETIRED_RECIPES`; run, expect FAIL**
- [ ] **Step 2: Move the top bar; replace both `TopAppBar`s (actions become `RoundIconButton`s with
  `contentDescription`)**
- [ ] **Step 3: Replace every `IconButton { Icon(…) }` with
  `RoundIconButton(icon, contentDescription, onClick)`**
- [ ] **Step 4: Run, expect PASS; `./gradlew :app:testDebugUnitTest` green; Account detail and
  Account statistics on device**
- [ ] **Step 5: Commit** `refactor(ui): TopBar in the design system, RoundIconButton everywhere`

---

## Part A4: Lists and sheets (PR A4)

Bans after this Part: `ListItem`, `ModalBottomSheet`, `Checkbox`, `TriStateCheckbox`, `RadioButton`.
Closes #45, #47 (confirm on device), #49, #62, #67, #75.

### Task 18: `SelectableRow`

**Files:**

- Create: `designsystem/component/list/SelectableRow.kt`
- Create tests: `test/.../designsystem/component/list/RowLookTest.kt`,
  `androidTest/.../designsystem/component/list/SelectableRowTest.kt`
- Modify: `CatalogLists.kt`, doc §4, §7

**Interfaces:**

-
`sealed interface RowControl { data object Check; data object Radio; data class TriState(val state: ToggleableState); data object None }`
(each a `: RowControl`).
-
`fun SelectableRow(title: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, control: RowControl = RowControl.Check, controlAtStart: Boolean = false, icon: (@Composable () -> Unit)? = null, subtitle: String? = null, enabled: Boolean = true, locked: Boolean = false, disabledReason: String? = null)`.
Built on `ListRow`. Controls are the M3 `Checkbox` / `RadioButton` / `TriStateCheckbox` with
`onClick = null`; `None` shows `AppIcons.Check` in `primary` only when selected.
-
`internal data class RowLook(val titleAlpha: Float, val controlAlpha: Float, val toggles: Boolean)`;
`internal fun rowLook(enabled: Boolean, locked: Boolean): RowLook`.
- Behaviour: when `!look.toggles`, a tap does not call `onClick`; it sets a `rememberSaveable` flag
  that shows `disabledReason` (`bodySmall`, `onSurfaceVariant`) under the row via
  `AnimatedVisibility(expandVertically)` (reduce-motion: `EnterTransition.None`). The flag never
  resets on a second tap. Semantics: `selected`, role `Checkbox` (Check/TriState) or `RadioButton`
  (Radio), the row stays clickable, `stateDescription = disabledReason` when not toggling.

- [ ] **Step 1: Write the failing unit test**

```kotlin
@Test
fun `available row toggles at full contrast`() =
    assertEquals(RowLook(1f, 1f, true), rowLook(enabled = true, locked = false))
@Test
fun `disabled row dims title and control`() =
    assertEquals(RowLook(0.38f, 0.38f, false), rowLook(enabled = false, locked = false))
@Test
fun `locked row keeps the title readable`() =
    assertEquals(RowLook(1f, 0.38f, false), rowLook(enabled = true, locked = true))
```

- [ ] **Step 2: Write the failing Compose test**

```kotlin
@Test
fun `enabled tap calls onClick`() { /* SelectableRow("Food", false, { n++ }); click "Food" → n == 1 */
}
@Test
fun `disabled tap shows the reason and keeps the value`() {
    var n = 0
    rule.setContent {
        PreviewTheme(false) {
            SelectableRow(
                "By amount",
                false,
                { n++ },
                control = RowControl.Radio,
                enabled = false,
                disabledReason = "Needs one currency"
            )
        }
    }
    rule.onNodeWithText("By amount").performClick()
    rule.onNodeWithText("Needs one currency").assertIsDisplayed(); assertEquals(0, n)
}
@Test
fun `second tap keeps the reason`() { /* as above, click twice → reason still displayed, n == 0 */
}
@Test
fun `locked row reports selected and the reason`() { /* selected = true, locked = true → assertIsSelected(); SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reason) */
}
@Test
fun `radio row has RadioButton role`() { /* SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton) */
}
```

Write the commented tests out in full like the second one.

- [ ] **Step 3: Run `RowLookTest` and `SelectableRowTest`, expect FAIL (unresolved)**
- [ ] **Step 4: Implement; catalog shows Check, Radio, TriState, None, controlAtStart, disabled with
  reason, locked**
- [ ] **Step 5: Run both, expect PASS**
- [ ] **Step 6: Commit** `feat(ui): SelectableRow with disabled and locked states`

### Task 19: `sliceShape`

**Files:**

- Modify: `designsystem/component/list/GroupedCard.kt`
- Create test: `test/.../designsystem/component/list/SliceShapeTest.kt`
- Modify: `ui/categories/CategoryComponents.kt` (delete `categoryGroupShape` and
  `CategoryGroup*Shape`), `ui/operations/FilterSheetComponents.kt` (delete `filterGroupShape`,
  `FilterRowRadius` if unused), `ui/operations/TransactionsList.kt` (`SegmentedRow` shape; keep its
  joint-hiding border drawing), their callers, `DesignSystemBoundaryTest.kt`, `CatalogLists.kt`, doc

**Interfaces:** `fun sliceShape(index: Int, count: Int): RoundedCornerShape` with
`val SliceOuterRadius = 22.dp`, `val SliceInnerRadius = 4.dp` (D7).

- [ ] **Step 1: Write the failing test**

```kotlin
private fun RoundedCornerShape.px() =
    listOf(topStart, topEnd, bottomEnd, bottomStart).map { it.toPx(Size(200f, 200f), Density(1f)) }
@Test
fun `single slice is fully rounded`() =
    assertEquals(listOf(22f, 22f, 22f, 22f), sliceShape(0, 1).px())
@Test
fun `first slice rounds only the top`() =
    assertEquals(listOf(22f, 22f, 4f, 4f), sliceShape(0, 3).px())
@Test
fun `middle slice uses inner corners`() =
    assertEquals(listOf(4f, 4f, 4f, 4f), sliceShape(1, 3).px())
@Test
fun `last slice rounds only the bottom`() =
    assertEquals(listOf(4f, 4f, 22f, 22f), sliceShape(2, 3).px())
```

Also append `"categoryGroupShape", "filterGroupShape"` to `RETIRED_RECIPES`.

- [ ] **Step 2: Run, expect FAIL**
- [ ] **Step 3: Implement `sliceShape`; migrate the three copies (the category and filter groups go
  from 20dp to 22dp outer corners, Transactions from 0dp to 4dp inner: D7)**
- [ ] **Step 4: Run, expect PASS; categories, filter sheets and the transactions summary on device**
- [ ] **Step 5: Commit** `feat(ui): GroupedCard slices via sliceShape`

### Task 20: `SheetHeader` (#47)

**Files:**

- Create: `designsystem/component/sheet/SheetHeader.kt`, `designsystem/catalog/CatalogSheets.kt`
- Create test: `androidTest/.../designsystem/component/sheet/SheetHeaderTest.kt`
- Modify: `ui/operations/FilterSheetComponents.kt` (delete `FilterSheetHeader`; callers
  `CategoryFilterSheet`, `TagFilterSheet`), `ui/operations/TransactionsFilters.kt` (delete
  `SheetTitle`), `ui/settings/SettingsScreen.kt` (sheet titles, now `titleMedium`),
  `ui/tags/TagsScreen.kt`, `ui/analytics/AnalyticsComponents.kt` ("Done" header)
- Modify: `DesignSystemBoundaryTest.kt`, `ComponentCatalog.kt`, doc

**Interfaces:**
`fun SheetHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null)`:
`Row(fillMaxWidth, heightIn(min = 48.dp))`, title `titleLarge` `onSurface` with `heading()` and
`weight(1f)`, trailing slot `Box(Modifier.heightIn(min = 48.dp))` present whether or not `trailing`
is null.

- [ ] **Step 1: Write the failing test**

```kotlin
@Composable
private fun Header(clear: Boolean, scale: Float) =
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
        SheetHeader(
            "Categories",
            Modifier.testTag("h"),
            trailing = if (clear) ({ TextAction("Clear", {}) }) else null
        )
    }
@Test
fun `header height ignores trailing`() { /* measure "h" with clear=false and clear=true at scale 1f; heights equal and == 48.dp */
}
@Test
fun `header height ignores trailing at font scale 2`() { /* same at scale 2f; heights equal and >= 48.dp; title displayed */
}
@Test
fun `title is a heading`() { /* onNodeWithText("Categories").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)) */
}
```

Measure with `rule.onNodeWithTag("h").getUnclippedBoundsInRoot().height`, using a
`mutableStateOf(clear)` toggled in the test so both states come from one composition. Write the
commented bodies out in full.

Also append `"FilterSheetHeader", "SheetTitle"` to `RETIRED_RECIPES`.

- [ ] **Step 2: Run, expect FAIL**
- [ ] **Step 3: Implement; migrate the headers ("Clear" → `TextAction`, "Done" → `TextAction`)**
- [ ] **Step 4: Run, expect PASS; on device, open the category filter and select the first category:
  the sheet does not jump (#47). If it still jumps, the tab label "· N" suffix is the other cause:
  give that label a stable width in `CategoryFilterSheet`.**
- [ ] **Step 5: Commit** `feat(ui): SheetHeader with a fixed trailing slot (#47)`

### Task 21: `SearchField` (#62)

**Files:**

- Create: `designsystem/component/input/SearchField.kt`
- Create test: `androidTest/.../designsystem/component/input/SearchFieldTest.kt`
- Modify: `ui/operations/FilterSheetComponents.kt` (delete `FilterSearchField`; callers
  `AccountEditScreen`, `EntityPickers`, `Pickers`, `TagComponents`, `CategoryFilterSheet`,
  `TagFilterSheet`), `ui/operations/TransactionsFilters.kt`, `ui/tags/TagsScreen.kt`,
  `ui/settings/SettingsScreen.kt`
- Modify: `res/values/strings.xml` + `res/values-ru/strings.xml`: `search_clear` = "Clear search" /
  «Очистить поиск»
- Modify: `DesignSystemBoundaryTest.kt`, `CatalogSheets.kt` (or `ControlsSection`), doc

**Interfaces:**
`fun SearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, onSearch: (() -> Unit)? = null)`:
M3 `TextField` (allowed in `designsystem`), `singleLine`, `PillShape`, `surfaceContainer` container
in all states, no indicator line, `hairline` border, leading `AppIcons.Search`, `ImeAction.Search`
(`onSearch` or, when null, `LocalFocusManager.clearFocus()`), trailing
`RoundIconButton(AppIcons.Close, stringResource(R.string.search_clear)) { onQueryChange("") }` only
while `query` is not empty.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test
fun `clear shows only with text and empties the query`() { /* stateful host; no "Clear search" node when ""; type "tea" → node shown; click → query == "" */
}
@Test
fun `ime search calls onSearch`() { /* performImeAction() on the text field → called == 1 */
}
@Test
fun `long query keeps one line`() { /* type 200 chars; field height unchanged vs empty */
}
```

Write the bodies out in full. Append `"FilterSearchField"` to `RETIRED_RECIPES`.

- [ ] **Step 2: Run, expect FAIL**
- [ ] **Step 3: Implement; migrate all 9 search fields (they lose their own
  `TextFieldDefaults.colors`, shapes and clear buttons)**
- [ ] **Step 4: Run, expect PASS; tag search and each picker search on device**
- [ ] **Step 5: Commit** `feat(ui): one SearchField for every search (#62)`

### Task 22: Selection lists on `SelectableRow` (#45)

**Files:**

- Modify: `ui/operations/TransactionsFilters.kt` (`SortSheet` radios: disabled amount options get
  `enabled = false, disabledReason = stringResource(R.string.filter_amount_disabled_hint)`; remove
  the static hint text under the card; other radios at :434),
  `ui/operations/TransactionFilterSheet.kt` (`ListItem` + `Checkbox` + `TriStateCheckbox`),
  `ui/operations/TagFilterSheet.kt`, `ui/analytics/StatisticsHeader.kt` (account checkboxes),
  `ui/categories/CategoriesScreens.kt` (delete-category radios inside the `FinoraAlert` body)

- [ ] **Step 1: Replace each `ListRow`/`ListItem` + control with `SelectableRow` inside a
  `GroupedCard` (rows on `surfaceContainerHigh` move into the card), keeping selection logic.
  `FinoraDivider` between rows as today.**
- [ ] **Step 2: `./gradlew :app:testDebugUnitTest` green; on device: tap a disabled sort option →
  the reason opens under it, the sort does not change (#45)**
- [ ] **Step 3: Commit** `refactor(ui): filter and sort lists on SelectableRow (#45)`

### Task 23: `CategoryTreeRow` (#49)

**Files:** Modify `ui/operations/CategoryFilterSheet.kt`; test
`test/.../ui/operations/CategoryFilterSelectionTest.kt` stays green

**Interfaces:**
`private fun CategoryTreeRow(node, depth: Int, selected: Boolean, coveredByParent: Boolean, expanded: Boolean, onToggle: () -> Unit, onExpand: () -> Unit)`
in `CategoryFilterSheet.kt` (parameters adapted to the existing node type). Built from
`SelectableRow(control = RowControl.Check, controlAtStart = true, icon = { RoundIcon(...) }, locked = coveredByParent, selected = selected || coveredByParent, disabledReason = <covered string>)` +
trailing `RoundIconButton(AppIcons.Expand/Collapse)` + `ScopePill`. Child rows: full contrast,
`16.dp * depth` start indent with a 1px `hairline` lead line on the left. `UncategorizedRow` uses
`SelectableRow` too.

- [ ] **Step 1: Add the string `filter_category_covered` = "Included with %1$s" / «Входит в %1$s» (
  both files)**
- [ ] **Step 2: Rebuild the rows as above; remove the darker child surface and smaller child icon**
- [ ] **Step 3: `./gradlew :app:testDebugUnitTest` green; on device: child rows read as active, a
  covered child shows the reason on tap (#49)**
- [ ] **Step 4: Commit** `fix(ui): category tree rows at full contrast with an indent line (#49)`

### Task 24: `EmptyState`, `EmptyCard` (#67)

**Files:**

- Create: `designsystem/component/display/EmptyState.kt`
- Modify: `ui/operations/TransactionsList.kt` (private `EmptyState`, incl. "by filter" variants),
  `ui/categories/CategoriesScreens.kt`, `ui/recurring/RecurringScreen.kt`, `ui/tags/TagsScreen.kt`
  (empty list → `EmptyState`; `NoResults` → `EmptyCard`), `ui/analytics/DashboardScreen.kt` (empty
  row and `EmptyLine` → `EmptyCard`), `ui/operations/TransactionFilterSheet.kt` (CSV "Tags" section:
  `EmptyCard` when there are no tags)
- Modify: `DesignSystemBoundaryTest.kt`, `CatalogDisplay.kt`, doc

**Interfaces:**

-
`fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null)`:
fills the area, centered column: `RoundIcon(icon, primary, size = 64.dp)`, `titleMedium` with
`heading()`, `bodyMedium` `onSurfaceVariant` centered, `PrimaryButton(fillWidth = false)` when both
action params are set.
-
`fun EmptyCard(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null)`:
`GroupedCard` with `FinoraSpacing.card` padding, optional 20dp icon, `bodyMedium``onSurfaceVariant`,
`TextAction` when the action is set.

- [ ] **Step 1: Append `"EmptyState", "EmptyLine", "NoResults"` to `RETIRED_RECIPES`; run, expect
  FAIL**
- [ ] **Step 2: Implement; catalog shows both, with and without action**
- [ ] **Step 3: #67: read `CsvExportViewModel` tag flow (audit: `CsvExportViewModel.kt:66-73`). If
  tags are not loaded, fix the flow so they are; then show `EmptyCard` only when the loaded list is
  empty. Add a unit test for the flow fix in `test/.../ui/data/` if logic changed.**
- [ ] **Step 4: Migrate the sites; the Accounts mint empty card stays in the feature**
- [ ] **Step 5: Run, expect PASS; each empty screen on device (fresh install or cleared data)**
- [ ] **Step 6: Commit** `feat(ui): EmptyState and EmptyCard (#67)`

### Task 25: `CurrencyPickerSheet`; selectors on `FinoraSheet` (#75); A4 bans

**Files:**

- Create: `designsystem/component/sheet/CurrencyPickerSheet.kt`
- Create test: `test/.../designsystem/component/sheet/CurrencyFilterTest.kt`
- Modify: `ui/settings/SettingsScreen.kt`, `ui/accounts/AccountEditScreen.kt` (currency sheets),
  `ui/analytics/AnalyticsComponents.kt` (`PeriodSelector`, `AccountSelector`: `ModalBottomSheet` →
  `FinoraSheet` + `SheetHeader` + `SelectableRow`; "All accounts" row icon
  `RoundIcon(AppIcons.Account, primary)`; rename private `AmountText` → `CellAmount`)
- Modify: `DesignSystemBoundaryTest.kt`, `CatalogSheets.kt`, doc

**Interfaces:**

-
`fun CurrencyPickerSheet(selected: Currency?, onSelect: (Currency) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier, currencies: List<Currency> = CurrencyRegistry.all)`:
`FinoraSheet` + `SheetHeader` + `SearchField` + `LazyColumn` of
`SelectableRow(control = RowControl.Radio)` (title code + name). The list is a single `LazyColumn`
with the search results as one section, so a "most used" section (#70) can be added above later.
Catalog shows its content composable (`internal fun CurrencyPickerContent`).
- `internal fun filterCurrencies(all: List<Currency>, query: String): List<Currency>`: trimmed,
  case-insensitive match on code or name; blank → `all`. Move the existing filtering from
  `SettingsScreen`/`AccountEditScreen` here.

- [ ] **Step 1: Write the failing test**

```kotlin
private val all = CurrencyRegistry.all
@Test
fun `blank query returns all`() = assertEquals(all, filterCurrencies(all, "  "))
@Test
fun `code match ignores case`() = assertTrue(filterCurrencies(all, "usd").any { it.code == "USD" })
@Test
fun `name match`() = assertTrue(
    filterCurrencies(
        all,
        all.first { it.code == "EUR" }.name.take(3)
    ).any { it.code == "EUR" })
```

Append `"ListItem", "ModalBottomSheet", "Checkbox", "TriStateCheckbox", "RadioButton"` to`BANNED_M3`
and `"AmountText"` to `RETIRED_RECIPES`.

- [ ] **Step 2: Run unit tests, expect FAIL (unresolved `filterCurrencies`; boundary bans)**
- [ ] **Step 3: Implement the sheet; replace both currency sheets; move both analytics selectors (
  the meaning of "all accounts" is unchanged: spec C)**
- [ ] **Step 4: `./gradlew :app:testDebugUnitTest` green; on device: Settings currency, account
  currency, period and account selectors in both themes; "All accounts" has an icon (#75)**
- [ ] **Step 5: Commit** `feat(ui): CurrencyPickerSheet; selectors on FinoraSheet (#75)`

---

## Part A5: Cleanup (PR A5)

Closes the components part of #24.

### Task 26: Shapes, cards, section headers

**Files:** sites from audit §4 "Other leftovers": `PillShape` at `AccountComponents`,
`CategoryComponents`, `CategoryFilterSheet`, `AnalyticsComponents`, `TransactionsFilters`,
`FilterSheetComponents`, `SettingsScreen` (whatever is left after A2-A4); `GroupedCard` at
`HomeChartPager`, `RecurringDetailScreen`, `RestoreDialogs` (`RestoreCard`), `AccountsScreen`,
`AccountDetailScreen`, `AccountComponents`; `SectionHeader` at `AnalyticsSections`, `RecurringUi`
(`RecurringSectionHeader`), `HomeHeader`; `TransactionsList.DayHeader` stays if it is deliberately
smaller. `DesignSystemBoundaryTest.kt`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test
fun `pills use PillShape`() =
    assertEquals(
        emptyList<String>(),
        uiFiles().filter { "RoundedCornerShape(50)" in it.readText() }.map { it.name })
```

Append `"RestoreCard", "RecurringSectionHeader"` to `RETIRED_RECIPES`.

- [ ] **Step 2: Run, expect FAIL**
- [ ] **Step 3: Migrate. `CircleShape` stays for real circles (icons, dots, swatches); only
  pill-shaped controls switch to `PillShape`.**
- [ ] **Step 4: Run, expect PASS; touched screens on device**
- [ ] **Step 5: Commit**
  `refactor(ui): PillShape, GroupedCard and SectionHeader for the last hand-made ones`

### Task 27: Motion specs into `FinoraMotion`

**Files:** Modify `designsystem/motion/Motion.kt`, `ui/operations/EditorShelf.kt`,
`ui/operations/EditOverlay.kt`, `ui/analytics/AnalyticsSections.kt`, `StatisticsTagRanking.kt`,
`StatisticsTrendCard.kt`, `StatisticsHeader.kt`, `HomeChartPager.kt`,
`ui/operations/AmountKeypad.kt`, `ui/accounts/AccountsScreen.kt`; `DesignSystemBoundaryTest.kt`; doc
§5

**Interfaces:** add to `FinoraMotion` one named spec per distinct value found (e.g. `editorEnter`,
`editorExit`, `expand`, `grow`); keep the existing values exactly. Generic types as the call sites
need (`FiniteAnimationSpec<T>` via functions where a spec is used for `Dp`/`IntSize`).

- [ ] **Step 1: Write the failing test**

```kotlin
// Nav transitions keep their own specs (navigation/NavTransitions.kt).
@Test
fun `ui has no ad-hoc tween or spring`() =
    assertEquals(
        emptyList<String>(),
        uiFiles().filter {
            it.name != "NavTransitions.kt" && Regex("""\b(tween|spring)\(""").containsMatchIn(it.readText())
        }.map { it.name })
```

- [ ] **Step 2: Run, expect FAIL listing the files above**
- [ ] **Step 3: Move each spec into `FinoraMotion`, reuse equal ones, keep every reduce-motion
  branch**
- [ ] **Step 4: Run, expect PASS; editor open/close and statistics animations unchanged on device**
- [ ] **Step 5: Commit** `refactor(ui): all animation specs in FinoraMotion`

### Task 28: Press feedback on the remaining `clickable`s

**Files:** audit §2.3 list: `HomeHeader`, `AnalyticsComponents`, `AnalyticsSections`,
`StatisticsHeader`, `StatisticsTagRanking`, `StatisticsTags`, `TagsScreen`, `EditFormComponents`,
`Pickers`, `MoreSheet`, `RecurringDetailScreen`, `RecurringScreen`, `AccountsScreen`,
`TransactionRow`, `CategoryFilterSheet`, `TagFilterSheet`, `DetailsAmountHeader`, `TagComponents`

- [ ] **Step 1: List what is left:**
  `grep -rn "\.clickable(\|combinedClickable(" app/src/main/java/com/yehor/finora/ui`
- [ ] **Step 2: For each hit: if a component now fits (`ListRow`, `SelectableRow`, `ActionTile`,
  `FilterPill`, `SoftButton`), use it; else share one `MutableInteractionSource` between the
  `clickable` and `pressScale` on the visible shape (ripple on that shape). Swatches keep their own
  feedback.**
- [ ] **Step 3: `./gradlew :app:testDebugUnitTest` green; press-check `TransactionRow`, Home header
  and the statistics rows on device**
- [ ] **Step 4: Commit** `feat(ui): press feedback on every tappable surface`

### Task 29: Catalog gaps and doc sync

**Files:** Modify `CatalogSheets.kt` (`FinoraSheet` content, `RangeWheelsContent`),
`ComponentCatalog.kt` `ChartsSection` (`DonutChart`, `TrendBars`, `BalanceLine`),
`docs/ui-design-system.md`

- [ ] **Step 1: Add the catalog entries; raise the previews' `heightDp` until the gallery is not cut
  off in either theme**
- [ ] **Step 2: Doc, per spec §8 and audit §4: §2 package map lists every new file; §2 boundary
  rules list the banned M3 imports and the spec-B exemption; §4 rows for `DetailsSheet`/
  `SheetScrim`, `FinoraSnackbar` in `display/`, `TrendBars`, `BalanceLine`, `FinoraShapes`,
  `KeypadNumStyle`, `AmountStyle`, full `DonutChart` / `AddFab` (`onToggle`, `label`) /`WaveChart` (
  `label`, `live`) / `AmountText` (`modifier`) signatures, `BindShellFab` also used by Recurring,
  `shellSnackbarBottom`; §5 press list includes the new components; §7 live region only on the
  editor amount; §1.6 and §2 "one gallery preview per theme"**
- [ ] **Step 3: `./gradlew :app:testDebugUnitTest` green; read the doc against the code once more (
  every component in §4 exists with that signature)**
- [ ] **Step 4: Commit** `docs(ui): design-system doc and catalog match the code (#24)`
