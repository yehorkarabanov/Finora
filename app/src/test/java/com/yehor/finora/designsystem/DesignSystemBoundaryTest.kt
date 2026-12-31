package com.yehor.finora.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private const val UI = "src/main/java/com/yehor/finora/ui"
private const val DS = "src/main/java/com/yehor/finora/designsystem"

// Material3 components the screens must not import any more. Every later task appends here.
private val BANNED_M3 = listOf("AlertDialog", "Card", "TextButton", "OutlinedButton", "Button", "HorizontalDivider", "VerticalDivider", "Switch",
    "TopAppBar", "IconButton", "ListItem", "ModalBottomSheet", "Checkbox", "TriStateCheckbox", "RadioButton",
    "OutlinedCard", "ElevatedCard", "ElevatedButton", "FilledTonalButton", "FilledIconButton", "FilledTonalIconButton",
    "OutlinedIconButton", "BasicAlertDialog", "Divider", "SearchBar", "DockedSearchBar", "BottomSheetScaffold", "Scaffold",
    "TimePicker", "rememberTimePickerState",
    "DatePicker", "DateRangePicker", "DatePickerDialog", "rememberDatePickerState", "rememberDateRangePickerState",
    "DropdownMenu", "DropdownMenuItem", "TextField", "OutlinedTextField", "CircularProgressIndicator", "LinearProgressIndicator")

// Private recipes that moved into designsystem; none may be declared under ui/ again.
private val RETIRED_RECIPES = listOf(
    "SmallPill", "RecurringCard", "RecurringAlert",
    "ShelfDivider", "SettingsDivider", "RowDivider", "FigureDivider", "SummaryDivider",
    "AccountPill", "PickerBadge", "SettingsBadge", "RecurringPill", "PercentBadge", "CategoryPill",
    "BackedUpChip", "OrganizeTile", "OrganizeTopBar",
    "categoryGroupShape", "filterGroupShape",
    "FilterSheetHeader", "SheetTitle",
    "FilterSearchField",
    "EmptyState", "EmptyLine", "NoResults",
    "AmountText",
    "RestoreCard", "RecurringSectionHeader",
    "SettingsPickerRow",
    "SingleDateDialog", "DateTimePickerDialog", "TimeSelectDialog", "FormDatePickerDialog",
    "DateRangePickerDialog", "obsidianDatePickerColors", "DateField",
    "ScopePill", "DataActionRow", "SettingsRow", "HomeChip", "SortPill",
)

private const val M3 = "androidx.compose.material3"

/** True when [source] imports `material3.<name>` (also aliased) or calls it fully qualified. Names match exactly. */
internal fun usesBannedM3(source: String, name: String): Boolean {
    val n = Regex.escape(name)
    val import = Regex("""^\s*import\s+${Regex.escape(M3)}\.$n(\s+as\s+\w+)?\s*$""", RegexOption.MULTILINE)
    val qualified = Regex("""(?<![\w.])${Regex.escape(M3)}\.$n(?![A-Za-z0-9_])""")
    val withoutImports = source.lines().filterNot { it.trimStart().startsWith("import ") }.joinToString("\n")
    return import.containsMatchIn(source) || qualified.containsMatchIn(withoutImports)
}

/** True when [source] has `import androidx.compose.material3.*`. */
internal fun usesM3Wildcard(source: String): Boolean =
    Regex("""^\s*import\s+${Regex.escape(M3)}\.\*\s*$""", RegexOption.MULTILINE).containsMatchIn(source)

class DesignSystemBoundaryTest {
    private fun kt(path: String) =
        File(path).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun uiFiles(): List<File> = kt(UI).also { assertTrue("no screen files scanned", it.isNotEmpty()) }

    /** `"File.kt: Name"` for each ui file using a banned Material3 component outside its exemptions. */
    private fun m3ImportViolations(banned: List<String>, exempt: Map<String, Set<String>>): List<String> {
        val files = uiFiles()
        return banned.flatMap { name ->
            files.filter { f -> f.name !in exempt[name].orEmpty() && usesBannedM3(f.readText(), name) }
                .map { "${it.name}: $name" }
        } + files.filter { f -> usesM3Wildcard(f.readText()) }.map { "${it.name}: *" }
    }

    /** Names of ui files that declare `fun <name>(` with any visibility and optional type parameters. */
    private fun declaringFiles(name: String): List<String> {
        val decl = Regex("""\bfun\s+(<[^>]+>\s*)?${Regex.escape(name)}\s*\(""")
        return uiFiles().filter { decl.containsMatchIn(it.readText()) }.map { it.name }
    }

