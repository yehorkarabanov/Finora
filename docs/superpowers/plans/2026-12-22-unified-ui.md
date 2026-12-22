# Unified UI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every size, text style and repeated element on Finora's screens comes from `designsystem/`, with readable text, a still amount block, and a test that keeps it that way.

**Architecture:** Tokens are completed first, then the missing shared components, then each feature folder is moved over. The guard test is written first with a list of folders still to migrate (`PENDING`). Removing a folder from the list prints its violations, so every migration task starts from a failing test. The spec puts the guard last; the end result is the same.

**Tech Stack:** Kotlin 2.5.0, Jetpack Compose (BOM 2026.12.00, foundation 1.13.1, material3 1.5.0), JUnit 4, Compose UI test, Gradle 9.9.4.

**Spec:** `docs/superpowers/specs/2026-12-22-unified-ui-design.md`

## Global Constraints

- One PR from `feat/unified-ui`, closing #94 and #95. Never add a `Co-Authored-By` trailer.
- Commit by path only (`git add -- <paths> && git commit -m "..." -- <paths>`). The staged deletion of `issues/.gitignore` is not part of this work.
- No redesign: same layouts, colors, navigation and motion, apart from the spec's "What the user will see".
- No schema, repository or view model changes. No new dependencies. Kotlin stays 2.5.0.
- No text below 11sp at font scale 1.0. Text contrast at least 4.5:1 in both themes.
- No token for a number used once: a one-off is a top-level `val Name = N.dp` with a comment directly above saying why.
- Every new string goes into both `values/strings.xml` and `values-ru/strings.xml`.
- A new or changed shared component gets its catalog entry (`designsystem/catalog/`) in the same task.
- Not in this PR: v2 Compose test rule, Room 3, Material Symbols.
- Python, if needed: `uv run --no-project python`.

**Paths.** `DS` = `app/src/main/java/com/yehor/finora/designsystem`, `UI` = `app/src/main/java/com/yehor/finora/ui`. JVM tests mirror them under `app/src/test/java/com/yehor/finora/`, instrumented tests under `app/src/androidTest/java/com/yehor/finora/`.

