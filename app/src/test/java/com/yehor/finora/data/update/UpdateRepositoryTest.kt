package com.yehor.finora.data.update

import com.yehor.finora.domain.update.AppVersion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateRepositoryTest {

    private class FakeClient : GitHubReleaseClient("http://unused") {
        var calls = 0
        var answer: () -> AppVersion = { AppVersion(1, 4, 0) }
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun latestVersion(): AppVersion {
            calls++
            gate?.await()
            return answer()
        }
    }

    private class MemoryStore(
        var latest: AppVersion? = null,
        var checkedAt: Long? = null,
        override var automaticChecksEnabled: Boolean = true,
        override var promptedAt: Long? = null,
    ) : UpdateStore {
        override fun read() = latest to checkedAt
        override fun write(latest: AppVersion, checkedAt: Long) {
            this.latest = latest
            this.checkedAt = checkedAt
        }
    }

    private var clock = 10 * DAY
    private val client = FakeClient()

    private fun repo(store: MemoryStore = MemoryStore(), current: String = "1.3.0") =
        UpdateRepository(client, store, current) { clock }

    @Test
    fun `first launch checks and caches the answer`() = runTest {
        val store = MemoryStore()
        val repo = repo(store)
        repo.start(this)
        advanceUntilIdle()
        assertEquals(1, client.calls)
        assertEquals(AppVersion(1, 4, 0), repo.status.value.latest)
        assertTrue(repo.status.value.updateAvailable)
        assertEquals(AppVersion(1, 4, 0) to clock, store.read())
    }

    @Test
    fun `launch skips the network within 24 hours and uses the cache`() = runTest {
        val repo = repo(MemoryStore(AppVersion(1, 3, 0), clock - DAY + 1))
        repo.start(this)
        advanceUntilIdle()
        assertEquals(0, client.calls)
        assertEquals(AppVersion(1, 3, 0), repo.status.value.latest)
        assertFalse(repo.status.value.updateAvailable)
    }

    @Test
    fun `launch checks again once the cache is a day old`() = runTest {
        val repo = repo(MemoryStore(AppVersion(1, 3, 0), clock - DAY))
        repo.start(this)
        advanceUntilIdle()
        assertEquals(1, client.calls)
    }

    @Test
    fun `turning automatic checks off hides a found update at once and after every relaunch`() = runTest {
        val store = MemoryStore(AppVersion(1, 4, 0), clock)
        val repo = repo(store)
        assertTrue(repo.status.value.showUpdate)

        repo.setAutomaticChecksEnabled(false)
        assertFalse(repo.status.value.showUpdate)

        clock += 2 * DAY
        val relaunched = repo(store)
        relaunched.start(this)
        advanceUntilIdle()
        assertEquals(0, client.calls)
        assertFalse(relaunched.status.value.automaticChecksEnabled)
        assertFalse(relaunched.status.value.showUpdate)
        assertFalse(relaunched.status.value.showResult)
    }

    @Test
    fun `turning automatic checks off also hides the result of an earlier manual check`() = runTest {
        val repo = repo()
        repo.checkNow()
        assertTrue(repo.status.value.showUpdate)
        repo.setAutomaticChecksEnabled(false)
        assertFalse(repo.status.value.showUpdate)
    }

    @Test
    fun `a manual check shows its result while automatic checks are off, until the next launch`() = runTest {
        val store = MemoryStore(automaticChecksEnabled = false)
        val repo = repo(store)
        repo.checkNow()
        assertEquals(1, client.calls)
        assertTrue(repo.status.value.showUpdate)
        assertFalse(repo(store).status.value.showUpdate)
    }

    @Test
    fun `turning automatic checks on checks right away if the cache is old`() = runTest {
        val store = MemoryStore(AppVersion(1, 3, 0), clock - DAY, automaticChecksEnabled = false)
        val repo = repo(store)
        repo.setAutomaticChecksEnabled(true)
        assertTrue(store.automaticChecksEnabled)
        assertEquals(1, client.calls)
        assertTrue(repo.status.value.showUpdate)
    }

    @Test
    fun `turning automatic checks on shows a fresh cached answer without a request`() = runTest {
        val repo = repo(MemoryStore(AppVersion(1, 4, 0), clock, automaticChecksEnabled = false))
        repo.setAutomaticChecksEnabled(true)
        assertEquals(0, client.calls)
        assertTrue(repo.status.value.showUpdate)
    }

    @Test
    fun `turning automatic checks on in a dev build does not check`() = runTest {
        val repo = repo(MemoryStore(automaticChecksEnabled = false), current = "0.0.0-dev")
        repo.setAutomaticChecksEnabled(true)
        assertEquals(0, client.calls)
    }

    @Test
    fun `launch prompts for a newer release, at most once a day`() = runTest {
        val store = MemoryStore()
        val first = repo(store)
        assertNull(first.prompt.value)
        first.start(this)
        advanceUntilIdle()
        assertEquals(AppVersion(1, 4, 0), first.prompt.value)

        clock += DAY - 1
        val sameDay = repo(store)
        sameDay.start(this)
        advanceUntilIdle()
        assertNull(sameDay.prompt.value)

        clock += 1
        val nextDay = repo(store)
        nextDay.start(this)
        advanceUntilIdle()
        assertEquals(AppVersion(1, 4, 0), nextDay.prompt.value)
    }

    @Test
    fun `launch prompts from the cache when offline`() = runTest {
        client.answer = { throw IOException("offline") }
        val repo = repo(MemoryStore(AppVersion(1, 4, 0), clock - 2 * DAY))
        repo.start(this)
        advanceUntilIdle()
        assertEquals(AppVersion(1, 4, 0), repo.prompt.value)
    }

    @Test
    fun `no prompt when up to date, in a dev build or with automatic checks off`() = runTest {
        val upToDate = repo(MemoryStore(AppVersion(1, 3, 0), clock))
        val dev = repo(MemoryStore(AppVersion(1, 4, 0), clock), current = "0.0.0-dev")
        val off = repo(MemoryStore(AppVersion(1, 4, 0), clock, automaticChecksEnabled = false))
        for (repo in listOf(upToDate, dev, off)) {
            repo.start(this)
            advanceUntilIdle()
            assertNull(repo.prompt.value)
        }
    }

    @Test
    fun `a manual check never prompts`() = runTest {
        val repo = repo()
        repo.checkNow()
        assertTrue(repo.status.value.showUpdate)
        assertNull(repo.prompt.value)
    }

    @Test
    fun `closing the prompt keeps the reminders on`() = runTest {
        val store = MemoryStore()
        val repo = repo(store)
        repo.start(this)
        advanceUntilIdle()
        repo.dismissPrompt()
        assertNull(repo.prompt.value)
        assertTrue(store.automaticChecksEnabled)
        assertTrue(repo.status.value.showUpdate)
    }

    @Test
    fun `turning automatic checks off closes the prompt for good, even for later releases`() = runTest {
        val store = MemoryStore()
        val repo = repo(store)
        repo.start(this)
        advanceUntilIdle()
        repo.setAutomaticChecksEnabled(false)
        assertNull(repo.prompt.value)

        client.answer = { AppVersion(2, 0, 0) }
        clock += 30 * DAY
        val later = repo(store)
        later.start(this)
        advanceUntilIdle()
        assertNull(later.prompt.value)
        assertEquals(1, client.calls)
    }

    @Test
    fun `manual check ignores the cache`() = runTest {
        val repo = repo(MemoryStore(AppVersion(1, 3, 0), clock))
        repo.checkNow()
        assertEquals(1, client.calls)
        assertEquals(AppVersion(1, 4, 0), repo.status.value.latest)
    }

    @Test
    fun `dev builds never check on launch, but a manual check works`() = runTest {
        val repo = repo(current = "0.0.0-dev")
        repo.start(this)
        advanceUntilIdle()
        assertEquals(0, client.calls)
        repo.checkNow()
        assertEquals(1, client.calls)
        assertFalse(repo.status.value.updateAvailable)
    }

    @Test
    fun `a failure keeps the cached answer and does not reset the 24 hour timer`() = runTest {
        val store = MemoryStore(AppVersion(1, 3, 0), clock - 2 * DAY)
        val repo = repo(store)
        client.answer = { throw IOException("offline") }
        repo.checkNow()
        val status = repo.status.value
        assertTrue(status.lastCheckFailed)
        assertFalse(status.checking)
        assertEquals(AppVersion(1, 3, 0), status.latest)
        assertEquals(clock - 2 * DAY, store.checkedAt)

        client.answer = { AppVersion(1, 4, 0) }
        repo.checkNow()
        assertFalse(repo.status.value.lastCheckFailed)
    }

    @Test
    fun `any exception is contained`() = runTest {
        val repo = repo()
        client.answer = { throw SecurityException("no INTERNET permission") }
        repo.checkNow()
        assertTrue(repo.status.value.lastCheckFailed)
        assertNull(repo.status.value.latest)
    }

    @Test
    fun `taps during a running check do not start another request`() = runTest {
        val repo = repo()
        client.gate = CompletableDeferred()
        launch { repo.checkNow() }
        advanceUntilIdle()
        assertTrue(repo.status.value.checking)
        repo.checkNow()
        client.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, client.calls)
        assertFalse(repo.status.value.checking)
    }

    private companion object {
        const val DAY = UpdateRepository.MAX_AGE_MS
    }
}
