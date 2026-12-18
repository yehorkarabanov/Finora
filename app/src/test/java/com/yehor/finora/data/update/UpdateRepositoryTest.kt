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

    private class MemoryStore(var latest: AppVersion? = null, var checkedAt: Long? = null) : UpdateCacheStore {
        override fun read() = latest to checkedAt
        override fun write(latest: AppVersion, checkedAt: Long) {
            this.latest = latest
            this.checkedAt = checkedAt
        }
    }

    private class MemoryPreferences(var value: Boolean = true) : UpdateCheckPreferences {
        override fun isEnabled() = value
        override fun setEnabled(enabled: Boolean) {
            value = enabled
        }
    }

    private var clock = 10 * DAY
    private val client = FakeClient()

    private fun repo(
        store: MemoryStore = MemoryStore(),
        current: String = "1.3.0",
        preferences: MemoryPreferences = MemoryPreferences(),
    ) = UpdateRepository(client, store, preferences, current) { clock }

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
    fun `disabled automatic checks stay off on launch but manual checks still work`() = runTest {
        val preferences = MemoryPreferences(value = false)
        val repo = repo(preferences = preferences)
        repo.start(this)
        advanceUntilIdle()
        assertEquals(0, client.calls)

        repo.checkNow()
        assertEquals(1, client.calls)
        assertTrue(repo.status.value.manualCheckRequested)

        repo.setAutomaticChecksEnabled(true)
        advanceUntilIdle()
        assertTrue(preferences.value)
        assertEquals(1, client.calls)
    }

    @Test
    fun `disabled automatic checks persist across repository instances`() = runTest {
        val preferences = MemoryPreferences()
        repo(preferences = preferences).setAutomaticChecksEnabled(false)

        val relaunched = repo(preferences = preferences)
        relaunched.start(this)
        advanceUntilIdle()

        assertFalse(relaunched.automaticChecksEnabled.value)
        assertEquals(0, client.calls)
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