**Commands** (Git Bash, from the repo root):

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
# GUARD
./gradlew :app:testDebugUnitTest --tests '*DesignSystemBoundaryTest'
# UNIT
./gradlew :app:testDebugUnitTest
# UI <Class>   (needs the emulator, AVD Medium_Phone_API_37.0)
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.yehor.finora.<Class>
```

"Expected: PASS" means `BUILD SUCCESSFUL` with no failed tests. New instrumented tests follow `SearchFieldTest`: `createComposeRule()` and `PreviewTheme(dark = false)`.

## Review Focus

1. **Fast typing while the view model answers late.** No typed character is lost and the cursor does not jump. (Task 5)
2. **Input the view model rejects**, such as a letter or a fourth digit in the recurring interval. The field never shows text the view model does not have. (Task 5)
3. **Smallest supported screen, 360x640dp, calculator open and an error shown.** The account pill is whole and Next is on screen, although the block now reserves an error line. (Task 13)
4. **An error too long for one line** (the Russian "too many decimals" text, or 2.0x font scale). It can be read in full and the pill still does not move. (Task 13)
5. **Nav bar at 2.0x with the longest label active.** Nothing is cut off and every tab still has a spoken name. (Task 14)

## File Structure

| File | Responsibility |
|---|---|
| `DS/theme/Size.kt` (new) | `FinoraSize` |
| `DS/theme/Type.kt` | all text styles, including overline, hero, small amount, wordmark |
| `DS/component/display/Overline.kt`, `LabeledFigure.kt`, `FinoraProgress.kt` (new) | caps label; figure under a caps label; spinner |
| `DS/component/menu/FinoraMenu.kt` (new) | `FinoraMenu`, `MenuAction`, `MoreMenuButton` |
| `DS/component/input/TextFieldSync.kt`, `InlineTextField.kt`, `FinoraTextField.kt` (new) | string sync; bare field; boxed field |
| `DS/component/list/NavigationRow.kt` (new) | icon, title, subtitle, chevron row |
| `DS/component/dialog/DialogHeader.kt` (new) | icon and title of a dialog |
| `UI/common/TagBadge.kt` (new) | the one tag icon |
| `UI/operations/AmountBlock.kt` (new) | the stable amount block; `EditorAmount` moves here |
| `DesignSystemBoundaryTest.kt` + `UiScaleMatchers.kt` (new, test) | the rules; the matchers they use |

---

### Task 1: Guard matchers, the migration list, and version leftovers

**Files:**
- Create: `app/src/test/java/com/yehor/finora/designsystem/UiScaleMatchers.kt`, `UiScaleMatchersTest.kt`
- Modify: `DesignSystemBoundaryTest.kt`, `gradle/libs.versions.toml`

**Interfaces:**
- Produces: each matcher returns the offending lines as `"<lineNumber>: <trimmed line>"`:
  - `internal fun rawSizes(source: String): List<String>`
  - `internal fun textOverrides(source: String): List<String>`
  - `internal fun rawAlphas(source: String): List<String>`
  - `internal fun rawRadii(source: String): List<String>`
  - `internal fun withoutPreviews(source: String): String` (blanks the lines, keeps the numbering)
  - `private val PENDING: Set<String>` in `DesignSystemBoundaryTest`, path prefixes. Initial value: `DS/component` and the ten folders `UI/{accounts,analytics,categories,common,data,navigation,operations,recurring,settings,tags}`.

- [ ] **Step 1: Write the failing matcher tests**

```kotlin
@Test fun `raw sizes`() {
    assertEquals(listOf("1: Modifier.size(36.dp)"), rawSizes("Modifier.size(36.dp)"))
    assertEquals(1, rawSizes("fontSize = 14.sp").size)
    assertEquals(1, rawSizes("x(1.5.dp)").size)
    assertEquals(emptyList<String>(), rawSizes("padding(0.dp)"))
    assertEquals(emptyList<String>(), rawSizes("size(FinoraSize.badge)"))
    assertEquals(emptyList<String>(), rawSizes("// was 36.dp\n * a 36.dp circle"))
}
@Test fun `a commented top-level constant is allowed`() {
    assertEquals(emptyList<String>(), rawSizes("/** Fits six rows. */\nprivate val MapHeight = 184.dp"))
    assertEquals(emptyList<String>(), rawSizes("// Fits six rows.\ninternal val MapHeight: Dp = 184.dp"))
    assertEquals(1, rawSizes("\nprivate val MapHeight = 184.dp").size)              // no comment
    assertEquals(1, rawSizes("// Fits six rows.\n    val mapHeight = 184.dp").size) // not top-level
}
@Test fun `text overrides`() {
    listOf("letterSpacing = 1.sp", "style.copy(fontSize = x)", "fontFamily = SpaceGrotesk", "fontFeatureSettings = \"tnum\"",
        "fontWeight = FontWeight.Bold", "FontWeight.Medium").forEach { assertEquals(it, 1, textOverrides(it).size) }
    assertEquals(emptyList<String>(), textOverrides("fontWeight = FontWeight.SemiBold"))
}
@Test fun `raw alphas`() {
    listOf("c.copy(alpha = 0.38f)", "Modifier.alpha(0.5f)", "alpha(if (on) 1f else .4f)").forEach { assertEquals(it, 1, rawAlphas(it).size) }
    assertEquals(emptyList<String>(), rawAlphas("Modifier.alpha(if (on) 1f else 0f)"))
    assertEquals(emptyList<String>(), rawAlphas("alpha(FinoraAlpha.DISABLED)"))
}
@Test fun `raw radii`() = assertEquals(1, rawRadii("clip(RoundedCornerShape(12.dp))").size)
@Test fun `previews are skipped`() {
    val src = "fun Row() {\n    size(4.dp)\n}\n@Preview\nprivate fun RowPreview() {\n    size(5.dp)\n}"
    assertEquals(listOf("2: size(4.dp)"), rawSizes(withoutPreviews(src)))
}
```

- [ ] **Step 2: Run them.** `./gradlew :app:testDebugUnitTest --tests '*UiScaleMatchersTest'`. Expected: compile failure, unresolved `rawSizes`.
- [ ] **Step 3: Implement the matchers.** They work line by line and ignore comment lines. `withoutPreviews` blanks every top-level function whose name contains `Preview`, up to its closing `}` in column 0.
- [ ] **Step 4: Add the rules to `DesignSystemBoundaryTest`.** Every rule skips `*Previews.kt`, preview functions and files under `PENDING`, and reports `"File.kt:line: text"`:
  - `rawSizes` and `rawRadii` over `UI` and `DS/component` (radii: `sliceShape` in `GroupedCard.kt` is exempt);
  - `textOverrides` and `rawAlphas` over `UI` (exempt: the function `EditorAmount`, by name);
  - the six new M3 names over `UI`, in a separate list `BANNED_M3_NEW` that respects `PENDING`: `DropdownMenu`, `DropdownMenuItem`, `TextField`, `OutlinedTextField`, `CircularProgressIndicator`, `LinearProgressIndicator`;
  - `import androidx.compose.foundation.text.BasicTextField` over `UI`.
- [ ] **Step 5: Versions.** In `libs.versions.toml` set `activity-compose` to 1.13.1 and delete the comment that says Kotlin is held below 2.5.
- [ ] **Step 6: Run UNIT.** Expected: PASS (all folders are pending).
- [ ] **Step 7: Commit** `Guard UI sizes, text, alpha and radii; bump activity-compose`

---

### Task 2: Size and text tokens, `Overline`

**Files:**
- Create: `DS/theme/Size.kt`, `DS/component/display/Overline.kt`
- Modify: `DS/theme/Type.kt`, `DS/icon/AppIcons.kt`, `DS/component/list/{RoundIcon,ListRow,DetailRow,SectionHeader}.kt`, `DS/component/sheet/RangeWheelsSheet.kt` (`WheelHeading`), `UI/common/Pickers.kt` (`IconBadge`) and its callers, `UI/analytics/HomeHeader.kt` (remove `HeroStyle`), `DS/catalog/ComponentCatalog.kt` (`TypeScale`)
- Test: JVM `designsystem/theme/TypeScaleTest.kt`; instrumented `designsystem/component/display/OverlineTest.kt`

**Interfaces:**
- Produces:

```kotlin
object FinoraSize {
    val badgeSm = 32.dp; val badge = 36.dp; val badgeLg = 44.dp; val badgeXl = 64.dp
    val pill = 32.dp; val buttonSm = 36.dp; val button = 52.dp
    val touch = 48.dp; val row = 64.dp
    val hairline = 1.dp; val ring = 2.dp
}
// IconSize: Tiny 12, Small 16, Medium 20, Default 24
val OverlineStyle: TextStyle      // Manrope 11/14 Bold, 1sp tracking
val AmountHeroStyle: TextStyle    // Space Grotesk 40/48, the weight HeroStyle has today, tnum
val AmountSmallStyle: TextStyle   // Space Grotesk 14/18 SemiBold, tnum
val WordmarkStyle: TextStyle      // Space Grotesk 20/28 Bold, 0.5sp tracking
@Composable fun Overline(text: String, modifier: Modifier = Modifier, heading: Boolean = false)
@Composable fun IconBadge(icon: String?, color: Long?, fallbackColor: Long, modifier: Modifier = Modifier, size: Dp = FinoraSize.badge)
```

  `ListRow` keeps its signature and gains `titleColor: Color = Color.Unspecified` (unspecified means `onSurface`) and a built-in `heightIn(min = FinoraSize.row)`. `RoundIcon` and `DetailRow` default to `FinoraSize.badge`. `ListRowIconInset` = `ListRowInset + FinoraSize.badge + FinoraSpacing.md`.

- [ ] **Step 1: Write the failing tests**

```kotlin
// TypeScaleTest
@Test fun `no style is below 11sp`() {
    val t = FinoraTypography
    val all = listOf(t.displayLarge, t.displayMedium, t.displaySmall, t.headlineLarge, t.headlineMedium, t.headlineSmall,
        t.titleLarge, t.titleMedium, t.titleSmall, t.bodyLarge, t.bodyMedium, t.bodySmall, t.labelLarge, t.labelMedium, t.labelSmall,
        OverlineStyle, AmountHeroStyle, AmountStyle, AmountSmallStyle, WordmarkStyle, KeypadNumStyle)
    all.forEach { assertTrue("${it.fontSize}", it.fontSize.value >= 11f) }
}
@Test fun `new styles match the spec`() {
    assertEquals(40.sp to 48.sp, AmountHeroStyle.fontSize to AmountHeroStyle.lineHeight)
    assertEquals(14.sp to 18.sp, AmountSmallStyle.fontSize to AmountSmallStyle.lineHeight)
    assertEquals(11.sp to 1.sp, OverlineStyle.fontSize to OverlineStyle.letterSpacing)
}
// OverlineTest
@Test fun uppercasesWithTheAppLocale() // LocalConfiguration in Turkish: Overline("istanbul") shows "İSTANBUL"
@Test fun headingIsAnnouncedOnlyWhenAsked() // heading = true matches SemanticsMatcher.keyIsDefined(Heading); the default does not
```

- [ ] **Step 2: Run them.** Expected: compile failure, unresolved names.
- [ ] **Step 3: Implement the tokens and `Overline`** (`onSurfaceVariant`, one line).
- [ ] **Step 4: Switch the designsystem defaults and `IconBadge`.** `PICKER_ICON_SIZE` and other `Int` sizes become `Dp`. Call sites that pass 34, 36, 38 or 40 drop the argument. The category tree passes `badgeLg` / `badge` / `badgeSm` by level (`badgeSize`, `CategoriesScreens.kt:441`). `HeroStyle` users import `AmountHeroStyle`. `SectionHeader` and `WheelHeading` draw `Overline`.
- [ ] **Step 5: Run UNIT and UI `designsystem.component.display.OverlineTest`.** Expected: PASS.
- [ ] **Step 6: Commit** `Add size scale, overline and amount styles`

---

### Task 3: Readable amounts and the contrast test

**Files:**
- Modify: `DS/component/display/AmountText.kt`, `DS/theme/FinanceColors.kt` (`contrastRatio` becomes `internal`), `UI/accounts/AccountComponents.kt:105`, `UI/accounts/AccountsScreen.kt:320`, `UI/analytics/HomeHeader.kt:201-211`, `UI/analytics/AccountAnalyticsScreen.kt:269-273`
- Test: JVM `AmountTextTest.kt`, new `designsystem/theme/ContrastTest.kt` and `ui/common/ColorPaletteContrastTest.kt`

**Interfaces:**
- Produces: `AmountText(text, style, color, modifier, animate = true, symbol: String? = null, onTextLayout)`. `styledAmount(text, style, color, symbol: String? = null): AnnotatedString` becomes `internal`. `symbol` is appended as `" $symbol"` at the small size. `internal fun smallAmountSize(base: TextUnit): TextUnit` = 60% of the base, at least 11sp; `Unspecified` stays `Unspecified`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `small part is 60 percent but never below 11sp`() {
    assertEquals(24.sp, smallAmountSize(40.sp))
    assertEquals(11.sp, smallAmountSize(16.sp))
    assertEquals(11.sp, smallAmountSize(14.sp))
    assertEquals(TextUnit.Unspecified, smallAmountSize(TextUnit.Unspecified))
}
@Test fun `decimals and symbol are small and keep the amount color`() {
    val s = styledAmount("1 234.50", AmountHeroStyle, Color.Red, symbol = "$")
    assertEquals("1 234.50 $", s.text)
    assertEquals(listOf(".50", " $"), s.spanStyles.map { s.text.substring(it.start, it.end) })
    s.spanStyles.forEach {
        assertEquals(24.sp, it.item.fontSize)
        assertTrue(it.item.color == Color.Unspecified || it.item.color == Color.Red)
    }
}
// ContrastTest, both themes. Failure text: "light negative on surfaceContainer 4.61"
@Test fun `text colors reach 4_5 on the surfaces they are used on`()
//   onSurface, onSurfaceVariant, primary, error, income on surface, surfaceContainerLow, surfaceContainer, surfaceContainerHigh
//   negative on surface, surfaceContainerLow, surfaceContainer
//   onMint on primaryContainer
// ColorPaletteContrastTest (ColorPalette lives in ui/common)
@Test fun `user colors as text reach 4_5`() // finance.textAccent(c, surface, onSurface) for every ColorPalette color
```

  Measured now: the lowest allowed pair is light `negative` on `surfaceContainer`, 4.61. On `surfaceContainerHigh` it is 4.37, so step 3 also checks that no screen puts it there.

