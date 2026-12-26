package com.yehor.finora.data.security

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The app lock switch. It belongs to the phone: no backup has it, and a restore or a data wipe keeps it. */
interface AppLockStore {
    var enabled: Boolean
}

private class PrefsAppLockStore(context: Context) : AppLockStore {
    private val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)

    override var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit { putBoolean(KEY_ENABLED, value) }

    private companion object {
        const val KEY_ENABLED = "enabled"
    }
}

/**
 * Whether the app is locked now. It is at a cold start and after [GRACE_MS] in the background, while the switch is on.
 *
 * A phone without a screen lock never locks the app: there is nothing to unlock it with, and removing the phone's lock
 * needed its PIN.
 */
@Singleton
class AppLockRepository internal constructor(
    private val store: AppLockStore,
    /** Whether the phone has a PIN, pattern or password. */
    private val phoneHasLock: () -> Boolean,
    /** Counts while the phone sleeps and does not follow clock changes. */
    private val now: () -> Long,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        store = PrefsAppLockStore(context),
        phoneHasLock = { context.getSystemService(KeyguardManager::class.java).isDeviceSecure },
        now = SystemClock::elapsedRealtime,
    )

    private val _enabled = MutableStateFlow(store.enabled)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _locked = MutableStateFlow(store.enabled && phoneHasLock())
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var leftAt: Long? = null

    fun canLock(): Boolean = phoneHasLock()

    /** The caller has checked the user first. */
    fun setEnabled(value: Boolean) {
        store.enabled = value
        _enabled.value = value
        if (!value) onUnlocked()
    }

    fun onBackground() {
        leftAt = now()
    }

    fun onForeground() {
        val away = leftAt?.let { now() - it }
        leftAt = null
        when {
            !phoneHasLock() -> _locked.value = false
            _enabled.value && away != null && away >= GRACE_MS -> _locked.value = true
        }
    }

    fun onUnlocked() {
        // The phone's PIN screen puts the app in the background; that time does not count.
        leftAt = null
        _locked.value = false
    }

    companion object {
        /** Long enough for the file picker or a message, short enough for a phone left on a table. */
        const val GRACE_MS = 60_000L
    }
}