    @Test
    fun `designsystem has no feature, data or viewmodel dependencies`() {
        val files = kt("src/main/java/com/yehor/finora/designsystem")
        assertTrue(files.isNotEmpty())
        files.forEach { f ->
            val t = f.readText()
            listOf("import com.yehor.finora.ui.", "import com.yehor.finora.data.", "ViewModel").forEach { bad ->
                assertFalse("${f.name} uses $bad", t.contains(bad))
            }
        }
    }

    @Test
    fun `screens hard-code no colors`() =
        kt(UI).also { assertTrue("no screen files scanned", it.isNotEmpty()) }.forEach { f ->
            assertFalse("${f.name} hard-codes a color", Regex("""Color\(0x""").containsMatchIn(f.readText()))
        }

    @Test
    fun `old theme and chart packages are gone`() {
        assertFalse(File("src/main/java/com/yehor/finora/ui/theme").exists())
        assertFalse(File("src/main/java/com/yehor/finora/ui/common/charts").exists())
    }

    @Test
    fun `ui imports no banned material3 components`() =
        assertEquals(emptyList<String>(), m3ImportViolations(BANNED_M3, emptyMap()))

    @Test
    fun `matcher catches wildcard, aliased and qualified material3 uses`() {
        assertTrue(usesM3Wildcard("package a\nimport androidx.compose.material3.*\n"))
        assertFalse(usesM3Wildcard("import androidx.compose.material3.Text\n"))
        assertTrue(usesBannedM3("import androidx.compose.material3.AlertDialog as Dlg\n", "AlertDialog"))
        assertTrue(usesBannedM3("import androidx.compose.material3.Card\n", "Card"))
        assertTrue(usesBannedM3("    androidx.compose.material3.AlertDialog(onDismissRequest = {})\n", "AlertDialog"))
        assertTrue(usesBannedM3("x = androidx.compose.material3.OutlinedCard(", "OutlinedCard"))
        assertFalse(usesBannedM3("import androidx.compose.material3.ButtonDefaults\n", "Button"))
        assertFalse(usesBannedM3("androidx.compose.material3.ButtonDefaults.buttonColors()", "Button"))
        assertFalse(usesBannedM3("import androidx.compose.material3.CardDefaults\n", "Card"))
        assertFalse(usesBannedM3("import androidx.compose.material3.Surface\n", "Card"))
    }

    @Test
    fun `ui declares no retired recipes`() =
        assertEquals(
            emptyList<String>(),
            RETIRED_RECIPES.flatMap { n -> declaringFiles(n).map { "$it: $n" } })

    @Test
    fun `transaction row has no own TagChip`() =
        assertFalse("TransactionRow.kt" in declaringFiles("TagChip"))

    @Test
    fun `ui takes icons only from AppIcons and IconCatalog`() =
        assertEquals(
            emptyList<String>(),
            uiFiles().filter { f ->
                Regex("""\bMaterialSymbols?\b|androidx\.compose\.material\.icons""").containsMatchIn(f.readText())
            }.map { it.name })

    @Test
    fun `recurring renders amounts with AmountText`() =
        assertEquals(
            emptyList<String>(),
            kt("$UI/recurring").filter { Regex("""\bText\((?:[^()]|\([^()]*\))*AmountStyle""").containsMatchIn(it.readText()) }.map { it.name })

    @Test
    fun `pills use PillShape`() =
        assertEquals(
            emptyList<String>(),
            uiFiles().filter { "RoundedCornerShape(50)" in it.readText() }.map { it.name })

    // Nav transitions keep their own specs (navigation/NavTransitions.kt); FinoraMotion owns the rest (motion/Motion.kt).
    private fun motionFiles(): List<File> =
        (uiFiles() + kt(DS).also { assertTrue("no designsystem files scanned", it.isNotEmpty()) })
            .filter { it.name != "NavTransitions.kt" && it.name != "Motion.kt" }

    @Test
    fun `ui and designsystem have no ad-hoc tween or spring`() =
        assertEquals(
            emptyList<String>(),
            motionFiles().filter {
                Regex("""\b(tween|spring|infiniteRepeatable)\(""").containsMatchIn(
                    it.readText()
                )
            }.map { it.name })

    // A bare fadeIn() or expandVertically() silently uses Compose's default spring instead of a FinoraMotion spec.
    @Test
    fun `ui and designsystem have no default enter, exit or size specs`() =
        assertEquals(
            emptyList<String>(),
            motionFiles().filter {
                Regex("""\b(fadeIn|fadeOut|expandVertically|shrinkVertically|expandHorizontally|shrinkHorizontally|expandIn|shrinkOut|scaleIn|scaleOut|animateContentSize)\(\)""")
                    .containsMatchIn(it.readText())
            }.map { it.name })

    // SizeTransform without its spec lambda animates the size on Compose's default spring.
    @Test
    fun `ui and designsystem give every SizeTransform a spec`() =
        assertEquals(
            emptyList<String>(),
            motionFiles().filter { Regex("""\bSizeTransform\([^)]*\)(?!\s*\{)""").containsMatchIn(it.readText()) }.map { it.name })