- [ ] **Step 2: Run them.** `./gradlew :app:testDebugUnitTest --tests '*AmountTextTest' --tests "*ContrastTest"`. Expected: compile failure.
- [ ] **Step 3: Implement.** The four screens pass `symbol` instead of drawing a second `Text`. The account analytics balance uses `AmountHeroStyle`, or `headlineLarge` when too wide. Search `finance.negative` for text on `surfaceContainerHigh`; if any exists, move that text to `surfaceContainer`.
- [ ] **Step 4: Run UNIT.** Expected: PASS.
- [ ] **Step 5: Commit** `Amount decimals: at least 11sp, full color; contrast test`

---

### Task 4: `FinoraMenu` and `MoreMenuButton`

**Files:**
- Create: `DS/component/menu/FinoraMenu.kt`; instrumented test `designsystem/component/menu/FinoraMenuTest.kt`
- Modify: `DS/catalog/CatalogDisplay.kt`

**Interfaces:**
- Produces:

```kotlin
data class MenuAction(val label: String, val icon: ImageVector, val onClick: () -> Unit, val destructive: Boolean = false)
@Composable fun FinoraMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<MenuAction>, modifier: Modifier = Modifier)
@Composable fun MoreMenuButton(items: List<MenuAction>, modifier: Modifier = Modifier, contentDescription: String = stringResource(R.string.action_more_options))
```

  `action_more_options` exists. Its duplicate `recurring_detail_more` is deleted from both string files in task 12.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun opensShowsItemsAndClosesAfterAChoice() {
    var edits = 0
    show(MenuAction("Edit", AppIcons.Edit, { edits++ }), MenuAction("Delete", AppIcons.Delete, {}, destructive = true))
    rule.onNodeWithText("Edit").assertDoesNotExist()
    rule.onNodeWithContentDescription(more).performClick()
    rule.onNodeWithText("Delete").assertIsDisplayed()
    rule.onNodeWithText("Edit").performClick()
    rule.waitForIdle()
    assertEquals(1, edits)
    rule.onNodeWithText("Edit").assertDoesNotExist()
}
@Test fun itemsAreAtLeast48dpTall()      // assertHeightIsAtLeast(48.dp)
@Test fun iconIsNotReadSeparately()      // the item's merged node has no ContentDescription
```

- [ ] **Step 2: Run UI `designsystem.component.menu.FinoraMenuTest`.** Expected: compile failure.
- [ ] **Step 3: Implement** on M3 `DropdownMenu`: `FinoraShape.lg`, `surfaceContainerHigh`, `hairline(isDark)`, no tonal elevation; destructive icon and label in `error`. An item calls `onDismiss()` and then its `onClick`.
- [ ] **Step 4: Run the test again.** Expected: PASS.
- [ ] **Step 5: Commit** `Add FinoraMenu`

---

### Task 5: Text fields on `TextFieldState`

**Files:**
- Create: `DS/component/input/{TextFieldSync,InlineTextField,FinoraTextField}.kt`
- Modify: `DS/component/input/SearchField.kt`, `DS/catalog/ComponentCatalog.kt` (`ControlsSection`)
- Test: JVM `designsystem/component/input/TextFieldSyncTest.kt`; instrumented `InlineTextFieldTest.kt`, `FinoraTextFieldTest.kt`; the existing `SearchFieldTest` stays unchanged

**Interfaces:**
- Produces:

```kotlin
/** Decides whether a value from outside replaces the typed text. */
internal class TextSync(initial: String) {
    fun onTyped(text: String): Boolean                    // true: report it through onValueChange
    fun onValue(value: String, current: String): String?  // the text to set, or null to leave the field alone
}
@Composable internal fun rememberSyncedTextFieldState(value: String, onValueChange: (String) -> Unit): TextFieldState

