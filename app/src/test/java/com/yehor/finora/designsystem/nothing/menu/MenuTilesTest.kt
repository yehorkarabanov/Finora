package com.yehor.finora.designsystem.nothing.menu

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.menu.MenuAction
import org.junit.Assert.assertEquals
import org.junit.Test

/** How many tiles stand side by side, and what stands apart. */
class MenuTilesTest {
    private val icon = ImageVector.Builder("icon", 1.dp, 1.dp, 1f, 1f).build()

    private fun action(label: String, destructive: Boolean = false) = MenuAction(label, icon, {}, destructive)
    private fun actions(count: Int) = List(count) { action("$it") }
    private fun sizes(count: Int, perRow: Int = 3) = menuRows(actions(count), perRow).rows.map { it.size }

    @Test
    fun `at most three side by side, and never one alone under others`() {
        assertEquals(listOf(1), sizes(1))
        assertEquals(listOf(3), sizes(3))
        assertEquals(listOf(2, 2), sizes(4))
        assertEquals(listOf(3, 2), sizes(5))
        assertEquals(listOf(3, 3), sizes(6))
    }

    @Test
    fun `there can be two, or one, side by side`() {
        assertEquals(listOf(2, 1), sizes(3, perRow = 2))
        assertEquals(listOf(2, 2), sizes(4, perRow = 2))
        assertEquals(listOf(1, 1, 1), sizes(3, perRow = 1))
    }

    @Test
    fun `as many side by side as leave the longest word whole`() {
        // Three of 100 with gaps of 8, less paddings of 24.
        assertEquals(3, tilesPerRow(longestWord = 76, width = 316, gap = 8, paddings = 24))
        assertEquals(2, tilesPerRow(longestWord = 77, width = 316, gap = 8, paddings = 24))
        assertEquals(1, tilesPerRow(longestWord = 131, width = 316, gap = 8, paddings = 24))
        assertEquals("nothing smaller than one", 1, tilesPerRow(longestWord = 900, width = 316, gap = 8, paddings = 24))
    }

    @Test
    fun `the order stays`() =
        assertEquals(listOf("0", "1", "2", "3", "4"), menuRows(actions(5)).rows.flatten().map { it.label })

    @Test
    fun `what deletes stands apart wherever it is in the list`() {
        val delete = action("Delete", destructive = true)
        val rows = menuRows(listOf(delete) + actions(2))
        assertEquals(listOf(delete), rows.apart)
        assertEquals(listOf("0", "1"), rows.rows.single().map { it.label })
    }

    @Test
    fun `only delete`() {
        val rows = menuRows(listOf(action("Delete", destructive = true)))
        assertEquals(emptyList<List<MenuAction>>(), rows.rows)
        assertEquals(1, rows.apart.size)
    }
}