    /** Screen and shared component files that are already on the shared scales; preview files are not checked. */
    private fun scaledFiles(vararg roots: String): List<File> =
        roots.flatMap { root -> kt(root).also { assertTrue("no files scanned in $root", it.isNotEmpty()) } }
            .filterNot { f -> f.name.endsWith("Previews.kt") }

    private fun scaleViolations(files: List<File>, matcher: (String) -> List<String>): List<String> =
        files.flatMap { f -> matcher(withoutPreviews(f.readText())).map { "${f.name}:$it" } }

    private fun assertNone(violations: List<String>) = assertEquals("", violations.joinToString("\n"))

    /** Sizes are in `Dimens.kt`; what only one style draws is in the file of the style. The icons are drawn on a grid of 24. */
    @Test
    fun `sizes are written only in the theme`() {
        val files = scaledFiles(UI, DS).filterNot { f -> f.name == "MaterialSymbols.kt" || f.invariantSeparatorsPath.contains(Regex("/designsystem/(theme/(finora|nothing)|catalog)/")) }
        assertNone(scaleViolations(files.filter { it.name != "Dimens.kt" }, ::rawSizes))
    }

    /** A gap is a step of [FinoraSpacing] or the size of what stands there. The guide puts things where its drawing has them. */
    @Test
    fun `gaps come from FinoraSpacing`() {
        val gap = Regex("""\b(padding|spacedBy|PaddingValues)\([^()]*\b(Dimens|Dots|CapsuleBar|Squares|Receipt)\.(?!Input\.WheelItemHeight|Circle\b)""")
        val files = scaledFiles(UI, DS).filterNot { "/guide/" in it.invariantSeparatorsPath }
        assertNone(files.flatMap { f -> f.readLines().filter { gap.containsMatchIn(it) }.map { "${f.name}: ${it.trim()}" } })
    }

    /** A style picks its corners, and the numbers are in one place, [Corners]. */
    @Test
    fun `corners come from one scale`() = listOf("finora/Finora.kt", "nothing/Nothing.kt").forEach { path ->
        val shapes = File("$DS/theme/$path").readText().substringAfter("= StyleShapes(").substringBefore("\n)")
        assertTrue(path, "Corners.xs" in shapes)
        assertFalse(path, Regex("""\d\.dp""").containsMatchIn(shapes))
    }

    // The drawn phone of the guide has corners of its own.
    @Test
    fun `radii come from FinoraShape`() =
        assertNone(scaleViolations(scaledFiles(UI, "$DS/component", "$DS/finora", "$DS/nothing").filter { it.name != "PhoneFrame.kt" }) { rawRadii(withoutFunctions(it, "sliceShape")) })

    /** A style is what its own file says: `finora/Finora.kt`, `nothing/Nothing.kt`. Only `FinoraStyle.of` picks one of them. */
    @Test
    fun `the styles are kept apart`() {
        val (finora, nothing) = listOf("theme.finora", "theme.nothing")
        val all = uiFiles() + kt(DS)
        assertNone(all.filter { "import com.yehor.finora.designsystem.$finora" in it.readText() }.map { it.name } - "FinoraStyle.kt")
        assertNone(uiFiles().filter { nothing in it.readText() }.map { it.name })
        assertNone(kt("$DS/theme/finora").filter { nothing in it.readText() }.map { it.name })
    }

    private val hexColor = Regex("""\bColor\(\s*(0x[0-9A-Fa-f]{8}|\d+\s*,)""")

    /** `nothing/` and `finora/` hold what one style draws. Shared components choose between them; a style can be taken out with its folder. */
    @Test
    fun `the drawings of the styles are kept apart`() {
        val (finora, nothing) = listOf("designsystem.finora.", "designsystem.nothing.").map { "import com.yehor.finora.$it" }
        assertNone(kt("$DS/finora").filter { nothing in it.readText() }.map { it.name })
        assertNone(kt("$DS/nothing").filter { finora in it.readText() }.map { it.name })
        assertNone(uiFiles().filter { finora in it.readText() }.map { it.name })
        // The screens that have a layout of their own in Nothing.
        val ownLayout = setOf("AccountSquares.kt", "HomeWidgets.kt", "DataWidgets.kt", "DataDetails.kt", "PaymentStack.kt")
        assertNone(uiFiles().filter { it.name !in ownLayout && nothing in it.readText() }.map { it.name })
    }

    @Test
    fun `the numbers of colours are only in the palette`() =
        assertNone((uiFiles() + kt(DS)).filter { it.name !in setOf("Palette.kt", "ComponentCatalog.kt") && hexColor.containsMatchIn(it.readText()) }.map { it.name })

