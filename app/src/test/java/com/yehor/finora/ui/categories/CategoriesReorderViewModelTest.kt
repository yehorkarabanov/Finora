package com.yehor.finora.ui.categories

import com.yehor.finora.data.repo.CategoryRepository
import com.yehor.finora.domain.category.Category
import com.yehor.finora.domain.category.SiblingGroup
import com.yehor.finora.domain.model.CategoryType
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesReorderViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun cat(id: Long, type: CategoryType = CategoryType.EXPENSE, parent: Long? = null) =
        Category(id, "c$id", null, null, type, parent, 0)

    private val initial = listOf(
        cat(1), cat(2), cat(3), cat(11, parent = 1), cat(12, parent = 1), cat(20, CategoryType.INCOME),
    )
    private val source = MutableStateFlow(initial)
    private val repository = mockk<CategoryRepository>()
    private val top = SiblingGroup(CategoryType.EXPENSE, null)
    private val under1 = SiblingGroup(CategoryType.EXPENSE, 1)

    private fun TestScope.newViewModel(): CategoriesViewModel {
        every { repository.observeAll() } returns source
        every { repository.saveOrder(any()) } returns Job()
        val vm = CategoriesViewModel(repository)
        vm.state.onEach { }.launchIn(backgroundScope)
        runCurrent()
        return vm
    }

    private fun CategoriesViewModel.roots() = state.value.tree.rootsOf(CategoryType.EXPENSE).map { it.category.id }

    private fun CategoriesViewModel.childrenOf1() = state.value.tree.node(1)!!.children.map { it.category.id }

    @Test fun startCollapsesAndFinishRestores() = runTest {
        val vm = newViewModel()
        vm.toggle(1)
        vm.startReorder()
        assertTrue(vm.state.value.reordering)
        assertEquals(emptySet<Long>(), vm.state.value.expanded)
        vm.toggle(1)
        assertEquals(setOf(1L), vm.state.value.expanded)
        vm.toggle(1)
        vm.finishReorder()
        assertFalse(vm.state.value.reordering)
        assertEquals(setOf(1L), vm.state.value.expanded)
    }

    @Test fun movesReorderShownTree() = runTest {
        val vm = newViewModel()
        vm.startReorder()
        vm.moveCategory(top, 0, 2)
        assertEquals(listOf(2L, 3L, 1L), vm.roots())
        vm.moveCategory(under1, 1, 0)
        assertEquals(listOf(12L, 11L), vm.childrenOf1())
    }

    @Test fun finishSavesOnlyChangedGroupsOnce() = runTest {
        val vm = newViewModel()
        vm.startReorder()
        vm.moveCategory(top, 0, 2)
        vm.moveCategory(under1, 1, 0)
        vm.finishReorder()
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(mapOf(top to listOf(2L, 3L, 1L), under1 to listOf(12L, 11L))) }
        verify(exactly = 1) { repository.saveOrder(any()) }
    }

    @Test fun startAndFinishWithoutMoveDoesNotSave() = runTest {
        val vm = newViewModel()
        vm.startReorder()
        vm.finishReorder()
        verify(exactly = 0) { repository.saveOrder(any()) }
    }

    @Test fun startIsNoOpWhenTypeHasNothingToReorder() = runTest {
        val vm = newViewModel()
        vm.onType(CategoryType.INCOME)
        assertFalse(vm.state.value.canReorder)
        vm.startReorder()
        assertFalse(vm.state.value.reordering)
    }

    @Test fun tabSwitchKeepsMode() = runTest {
        val vm = newViewModel()
        vm.startReorder()
        vm.moveCategory(top, 0, 2)
        vm.onType(CategoryType.INCOME)
        assertTrue(vm.state.value.reordering)
        vm.onType(CategoryType.EXPENSE)
        assertEquals(listOf(2L, 3L, 1L), vm.roots())
    }

    @Test fun moveUsesShownOrder() = runTest {
        val vm = newViewModel()
        vm.startReorder()
        source.value = initial + cat(4)
        assertEquals(listOf(1L, 2L, 3L, 4L), vm.roots())
        vm.moveCategory(top, 3, 0)
        assertEquals(listOf(4L, 1L, 2L, 3L), vm.roots())
    }

    /** Real dispatching: the state flow catches up only when the scheduler runs, not inside a call. */
    @Test fun quickMovesThenFinishSaveTheCombinedOrder() {
        Dispatchers.setMain(StandardTestDispatcher())
        runTest {
            val vm = newViewModel()
            vm.startReorder()
            runCurrent()
            vm.moveCategory(top, 0, 2) // 2, 3, 1
            vm.moveCategory(top, 0, 2) // 3, 1, 2
            vm.finishReorder()
            runCurrent()
            verify(exactly = 1) { repository.saveOrder(mapOf(top to listOf(3L, 1L, 2L))) }
        }
    }

    @Test fun newcomerInChangedGroupIsSavedAfterDraftedIds() = runTest {
        val vm = newViewModel()
        vm.startReorder()
        vm.moveCategory(top, 0, 2)
        source.value = initial + cat(4)
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(mapOf(top to listOf(2L, 3L, 1L, 4L))) }
    }

    @Test fun groupOfParentDeletedMidModeIsDropped() = runTest {
        val vm = newViewModel()
        vm.startReorder()
        vm.moveCategory(top, 0, 2)
        vm.moveCategory(under1, 1, 0)
        // 1 is deleted: its children move up to the top level (C8).
        source.value = listOf(cat(2), cat(3), cat(11), cat(12), cat(20, CategoryType.INCOME))
        vm.finishReorder()
        verify(exactly = 1) { repository.saveOrder(mapOf(top to listOf(2L, 3L, 11L, 12L))) }
        verify(exactly = 1) { repository.saveOrder(any()) }
    }
}
