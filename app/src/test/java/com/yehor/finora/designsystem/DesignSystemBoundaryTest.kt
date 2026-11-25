package com.yehor.finora.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private const val UI = "src/main/java/com/yehor/finora/ui"

// Material3 components the screens must not import any more. Every later task appends here.
private val BANNED_M3 = listOf("AlertDialog", "Card", "TextButton", "OutlinedButton", "Button", "HorizontalDivider", "VerticalDivider", "Switch",
    "TopAppBar", "IconButton", "ListItem", "ModalBottomSheet", "Checkbox", "TriStateCheckbox", "RadioButton")

// Spec B owns the picker dialogs; their TextButtons go when those files are deleted.
private val SPEC_B_EXEMPT = mapOf(
    "TextButton" to setOf(
        "DatePickerDialogs.kt",
        "DateRangePickerDialog.kt",
        "DateTimePickerDialog.kt"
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
)

class DesignSystemBoundaryTest {
    private fun kt(path: String) =
        File(path).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun uiFiles(): List<File> = kt(UI).also { assertTrue("no screen files scanned", it.isNotEmpty()) }

    /** `"File.kt: Name"` for each ui file importing a banned `androidx.compose.material3.<Name>` outside its exemptions. */
    private fun m3ImportViolations(banned: List<String>, exempt: Map<String, Set<String>>): List<String> {
        val files = uiFiles()
        return banned.flatMap { name ->
            val line = "import androidx.compose.material3.$name"
            files.filter { f ->
                f.name !in exempt[name].orEmpty() && f.readLines().any { it.trim() == line }
            }.map { "${it.name}: $name" }
        }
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
