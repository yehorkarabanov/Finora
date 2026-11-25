package com.yehor.finora.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private const val UI = "src/main/java/com/yehor/finora/ui"

// Material3 components the screens must not import any more. Every later task appends here.
private val BANNED_M3 = listOf("AlertDialog", "Card", "TextButton", "OutlinedButton", "Button", "HorizontalDivider", "VerticalDivider", "Switch",
    "TopAppBar", "IconButton", "ListItem", "ModalBottomSheet", "Checkbox", "TriStateCheckbox", "RadioButton",
    "OutlinedCard", "ElevatedCard", "ElevatedButton", "FilledTonalButton", "FilledIconButton", "FilledTonalIconButton",
    "OutlinedIconButton", "BasicAlertDialog", "Divider", "SearchBar", "DockedSearchBar", "BottomSheetScaffold",
    "TimePicker", "rememberTimePickerState")

// Spec B owns the picker dialogs; their TextButtons go when those files are deleted.
private val SPEC_B_EXEMPT = mapOf(
    "TextButton" to setOf(
        "DatePickerDialogs.kt",
        "DateRangePickerDialog.kt"
    ),
)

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
        assertEquals(emptyList<String>(), m3ImportViolations(BANNED_M3, SPEC_B_EXEMPT))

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
    fun `ui imports no material icons`() =
        assertEquals(
            emptyList<String>(),
            uiFiles().filter { f ->
                f.readLines().any { it.trim().startsWith("import androidx.compose.material.icons") }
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

    // Nav transitions keep their own specs (navigation/NavTransitions.kt).
    @Test
    fun `ui has no ad-hoc tween or spring`() =
        assertEquals(
            emptyList<String>(),
            uiFiles().filter {
                it.name != "NavTransitions.kt" && Regex("""\b(tween|spring)\(""").containsMatchIn(it.readText())
            }.map { it.name })
}
