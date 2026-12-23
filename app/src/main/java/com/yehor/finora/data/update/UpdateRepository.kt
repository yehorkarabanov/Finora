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
    /** The user's choice. Off: no request on launch, and nothing about updates shows unless they ask. */
    val automaticChecksEnabled: Boolean = true,
    /** The user tapped "check" since launch and since the last change of [automaticChecksEnabled]. */
    val manualCheckRequested: Boolean = false,
) {
    /** A dev or otherwise untagged build: it is never "out of date". */
    val isReleaseBuild: Boolean get() = AppVersion.parse(current) != null
    val updateAvailable: Boolean get() = AppVersion.isNewer(latest?.toString(), current)

    /** With automatic checks off, a cached [latest] is stale and unasked for: only a manual check shows it. */
    val showResult: Boolean get() = automaticChecksEnabled || manualCheckRequested
    val showUpdate: Boolean get() = showResult && updateAvailable
}

/**
 * The last answer, the automatic-check choice and the last prompt, kept on the device: they are in no backup, and a
 * restore or a data wipe keeps them.
 */
interface UpdateStore {
    var automaticChecksEnabled: Boolean

    /** When a launch last prompted for an update. */
    var promptedAt: Long?
    fun read(): Pair<AppVersion?, Long?>
    fun write(latest: AppVersion, checkedAt: Long)
}

private class PrefsUpdateStore(context: Context) : UpdateStore {
    private val prefs = context.getSharedPreferences("update_check", Context.MODE_PRIVATE)

    override var automaticChecksEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTOMATIC_CHECKS, true)
        set(value) = prefs.edit { putBoolean(KEY_AUTOMATIC_CHECKS, value) }

    override var promptedAt: Long?
        get() = readTime(KEY_PROMPTED_AT)
        set(value) = prefs.edit { if (value == null) remove(KEY_PROMPTED_AT) else putLong(KEY_PROMPTED_AT, value) }

    override fun read(): Pair<AppVersion?, Long?> =
        prefs.getString(KEY_LATEST, null)?.let(AppVersion::parse) to readTime(KEY_CHECKED_AT)

    override fun write(latest: AppVersion, checkedAt: Long) {
        prefs.edit {
            putString(KEY_LATEST, latest.toString())
            putLong(KEY_CHECKED_AT, checkedAt)
        }
    }

    private fun readTime(key: String): Long? = prefs.getLong(key, -1L).takeIf { it >= 0 }

    private companion object {
        const val KEY_LATEST = "latest"
        const val KEY_CHECKED_AT = "checked_at"
        const val KEY_AUTOMATIC_CHECKS = "automatic_checks_enabled"
        const val KEY_PROMPTED_AT = "prompted_at"
    }
}

/**
 * Checks GitHub for a newer release once a day on launch (release builds only) when enabled, and
 * whenever the user taps the version row. A launch that knows of a newer release also raises [prompt],
 * at most once a day. Failures are silent apart from [UpdateStatus.lastCheckFailed].
 */
@Singleton
class UpdateRepository internal constructor(
    private val client: GitHubReleaseClient,
    private val store: UpdateStore,
    currentVersion: String,
    private val now: () -> Long,
) {
    @Inject
    constructor(client: GitHubReleaseClient, @ApplicationContext context: Context) :
        this(client, PrefsUpdateStore(context), BuildConfig.VERSION_NAME, System::currentTimeMillis)

    private val mutex = Mutex()
    private val _status: MutableStateFlow<UpdateStatus>
    private val _prompt = MutableStateFlow<AppVersion?>(null)
    private var checkedAt: Long?

    init {
        val (latest, at) = store.read()
        checkedAt = at
        _status = MutableStateFlow(
            UpdateStatus(
                current = currentVersion,
                latest = latest,
                automaticChecksEnabled = store.automaticChecksEnabled,
            ),
        )
    }

    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    /** The release to offer in a dialog now, or null. */
    val prompt: StateFlow<AppVersion?> = _prompt.asStateFlow()

    /** Launch hook: checks if the cached answer is older than [MAX_AGE_MS] (or there is none), then prompts. */
    fun start(scope: CoroutineScope) {
        scope.launch {
            checkAutomatically()
            promptIfDue()
        }
    }

    /** "Later": the next prompt is a day after this one. */
    fun dismissPrompt() {
        _prompt.value = null
    }

    /** Ignores the cache. */
    suspend fun checkNow() {
        _status.update { it.copy(manualCheckRequested = true) }
        check(force = true)
    }

    /** Off hides a found update at once, even one from a manual check. On checks now if the cache is old. */
    suspend fun setAutomaticChecksEnabled(enabled: Boolean) {
        store.automaticChecksEnabled = enabled
        _status.update { it.copy(automaticChecksEnabled = enabled, manualCheckRequested = false) }
        if (!enabled) dismissPrompt()
        checkAutomatically()
    }

    private suspend fun checkAutomatically() {
        val status = _status.value
        if (status.automaticChecksEnabled && status.isReleaseBuild) check(force = false)
    }

    private fun promptIfDue() {
        val status = _status.value
        if (!status.automaticChecksEnabled || !status.updateAvailable || isWithinADay(store.promptedAt)) return
        store.promptedAt = now()
        _prompt.value = status.latest
    }

    private fun isWithinADay(at: Long?): Boolean = at != null && now() - at in 0 until MAX_AGE_MS

    private suspend fun check(force: Boolean) {
        if (!mutex.tryLock()) return // a check is already running; its result covers this one
        try {
            if (!force && isWithinADay(checkedAt)) return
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