@Composable fun InlineTextField(
    value: String, onValueChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    singleLine: Boolean = true, maxLines: Int = if (singleLine) 1 else 4,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, onImeAction: (() -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
)
@Composable fun FinoraTextField(
    value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    error: String? = null, singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, onImeAction: (() -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
)
fun digitsOnly(maxLength: Int): InputTransformation
```

  `SearchField` keeps its signature. `onImeAction = null` keeps the keyboard's default action.

- [ ] **Step 1: Write the failing sync tests**

```kotlin
@Test fun `late echoes never overwrite newer typing`() {
    val s = TextSync("")
    assertTrue(s.onTyped("a")); assertTrue(s.onTyped("ab"))
    assertNull(s.onValue("a", current = "ab"))
    assertNull(s.onValue("ab", current = "ab"))
}
@Test fun `skipped echoes are fine`() {
    val s = TextSync(""); s.onTyped("a"); s.onTyped("ab"); s.onTyped("abc")
    assertNull(s.onValue("abc", current = "abc"))
    assertEquals("ab", s.onValue("ab", current = "abc")) // nothing is waiting any more: a real outside change
}
@Test fun `outside reset wins`() {
    val s = TextSync("tea"); s.onTyped("teas")
    assertEquals("", s.onValue("", current = "teas"))
}
@Test fun `text set from outside is not reported back`() {
    val s = TextSync("tea"); s.onValue("", current = "tea")
    assertFalse(s.onTyped(""))
}
```

- [ ] **Step 2: Run them.** `./gradlew :app:testDebugUnitTest --tests '*TextFieldSyncTest'`. Expected: compile failure.
- [ ] **Step 3: Implement `TextSync` and the composable.** The tests alone allow a version that loses characters, so the algorithm is fixed here:

```kotlin
internal class TextSync(initial: String) {
    private var known = initial                    // last text both sides agreed on or that was reported
    private val waiting = ArrayDeque<String>()     // reported, not echoed yet

    fun onTyped(text: String): Boolean {
        if (text == known) return false
        known = text
        waiting.addLast(text)
        return true
    }

    fun onValue(value: String, current: String): String? {
        if (value == current) { waiting.clear(); known = value; return null }
        val echo = waiting.indexOf(value)
        if (echo >= 0) { repeat(echo + 1) { waiting.removeFirst() }; return null }
        waiting.clear(); known = value
        return value
    }
}
```

  The composable collects `snapshotFlow { state.text.toString() }` into `onTyped`, and runs `onValue` in `LaunchedEffect(value)`, applying a result with `setTextAndPlaceCursorAtEnd`. It reads `onValueChange` through `rememberUpdatedState`.

- [ ] **Step 4: Write the failing field tests**

```kotlin
// InlineTextFieldTest
@Test fun typingInTheMiddleKeepsTheCursor()      // "tea", selection at 1, performTextInput("x") twice: "txxea", selection TextRange(3)
@Test fun lateValueDoesNotLoseCharacters()       // onValueChange applies the value 100 ms later (mainClock); type "a","b","c": "abc"
@Test fun clearingFromOutsideEmptiesTheField()
@Test fun digitsOnlyRejectsLettersAndExtraDigits() {
    show("12", digitsOnly(3))
    field.performTextInput("a"); field.assertTextEquals("12"); assertEquals("12", value)
    field.performTextInput("34"); assertEquals(value, fieldText())      // never different from the outside value
    assertTrue(value.length <= 3)
}
@Test fun hintIsShownOnlyWhenEmpty()
// FinoraTextFieldTest
@Test fun errorTextIsShownAndAnnounced()         // error text displayed; SemanticsProperties.Error is set
@Test fun labelNamesTheField()                   // onNodeWithText(label) also has the set-text action
```

- [ ] **Step 5: Implement the three fields.** `InlineTextField` uses the state-based `BasicTextField`, hint in plain `onSurfaceVariant`, cursor `primary`. `FinoraTextField` uses the state-based M3 `TextField`: `FinoraShape.lg`, `surfaceContainerHigh`, transparent indicators, error as supporting text. `SearchField` moves to the state-based `TextField` with its current colors.
- [ ] **Step 6: Run UNIT and UI for `InlineTextFieldTest`, `FinoraTextFieldTest`, `SearchFieldTest`.** Expected: PASS.
- [ ] **Step 7: Commit** `Text fields on TextFieldState: InlineTextField, FinoraTextField, SearchField`

---

### Task 6: Remaining shared components, `DS/component` leaves the list

**Files:**
- Create: `DS/component/display/{FinoraProgress,LabeledFigure}.kt`, `DS/component/list/NavigationRow.kt`, `DS/component/dialog/DialogHeader.kt`
- Modify: `DS/component/input/FilterPill.kt`, `DS/component/button/SecondaryButton.kt`, `DS/component/dialog/FinoraAlert.kt`, every file in `DS/component` that the guard reports, `DS/catalog/*`
- Test: instrumented `display/FinoraProgressTest.kt`, `list/NavigationRowTest.kt`, additions to `FilterPillTest`, `ButtonsTest`

**Interfaces:**
- Produces:

```kotlin
enum class ProgressSize { Default, Small }   // 40dp / 3dp stroke, 16dp / 2dp stroke
@Composable fun FinoraProgress(modifier: Modifier = Modifier, size: ProgressSize = ProgressSize.Default, description: String? = null)
@Composable fun LabeledFigure(label: String, value: @Composable () -> Unit, modifier: Modifier = Modifier)  // Overline above the value, one spoken node
@Composable fun NavigationRow(
    icon: ImageVector, title: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    subtitle: String? = null, enabled: Boolean = true, onClickLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,   // null draws the chevron
)
@Composable internal fun DialogHeader(title: String, icon: ImageVector? = null, destructive: Boolean = false)
// FilterPill gains onClickLabel: String? = null; SecondaryButton gains icon: ImageVector? = null
```

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun progressSizes()                       // 40dp and 16dp, assertWidthIsEqualTo
@Test fun progressIsAnnouncedWithDescription()  // description set: onNodeWithContentDescription finds it
@Test fun navigationRowIsOneButton()            // Role.Button, title + subtitle merged, height at least 64dp
@Test fun disabledNavigationRowIgnoresTaps()    // 0 clicks, assertIsNotEnabled
@Test fun filterPillClickLabelIsAnnounced()     // SemanticsActions.OnClick label equals "Change period"
@Test fun secondaryButtonIconIsDecorative()     // node text is the label only, height 52dp
```

- [ ] **Step 2: Run them.** Expected: compile failure.
- [ ] **Step 3: Implement.** `NavigationRow` is built on `ListRow`; disabled uses `FinoraAlpha.DISABLED`. `FinoraAlertContent` uses `DialogHeader`.
- [ ] **Step 4: Remove `DS/component` from `PENDING` and run GUARD.** Expected: FAIL, listing about 75 lines.
- [ ] **Step 5: Fix every line reported.** Replace with a token when its use matches the token's meaning in the spec's table. Otherwise make it a commented top-level constant (calendar cells, wheel row height, nav bar 56/42dp). Heights around text become `heightIn(min = ...)`.
- [ ] **Step 6: Run GUARD, UNIT, and the instrumented package `designsystem`** (`-Pandroid.testInstrumentationRunnerArguments.package=com.yehor.finora.designsystem`). Expected: PASS.
- [ ] **Step 7: Commit** `Shared progress, figure, navigation row and dialog header; tokens in components`

---

### Tasks 7 to 12: move the screens, one commit per row

Every row is one task with the same five steps. A row may only be committed when it is green.

- [ ] **Step 1:** Remove the row's folders from `PENDING`.
- [ ] **Step 2:** Run GUARD. Expected: FAIL, listing the folder's lines. This list is the work list.
- [ ] **Step 3:** Make the replacements in the row, then clear the rest of the list by the rule of Task 6, step 5. Redundant `FontWeight` on styles that are already SemiBold is deleted, not changed. Add the names of removed private composables to `RETIRED_RECIPES`.
- [ ] **Step 4:** Go through every `contentDescription = null` and `Icon(x, null)` in the folder. Keep `null` only when a text or an accessible parent says the same. Otherwise add a string in EN and RU.
- [ ] **Step 5:** Run GUARD and UNIT, plus the instrumented tests named in the row. Expected: PASS. Commit with the message in the row.

| Task | Folders | Named replacements | Also run | Commit |
|---|---|---|---|---|
| 7 | `common`, `tags` | New `TagBadge(modifier, color: Color? = null, size: Dp = FinoraSize.badge)` in `UI/common/TagBadge.kt`, tag glyph. `FormTextRow` uses `InlineTextField`. Tag name `TextField` (TagsScreen:406) → `FinoraTextField`, keeping focus request, Done-to-save and the three error texts. `SortPill` (251) → `FilterPill` with `onClickLabel`. Menu (305) → `MoreMenuButton`. Private `TagBadge` (283) goes. | | `Tags and shared form parts on shared components` |
| 8 | `categories` | Menu (CategoriesScreens:310) → `MoreMenuButton`. | `ui.categories.CategoriesReorderModeTest` | `Categories on shared components` |
| 9 | `accounts` | Menu (AccountDetailScreen:188), spinner (134) → `FinoraProgress`. Accounts total and card balance → `headlineLarge`. Caps labels (308, 356) → `Overline`. Archived rows: `MUTED` on the icon only, text `onSurfaceVariant`. Mint empty card body → full `onMint`. List balances → `AmountSmallStyle`. | `ui.accounts.AccountsReorderModeTest` | `Accounts on shared components` |
| 10 | `analytics` | `HomeChip` → `FilterPill`. Wordmark → `WordmarkStyle`. `StatRow` → `ListRow` (amount and share in `trailing`, `titleColor` when muted). `StatsSectionTitle` → `titleLarge`. Tag figure (StatisticsTags:292) → `LabeledFigure`. "#" badge (StatisticsTagRanking:270) → `TagBadge`. Hero and figure caps labels → `Overline`. Archived cards: icon only is muted. | | `Home and Statistics on shared components` |
| 11 | `data`, `settings`, `navigation` | `DataActionRow`, `SettingsRow`, More sheet rows → `NavigationRow`. Spinners (DataContent:89, RestoreDialogs:121) → `FinoraProgress`. Restore header (97) → `DialogHeader`, "Back up first" (255) → `SecondaryButton(icon = ...)`. Stray `0.38f` → `FinoraAlpha.DISABLED`. | `ui.navigation.FinoraNavDisplayTest`, `ui.navigation.OverlayEntryTest` | `Data, Settings and More on shared components` |
| 12 | `recurring`, `operations` | Menus (RecurringDetailScreen:107, which also drops `recurring_detail_more`, TransactionsScreen:326, `EditorMoreMenu`) → `MoreMenuButton`. `IntervalStepper` → `InlineTextField` with `digitsOnly(3)`. Filter range (TransactionFilterSheet:336/347) → `FinoraTextField`. `NoteShelfRow` → `FormTextRow`. `ShelfIcon` 34 → `badge`; `ShelfContentInset` from `badge`. `ScopePill` (CategoryFilterSheet:350) → `FilterPill`. "#" badge (TagFilterSheet:141) → `TagBadge`. `SummaryFigure` (TransactionsList:342) → `LabeledFigure`; `DayHeader` → `Overline(heading = true)`. Recurring detail header 56 → `badgeXl`. Faded rows: icon only is muted. Editor breakpoints, key heights and amount sizes → commented top-level constants. | `ui.operations.EditorScaffoldSwipeTest` | `Transactions, editors and recurring on shared components` |

After task 12: `PENDING` is empty. Delete the set and its code, merge `BANNED_M3_NEW` into `BANNED_M3`, and run GUARD (Expected: PASS). `./gradlew :app:compileDebugKotlin --rerun` prints no `is deprecated` warning.

---

### Task 13: The amount block never moves (#96)

**Files:**
- Create: `UI/operations/AmountBlock.kt`; instrumented test `ui/operations/AmountBlockTest.kt`
- Modify: `UI/operations/{EditFormComponents,TransactionEditScreen,TransferForm,EditorShelf,DetailsAmountHeader}.kt`, `UI/recurring/RecurringFormComponents.kt`

**Interfaces:**
- Consumes: `EditorAmount`, `AccountPillRow`, `calculatorErrorText`, `editorLayoutFor`
- Produces:

```kotlin
@Composable internal fun AmountBlock(
    sign: String, amountText: String, currencySymbol: String, symbols: DecimalFormatSymbols,
    error: String?, maxFontSize: TextUnit, caret: AmountCaret, calculator: AmountCalculatorState,
    modifier: Modifier = Modifier, caption: String? = null, spacing: Dp = FinoraSpacing.md,
    pill: @Composable () -> Unit,
)
```

  `pill` is a slot because the reserved error line replaces the gap above it. Slots from top to bottom, no other spacing:
  1. `bodyLarge` line height: the expression while the calculator is active, else the caption, else empty.
  2. The amount, `maxFontSize * 1.1f` tall, smaller text centered.
  3. The error slot, at least `spacing` tall. Its height is that of the tallest error the editors can show at the current width and font scale, measured with `rememberTextMeasurer()` over the calculator and amount error strings. So a two-line error is readable in full and still moves nothing.
  4. `pill`.

  `EditorAmount` keeps only the amount row, for `DetailsAmountHeader`. Its `label` parameter and `ExpressionLineSpacer` go away.

- [ ] **Step 1: Write the failing tests.** `pillTop()` is `onNodeWithTag("pill").getUnclippedBoundsInRoot().top`.

```kotlin
// each at 360dp and 412dp wide, font scale 1.0 and 2.0, maxFontSize 56, 48 and 44sp
@Test fun pillStaysForLongAmounts()      // "", "1", "12345678.90", "123456789012.34"
@Test fun pillStaysForErrors()           // null, "Enter an amount", R.string.transaction_form_error_amount_precise
@Test fun pillStaysWithCalculatorOpen()  // closed, open with "12+3"
@Test fun pillStaysOnTheReceivedSide()   // caption null, "They receive"
@Test fun longErrorIsReadableInRussian() // ru locale, 360dp, scale 2.0: TextLayoutResult.hasVisualOverflow is false
// the real blocks, so the wiring is covered too
@Test fun expenseIncomeAmountPillStays()
@Test fun transferPillStaysWhenSwitchingSides()  // compares AccountSelectorPill, not the pill that switches sides
@Test fun recurringFormPillStays()
@Test fun smallestScreenKeepsPillAndNext() {
    // EditorScaffold in a 360x640dp box, real ExpenseIncomeAmount and ExpenseIncomeKeypad, calculator open, error shown
    pill.assertHeightIsAtLeast(48.dp); pill.assertIsDisplayed(); next.assertIsDisplayed()
    assertTrue(pill.bottom <= keypad.top)
}
```

- [ ] **Step 2: Run UI `ui.operations.AmountBlockTest`.** Expected: compile failure.
- [ ] **Step 3: Implement `AmountBlock` and use it in the three call sites** (Expense and Income share one). `KeypadScreen` keeps its spacing for what follows the block. If `smallestScreenKeepsPillAndNext` fails, lower only the shortest tier's `amountMaxFontSize`, never the key height (48dp is the touch minimum).
- [ ] **Step 4: Run the test again, plus `EditorScaffoldSwipeTest` and UNIT.** Expected: PASS.
- [ ] **Step 5: Check the two heroes on the emulator.** Statistics: switch between a period with and without a previous one. Home: cold start, watch the "In / Out" pill. If the content below jumps, reserve the pill's line the same way (`heightIn(min = ...)` on a container that is always there).
- [ ] **Step 6: Commit** `Amount block with fixed slots, so the account pill never moves (#96)`

---

### Task 14: Nav bar labels

**Files:**
- Modify: `DS/component/navigation/FinoraNavBar.kt`, `UI/navigation/Tab.kt`, `UI/navigation/FinoraShell.kt:133-150`, both `strings.xml`, `DS/catalog/ComponentCatalog.kt` (`NavigationSection`), `DS/chart/Charts.kt` (`TrendBars` label → `labelSmall`)
- Test: instrumented `FinoraNavBarTest.kt`

**Interfaces:**
- Produces: `NavBarItem(label, description, icon, selectedIcon, longClickLabel = null)`, where `description: String` is the full screen name. `Tab` gains `@StringRes shortLabel`.

| String | EN | RU |
|---|---|---|
| `nav_short_dashboard` | Home | Обзор |
| `nav_short_transactions` | History | Операции |
| `nav_short_accounts` | Accounts | Счета |
| `nav_short_statistics` | Stats | Отчёты |

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun labelsAre11spAndWholeAt360dp()     // EN and RU labels, each tab active in turn: fontSize 11.sp for inactive, hasVisualOverflow false
@Test fun largeFontScaleHidesAllInactiveLabels() {
    // 360dp, fontScale 2.0, RU, "Операции" active
    listOf("Обзор", "Счета", "Отчёты").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
    rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertCountEquals(4)
    // the active label is either whole or absent
}
@Test fun everyTabIsReadByItsFullNameOnce()  // scales 1.0 and 2.0: contentDescription "Statistics", and no "Stats" in the merged node
```

- [ ] **Step 2: Run UI `designsystem.component.navigation.FinoraNavBarTest`.** Expected: compile failure.
- [ ] **Step 3: Implement.** Delete `MinLabelSize`, `sharedLabelSize` and `InactiveLabelPadding`. Replace them with one `rememberLabelsFit(labels: List<String>, style: TextStyle, available: Dp): Boolean`: for the inactive labels together, and for the active label alone. When it is false that label is not drawn. The tab sets `contentDescription = item.description` and its label texts clear their semantics. Existing tests that look tabs up by text switch to the description.
- [ ] **Step 4: Run the test again.** Expected: PASS.
- [ ] **Step 5: Commit** `Nav bar: short labels at 11sp, icons only when they do not fit (#95)`

---

### Task 15: Font scale pass

**Files:** those the check points at; instrumented test `designsystem/component/FontScaleTest.kt`

- [ ] **Step 1: Write the test.** At font scale 2.0 and 360dp width, with a long Russian label, none of `PrimaryButton`, `SecondaryButton`, `SoftButton`, `TextAction`, `FilterPill`, `SmallPill`, `SegmentedPill`, `ListRow`, `NavigationRow`, `FinoraTextField`, `LabeledFigure` draws text taller than its container: the text's bottom is not below the parent's bottom.
- [ ] **Step 2: Run UI `designsystem.component.FontScaleTest`.** Expected: PASS, or failures that name components with a fixed height. Fix those with `heightIn(min = ...)`.
- [ ] **Step 3: Check the screens on the emulator** with `scripts/seed-db/out/Finora-backup-large.db` restored: Home, Transactions, Accounts, Statistics, the editor (Expense, Transfer) and Settings, at `adb shell settings put system font_scale 1.3` and `2.0`. Nothing overlaps, and every action can be reached by scrolling at most.
- [ ] **Step 4: Fix what fails, run GUARD and UNIT, and set the scale back to 1.0.** Expected: PASS.
- [ ] **Step 5: Commit** `Screens usable at 2.0x font scale (#95)`

---

### Task 16: Docs, full verification, PR

**Files:** `docs/ui-design-system.md` (sections 2, 3, 4 and 7), `DS/catalog/*`

- [ ] **Step 1: Update the doc.** Section 2: `component/menu/`. Section 3: `FinoraSize` and the new styles as tables, `IconSize`, and `MUTED` never on text. Section 4: a row for each new component, changed rows for `AmountText`, `FilterPill`, `SecondaryButton`, `ListRow`, `SearchField` and `FinoraNavBar`, and `AmountBlock` in the keypad recipe. Section 7: 11sp minimum, contrast test, nav label rule, content description rule. Also state the guard's rules and how to add a one-off constant.
- [ ] **Step 2: Check the catalog previews** in light and dark for every component added in tasks 2 to 6.
- [ ] **Step 3: Run everything.** `./gradlew :app:testDebugUnitTest :app:lintDebug` and `./gradlew :app:connectedDebugAndroidTest`. Expected: PASS, and no more lint warnings than the 52 on `c10e95d`.
- [ ] **Step 4: Screenshots before (`c10e95d`) and after**: Home, Transactions, Accounts, Statistics, editor, Settings, Tags; light and dark, EN and RU, scale 1.0. Compare against "What the user will see"; any other visible change is a bug.
- [ ] **Step 5: Commit** `Document the unified UI scales and components`
- [ ] **Step 6: Ask the owner before pushing.** Then open the PR with `Closes #94`, `Closes #95`, the screenshots, and one open item for the owner: the TalkBack pass on a real phone.