    /** One that stands for two things is one name, so that the palette does not fill up with almost the same reds and greys. */
    @Test
    fun `the palette has no colour twice`() {
        val colors = Regex("""0xFF[0-9A-F]{6}""").findAll(File("$DS/theme/Palette.kt").readText()).map { it.value }.toList()
        assertTrue("no colours", colors.isNotEmpty())
        assertNone(colors.groupBy { it }.filterValues { it.size > 1 }.keys.toList())
    }

    /** The styles give the colours their roles; everything else reads the roles. What people's data is stored with is the same in every style. */
    @Test
    fun `only the styles read the palette`() {
        val step = Regex("""\bPalette\.(?!Tones\b)[A-Z]\w+\.s\d|import \S+\.theme\.Palette\.(?!Tones\b)""")
        val readers = setOf("Palette.kt", "Finora.kt", "Nothing.kt", "FinanceColors.kt", "ColorPalette.kt")
        assertNone((uiFiles() + kt(DS)).filter { it.name !in readers && step.containsMatchIn(it.readText()) }.map { it.name })
    }

    /** A screen reads `MaterialTheme`, `FinoraShape` and the components. How they are drawn is not its business. */
    @Test
    fun `screens do not ask how the app looks`() {
        val own = Regex("""\b(FinoraStyle|LocalFinoraStyle|CardLook|Backdrop|Emphasis|ChartLook|DetailsLook|LayoutLook|BarLook|IconSet)\b""")
        assertNone(uiFiles().filter { own.containsMatchIn(it.readText()) }.map { it.name })
    }

    /** The setting names the looks, and nothing else in the app does. The catalog of the screens shows them all. */
    @Test
    fun `only the setting names the looks`() {
        val setting = setOf("SettingsScreen.kt", "SettingsViewModel.kt", "StyleChoice.kt", "ScreenCatalogPreviews.kt")
        assertNone(uiFiles().filter { it.name !in setting && Regex("""\b([Ss]tyleId)\b""").containsMatchIn(it.readText()) }.map { it.name })
    }

    /** The rest of a screen is told what its file has asked, or its two layouts would drift apart in many places. */
    @Test
    fun `only screens with two layouts ask for one`() {
        val asking = setOf("DashboardScreen.kt", "AccountsScreen.kt", "AccountDetailScreen.kt", "CategoryFormScreen.kt", "DataContent.kt", "GuideScreens.kt", "MoreSheet.kt",
            "StatisticsTiles.kt", "TransactionsScreen.kt", "TransactionsList.kt", "SampleTabs.kt", "RecurringScene.kt", "EventsUi.kt", "RecurringUi.kt",
            "SettingsScreen.kt", "GuideChapter.kt", "CategoriesScreens.kt", "PaymentSuggestionsScreen.kt", "CsvExportScreen.kt")
        assertNone(uiFiles().filter { it.name !in asking && Regex("""MaterialTheme\.widgets\b""").containsMatchIn(it.readText()) }.map { it.name })
    }

    @Test
    fun `only the emphasis draws a coloured shadow`() =
        assertNone((kt(DS) + kt(UI)).filter { it.name != "Emphasis.kt" && "spotColor" in it.readText() }.map { it.name })

    @Test
    fun `screens draw no page or card by hand`() =
        assertNone(scaleViolations(scaledFiles(UI)) { handmadePages(it) + handmadeCards(it) })

    // EditorAmount steps its font size down as digits are typed.
    @Test
    fun `screens override no text style`() =
        assertNone(scaleViolations(scaledFiles(UI)) { textOverrides(withoutFunctions(it, "EditorAmount")) })

    /** The drawings made of dots shade every dot by where it is, and those shares stay with the drawing. */
    @Test
    fun `alphas have names`() {
        val files = scaledFiles(UI, DS).filterNot { f -> f.name == "DotFigures.kt" || f.invariantSeparatorsPath.contains(Regex("/designsystem/(theme|catalog)/")) }
        assertNone(scaleViolations(files, ::rawAlphas))
    }

    /** Only an error that would not fit at all gets smaller, with a large font scale. */
    @Test
    fun `no text is below 11sp`() {
        val sizes = Regex("""val (\w+): TextUnit = ([\d.]+)\.sp""").findAll(File("$DS/theme/Dimens.kt").readText()).map { it.groupValues[1] to it.groupValues[2].toFloat() }.toList()
        assertTrue(sizes.isNotEmpty())
        assertNone(sizes.filter { (name, sp) -> sp < 11f && name != "MinErrorSize" }.map { "$it" })
    }

    @Test
    fun `screens use the shared text fields`() =
        assertNone(uiFiles().filter { "import androidx.compose.foundation.text.BasicTextField" in it.readText() }.map { it.name })
}
