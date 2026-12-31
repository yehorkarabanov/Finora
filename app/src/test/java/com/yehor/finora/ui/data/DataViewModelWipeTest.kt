package com.yehor.finora.ui.data

import com.yehor.finora.data.repo.BackupRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataViewModelWipeTest {

    private val dispatcher = StandardTestDispatcher()
    private val backup = mockk<BackupRepository>(relaxed = true)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.newViewModel(): DataViewModel {
        coEvery { backup.getLiveSummary() } throws IllegalStateException("no db in unit tests")
        coEvery { backup.wipeAllData() } returns Result.success(Unit)
        return DataViewModel(backup, dispatcher).also { advanceUntilIdle() }
    }

    @Test
    fun `the months are read once, when they are shown`() = runTest(dispatcher) {
        coEvery { backup.getOperationTimes(any()) } returns emptyList()
        val vm = newViewModel()
        coVerify(exactly = 0) { backup.getOperationTimes(any()) }
        assertNull(vm.state.value.months)

        repeat(2) { vm.loadMonths() }
        advanceUntilIdle()
        assertNotNull(vm.state.value.months)
        coVerify(exactly = 1) { backup.getOperationTimes(any()) }
    }

    @Test
    fun `delete stays locked for the wait, then needs a second confirm`() = runTest(dispatcher) {
        val vm = newViewModel()
        vm.requestWipe()
        runCurrent()
        assertEquals(WipeState.Warning(WIPE_WAIT_SECONDS), vm.state.value.wipeState)

        advanceTimeBy(WIPE_WAIT_SECONDS * 1_000L - 1)
        assertEquals(WipeState.Warning(1), vm.state.value.wipeState)
        vm.continueWipe() // still locked: ignored
        assertEquals(WipeState.Warning(1), vm.state.value.wipeState)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(WipeState.Warning(0), vm.state.value.wipeState)
        vm.confirmWipe() // the final confirm is not shown yet: ignored
        coVerify(exactly = 0) { backup.wipeAllData() }

        vm.continueWipe()
        assertEquals(WipeState.FinalConfirm, vm.state.value.wipeState)
        coVerify(exactly = 0) { backup.wipeAllData() }

        vm.confirmWipe()
        runCurrent()
        assertEquals(WipeState.Wiping, vm.state.value.wipeState)
        assertTrue(vm.state.value.isBusy)
        coVerify(exactly = 1) { backup.wipeAllData() }
    }

    @Test
    fun `cancel on the first dialog stops the timer`() = runTest(dispatcher) {
        val vm = newViewModel()
        vm.requestWipe()
        advanceTimeBy(3_000)
        vm.dismissWipe()
        advanceUntilIdle()
        assertEquals(WipeState.Idle, vm.state.value.wipeState)
        vm.continueWipe()
        vm.confirmWipe()
        coVerify(exactly = 0) { backup.wipeAllData() }
    }

    @Test
    fun `cancel on the final dialog deletes nothing`() = runTest(dispatcher) {
        val vm = newViewModel()
        vm.requestWipe()
        advanceUntilIdle()
        vm.continueWipe()
        vm.dismissWipe()
        vm.confirmWipe()
        advanceUntilIdle()
        assertEquals(WipeState.Idle, vm.state.value.wipeState)
        coVerify(exactly = 0) { backup.wipeAllData() }
    }

    @Test
    fun `a failed wipe is reported and frees the screen`() = runTest(dispatcher) {
        val vm = newViewModel()
        coEvery { backup.wipeAllData() } returns Result.failure(IllegalStateException("no activity"))
        vm.requestWipe()
        advanceUntilIdle()
        vm.continueWipe()
        vm.confirmWipe()
        advanceUntilIdle()
        assertEquals(WipeState.Failed, vm.state.value.wipeState)
        assertFalse(vm.state.value.isBusy)
        vm.dismissWipe()
        assertEquals(WipeState.Idle, vm.state.value.wipeState)
    }

    @Test
    fun `a second tap on the row does not restart the timer`() = runTest(dispatcher) {
        val vm = newViewModel()
        vm.requestWipe()
        advanceTimeBy(4_000)
        vm.requestWipe()
        runCurrent()
        assertEquals(WipeState.Warning(WIPE_WAIT_SECONDS - 4), vm.state.value.wipeState)
        vm.dismissWipe()
    }
}
