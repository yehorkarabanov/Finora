package com.yehor.finora.data.update

import android.content.Context
import androidx.core.content.edit
import com.yehor.finora.BuildConfig
import com.yehor.finora.domain.update.AppVersion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

/** What Settings shows about the installed version and the latest release. */
data class UpdateStatus(
    val current: String,
    /** The latest release seen, from the last successful check (cached across launches). */
    val latest: AppVersion? = null,
    val checking: Boolean = false,
    /** The last check failed; [latest] may still hold an older answer. */
    val lastCheckFailed: Boolean = false,
    /** True after the user explicitly checks, so disabling automatic reminders doesn't hide that result. */
    val manualCheckRequested: Boolean = false,
) {
    /** A dev or otherwise untagged build: it is never "out of date". */
    val isReleaseBuild: Boolean get() = AppVersion.parse(current) != null
    val updateAvailable: Boolean get() = AppVersion.isNewer(latest?.toString(), current)
}

/** The last answer, kept on the device. Not user data: it is in no backup and a restore keeps it. */
interface UpdateCacheStore {
    fun read(): Pair<AppVersion?, Long?>
    fun write(latest: AppVersion, checkedAt: Long)
}

interface UpdateCheckPreferences {
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)
}

private class PrefsUpdateCacheStore(context: Context) : UpdateCacheStore {
    private val prefs = context.getSharedPreferences("update_check", Context.MODE_PRIVATE)

    override fun read(): Pair<AppVersion?, Long?> =
        prefs.getString(KEY_LATEST, null)?.let(AppVersion::parse) to
            prefs.getLong(KEY_CHECKED_AT, -1L).takeIf { it >= 0 }

    override fun write(latest: AppVersion, checkedAt: Long) {
        prefs.edit {
            putString(KEY_LATEST, latest.toString())
            putLong(KEY_CHECKED_AT, checkedAt)
        }
    }

    private companion object {
        const val KEY_LATEST = "latest"
        const val KEY_CHECKED_AT = "checked_at"
    }
}

private class PrefsUpdateCheckPreferences(context: Context) : UpdateCheckPreferences {
    private val prefs = context.getSharedPreferences("update_check", Context.MODE_PRIVATE)

    override fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    override fun setEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    private companion object {
        const val KEY_ENABLED = "automatic_checks_enabled"
    }
}

/**
 * Checks GitHub for a newer release once a day on launch (release builds only) when enabled, and
 * whenever the user taps the version row. Failures are silent apart from [UpdateStatus.lastCheckFailed].
 */
@Singleton
class UpdateRepository internal constructor(
    private val client: GitHubReleaseClient,
    private val store: UpdateCacheStore,
    private val preferences: UpdateCheckPreferences,
    currentVersion: String,
    private val now: () -> Long,
) {
    @Inject
    constructor(client: GitHubReleaseClient, @ApplicationContext context: Context) :
        this(
            client,
            PrefsUpdateCacheStore(context),
            PrefsUpdateCheckPreferences(context),
            BuildConfig.VERSION_NAME,
            System::currentTimeMillis,
        )

    private val mutex = Mutex()
    private val _status: MutableStateFlow<UpdateStatus>
    private val _automaticChecksEnabled = MutableStateFlow(preferences.isEnabled())
    private var applicationScope: CoroutineScope? = null
    private var checkedAt: Long?

    init {
        val (latest, at) = store.read()
        checkedAt = at
        _status = MutableStateFlow(UpdateStatus(current = currentVersion, latest = latest))
    }

    val status: StateFlow<UpdateStatus> = _status.asStateFlow()
    val automaticChecksEnabled: StateFlow<Boolean> = _automaticChecksEnabled.asStateFlow()

    /** Launch hook: checks if the cached answer is older than [MAX_AGE_MS] (or there is none). */
    fun start(scope: CoroutineScope) {
        applicationScope = scope
        if (!_automaticChecksEnabled.value || !_status.value.isReleaseBuild) return
        scope.launch { check(force = false) }
    }

    /** Ignores the cache. */
    suspend fun checkNow() {
        _status.update { it.copy(manualCheckRequested = true) }
        check(force = true)
    }

    fun setAutomaticChecksEnabled(enabled: Boolean) {
        if (_automaticChecksEnabled.value == enabled) return
        preferences.setEnabled(enabled)
        _automaticChecksEnabled.value = enabled
        if (!enabled) {
            _status.update { it.copy(manualCheckRequested = false) }
        } else if (_status.value.isReleaseBuild) {
            applicationScope?.launch { check(force = false) }
        }
    }

    private suspend fun check(force: Boolean) {
        if (!mutex.tryLock()) return // a check is already running; its result covers this one
        try {
            val at = checkedAt
            if (!force && at != null && now() - at in 0 until MAX_AGE_MS) return
            _status.update { it.copy(checking = true) }
            val result = try {
                Result.success(client.latestVersion())
            } catch (e: CancellationException) {
                _status.update { it.copy(checking = false) }
                throw e
            } catch (e: Exception) {
                // Any failure (no network, HTTP, payload, missing permission) only marks the check failed:
                // this runs on the app scope, which has no exception handler.
                Result.failure(e)
            }
            result.onSuccess { latest ->
                val time = now()
                checkedAt = time
                store.write(latest, time)
                _status.update { it.copy(latest = latest, checking = false, lastCheckFailed = false) }
            }.onFailure {
                _status.update { it.copy(checking = false, lastCheckFailed = true) }
            }
        } finally {
            mutex.unlock()
        }
    }

    companion object {
        const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    }
}
