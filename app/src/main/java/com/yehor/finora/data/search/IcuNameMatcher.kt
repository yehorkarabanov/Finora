package com.yehor.finora.data.search

import android.icu.text.Transliterator
import com.yehor.finora.di.DefaultDispatcher
import com.yehor.finora.domain.search.NameMatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The app's one [NameMatcher] with the transliteration rules built into Android. */
@Singleton
class IcuNameMatcher @Inject constructor(@DefaultDispatcher private val dispatcher: CoroutineDispatcher) {
    private val mutex = Mutex()
    private var matcher: NameMatcher? = null

    /** Loading the rules takes about 0.3 s, so it happens once and off the main thread. */
    suspend fun get(): NameMatcher = mutex.withLock {
        matcher ?: withContext(dispatcher) { NameMatcher(rules()) }.also { matcher = it }
    }

    companion object {
        /** The second step drops accents, "Łukasz" included. */
        private val RULES = listOf("Any-Latin", "Russian-Latin/BGN", "Ukrainian-Latin/BGN").map { "$it; Latin-ASCII" }

        /** The rules this device has; search works with whatever is there. */
        fun rules(): List<(String) -> String> = RULES.mapNotNull { id ->
            runCatching { Transliterator.getInstance(id) }.getOrNull()?.let { rule -> { text: String -> rule.transliterate(text) } }
        }
    }
}
