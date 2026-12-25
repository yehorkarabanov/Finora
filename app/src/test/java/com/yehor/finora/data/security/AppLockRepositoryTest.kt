package com.yehor.finora.data.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockRepositoryTest {

    private class FakeStore(override var enabled: Boolean) : AppLockStore

    private var now = 1_000_000L
    private var phoneHasLock = true

    private fun lock(enabled: Boolean) = AppLockRepository(FakeStore(enabled), { phoneHasLock }, { now })

    private fun AppLockRepository.awayFor(ms: Long) {
        onBackground()
        now += ms
        onForeground()
    }

    @Test
    fun `a cold start is locked only with the switch on`() {
        assertTrue(lock(enabled = true).locked.value)
        assertFalse(lock(enabled = false).locked.value)
    }

    @Test
    fun `the first screen after a cold start does not unlock by itself`() {
        val lock = lock(enabled = true)
        lock.onForeground()
        assertTrue(lock.locked.value)
    }

    @Test
    fun `a short trip does not lock and a minute does`() {
        val lock = lock(enabled = true).apply { onUnlocked() }
        lock.awayFor(AppLockRepository.GRACE_MS - 1)
        assertFalse(lock.locked.value)
        lock.awayFor(AppLockRepository.GRACE_MS)
        assertTrue(lock.locked.value)
    }

    @Test
    fun `short trips do not add up`() {
        val lock = lock(enabled = true).apply { onUnlocked() }
        repeat(5) { lock.awayFor(AppLockRepository.GRACE_MS / 2) }
        assertFalse(lock.locked.value)
    }

    @Test
    fun `time spent entering the PIN on the phone's own screen does not lock again`() {
        val lock = lock(enabled = true)
        // The PIN screen covers the app: it stops, the check passes, the app starts again.
        lock.onBackground()
        now += AppLockRepository.GRACE_MS * 2
        lock.onUnlocked()
        lock.onForeground()
        assertFalse(lock.locked.value)
    }

    @Test
    fun `with the switch off nothing locks`() {
        val lock = lock(enabled = false)
        lock.awayFor(AppLockRepository.GRACE_MS * 10)
        assertFalse(lock.locked.value)
    }

    @Test
    fun `turning it on does not lock the open app, the next minute away does`() {
        val lock = lock(enabled = false)
        lock.setEnabled(true)
        assertTrue(lock.enabled.value)
        assertFalse(lock.locked.value)
        lock.awayFor(AppLockRepository.GRACE_MS)
        assertTrue(lock.locked.value)
    }

    @Test
    fun `without a screen lock on the phone the app opens`() {
        phoneHasLock = false
        assertFalse(lock(enabled = true).locked.value)
    }

    @Test
    fun `removing the phone's lock opens a locked app`() {
        val lock = lock(enabled = true)
        phoneHasLock = false
        lock.awayFor(AppLockRepository.GRACE_MS)
        assertFalse(lock.locked.value)
    }

    @Test
    fun `the choice is stored`() {
        val store = FakeStore(false)
        AppLockRepository(store, { true }, { now }).setEnabled(true)
        assertTrue(store.enabled)
    }
}
