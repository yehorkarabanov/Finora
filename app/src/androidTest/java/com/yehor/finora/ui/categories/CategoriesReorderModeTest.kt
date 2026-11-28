package com.yehor.finora.ui.categories

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.CategoryTree
import com.yehor.finora.domain.category.SiblingGroup
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.common.CategoryPickerModel
import com.yehor.finora.ui.common.PickerMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoriesReorderModeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val food = 1L

    private fun category(id: Long, name: String, parent: Long? = null, type: CategoryType = CategoryType.EXPENSE) =
        Category(id, name, "restaurant", null, type, parent, 0)

    private val tree = CategoryTree(
        listOf(
            category(food, "Food"),
            category(2, "Groceries", food),
            category(3, "Restaurants", food),
            category(4, "Transport"),
            category(5, "Travel"),
            category(6, "Between", type = CategoryType.TRANSFER),
        ),
    )

    private fun state(
        reordering: Boolean = false,
        expanded: Set<Long> = emptySet(),
        canReorder: Boolean = true,
        type: CategoryType = CategoryType.EXPENSE,
    ) = CategoriesUiState(
        tree = tree,
        type = type,
        rows = CategoryPickerModel.rows(tree, type, PickerMode.Assign(), expanded, query = ""),
        reordering = reordering,
        expanded = expanded,
        canReorder = canReorder,
    )

    private val edited = mutableListOf<Long>()
    private val toggled = mutableListOf<Long>()
    private val moves = mutableListOf<Triple<SiblingGroup, Int, Int>>()
    private var starts = 0
    private var finishes = 0

    private fun setContent(initial: CategoriesUiState): (CategoriesUiState) -> Unit {
        var current by mutableStateOf(initial)
        rule.setContent {
            PreviewTheme(dark = false) {
                CategoriesContent(
                    current,
                    onBack = {},
                    onType = {},
                    onToggle = { toggled += it },
                    onAdd = { _, _ -> },
                    onEdit = { edited += it },
                    onDelete = {},
                    onStartReorder = { starts++ },
                    onMove = { group, from, to -> moves += Triple(group, from, to) },
                    onFinishReorder = { finishes++ },
                )
            }
        }
        return { current = it }
    }

    private fun action(text: String, label: String) =
        rule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == label }

    @Test
    fun reorderButtonFollowsCanReorder() {
        val update = setContent(state())
        rule.onNodeWithContentDescription("Reorder categories").assertIsDisplayed()
        update(state(canReorder = false))
        rule.onNodeWithContentDescription("Reorder categories").assertDoesNotExist()
    }

    @Test
    fun reorderButtonStartsMode() {
        setContent(state())
        rule.onNodeWithContentDescription("Reorder categories").performClick()
        rule.runOnIdle { assertEquals(1, starts) }
    }

    @Test
    fun modeShowsDoneAndCompactRows() {
        setContent(state(reordering = true))
        rule.onNodeWithText("Done").assertIsDisplayed()
        rule.onNodeWithContentDescription("Reorder categories").assertDoesNotExist()
        rule.onNodeWithContentDescription("Add category").assertDoesNotExist()
        rule.onNodeWithText("2 subcategories").assertDoesNotExist()
        rule.onNodeWithContentDescription("More options").assertDoesNotExist()
        rule.onNodeWithText("Transport").performClick()
        rule.runOnIdle {
            assertEquals(emptyList<Long>(), edited)
            assertEquals(emptyList<Long>(), toggled)
        }
    }

    @Test
    fun chevronStillToggles() {
        val update = setContent(state(reordering = true))
        val expand = action("Food", "Expand")
        rule.runOnIdle { expand.action() }
        assertEquals(listOf(food), toggled)
        update(state(reordering = true, expanded = setOf(food)))
        rule.onNodeWithText("Groceries").assertIsDisplayed()
    }

    @Test
    fun moveActionsCallOnMoveWithGroup() {
        val update = setContent(state(reordering = true))
        val up = action("Travel", "Move up")
        rule.runOnIdle { up.action() }
        assertEquals(listOf(Triple(SiblingGroup(CategoryType.EXPENSE, null), 2, 1)), moves)

        update(state(reordering = true, expanded = setOf(food)))
        val down = action("Groceries", "Move down")
        rule.runOnIdle { down.action() }
        assertEquals(Triple(SiblingGroup(CategoryType.EXPENSE, food), 0, 1), moves.last())
    }

    @Test
    fun doneBackAndDisposeFinish() {
        var shown by mutableStateOf(true)
        rule.setContent {
            PreviewTheme(dark = false) {
                if (shown) {
                    CategoriesContent(
                        state(reordering = true),
                        onBack = {},
                        onType = {},
                        onToggle = {},
                        onAdd = { _, _ -> },
                        onEdit = {},
                        onDelete = {},
                        onFinishReorder = { finishes++ },
                    )
                }
            }
        }
        rule.onNodeWithText("Done").performClick()
        rule.runOnIdle { assertEquals(1, finishes) }
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.runOnIdle { assertEquals(2, finishes) }
        shown = false
        rule.runOnIdle { assertEquals(3, finishes) }
    }

    @Test
    fun doneStaysOnTabWithoutGroups() {
        setContent(state(reordering = true, type = CategoryType.TRANSFER, canReorder = false))
        rule.onNodeWithText("Done").assertIsDisplayed()
        rule.onNodeWithContentDescription("Reorder categories").assertDoesNotExist()
    }
}
