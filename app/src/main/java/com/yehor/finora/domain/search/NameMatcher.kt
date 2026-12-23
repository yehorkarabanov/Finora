package com.yehor.finora.domain.search

import java.util.concurrent.ConcurrentHashMap

/**
 * Finds names whatever alphabet they are typed in. A text is compared in several versions: as it is and through each of
 * [converters] (transliteration rules), because one rule can't cover every spelling ("Денис" is `denis` by one and
 * `denys` by another). A name matches when any version of the query starts any word of any version of the name.
 */
class NameMatcher(private val converters: List<(String) -> String> = emptyList()) {
    private val names = ConcurrentHashMap<String, Set<String>>()

    /** Converts [names] ahead of the first search; call it off the main thread. */
    fun prepare(names: Collection<String>) = names.forEach { versionsOfName(it) }

    /** Whether a name matches [query], which is converted once for all names; a blank one matches every name. */
    fun search(query: String): (name: String) -> Boolean {
        if (query.isBlank()) return { true }
        val wanted = versions(query)
        return { name -> versionsOfName(name).any { version -> wanted.any { version.hasWordsStartingWith(it) } } }
    }

    private fun versionsOfName(name: String): Set<String> = names.getOrPut(name) { versions(name) }

    private fun versions(text: String): Set<String> =
        (listOf(text) + converters.mapNotNull { convert -> runCatching { convert(text) }.getOrNull() })
            .mapTo(LinkedHashSet()) { it.simplified() }
            .apply { remove("") }

    private fun String.simplified(): String =
        filterNot { it in APOSTROPHES }.lowercase().trim().replace(SPACES, " ")

    private fun String.hasWordsStartingWith(query: String): Boolean =
        indices.any { i -> (i == 0 || !this[i - 1].isLetterOrDigit()) && startsWith(query, i) }

    private companion object {
        /** What rules write for a soft or hard sign, and what people type instead. */
        const val APOSTROPHES = "'’‘ʼʹʺ′″\"`"
        val SPACES = Regex("\\s+")
    }
}
