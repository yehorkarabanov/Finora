package com.yehor.finora.domain.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NameMatcherTest {
    private val plain = NameMatcher()

    /** Stand-ins for two transliteration rules that spell и differently. */
    private val russian: (String) -> String = { it.map { c -> CYRILLIC[c.lowercaseChar()] ?: "$c" }.joinToString("") }
    private val ukrainian: (String) -> String = { russian(it.lowercase().replace('и', 'y')) }
    private val matcher = NameMatcher(listOf(russian, ukrainian))

    @Test
    fun aBlankQueryMatchesEverything() {
        assertTrue(plain.matches("", "Denys"))
        assertTrue(plain.matches("   ", "Denys"))
    }

    @Test
    fun theStartOfAnyWordIsEnough() {
        assertTrue(plain.matches("main", "Main card"))
        assertTrue(plain.matches("CARD", "Main card"))
        assertTrue(plain.matches("main c", "Main card"))
        assertTrue(plain.matches("  main   card ", "Main  card"))
        assertTrue(plain.matches("smith", "Anna Kowalska-Smith"))
        assertFalse("not the middle of a word", plain.matches("ard", "Main card"))
        assertFalse(plain.matches("main x", "Main card"))
    }

    @Test
    fun anyVersionOfTheQueryMayMatchAnyVersionOfTheName() {
        assertTrue(matcher.matches("Денис", "Denys"))
        assertTrue(matcher.matches("Денис", "Denis"))
        assertTrue(matcher.matches("denys", "Денис"))
        assertTrue(matcher.matches("ден", "Denys"))
        assertFalse(matcher.matches("Денис", "Dennis"))
    }

    @Test
    fun apostrophesAreIgnoredOnBothSides() {
        listOf("ol'ga", "ol’ga", "olʼga", "olʹga", "ol′ga", "ol\"ga", "ol`ga").forEach {
            assertTrue(it, plain.matches(it, "Olga"))
            assertTrue(it, plain.matches("Olga", it))
        }
    }

    @Test
    fun aBrokenConverterIsSkipped() {
        val broken = NameMatcher(listOf({ _: String -> error("no such rule") }, ukrainian))
        assertTrue(broken.matches("Денис", "Denys"))
        assertTrue(NameMatcher(listOf { _: String -> error("no such rule") }).matches("денис", "Денис"))
    }

    @Test
    fun withoutConvertersTheSameAlphabetStillWorks() {
        assertTrue(plain.matches("денис", "Денис"))
        assertFalse(plain.matches("денис", "Denys"))
    }

    @Test
    fun aQueryOfSignsMatchesOnlyThoseSigns() {
        assertTrue(plain.matches("+", "+ Igor"))
        assertFalse(plain.matches("+", "Igor"))
        assertFalse("an apostrophe alone is not everything", plain.matches("'", "Igor"))
    }

    @Test
    fun preparedNamesAreNotConvertedAgain() {
        var calls = 0
        val counting = NameMatcher(listOf { text: String -> calls++; text })
        counting.prepare(listOf("Anna", "Denys"))
        calls = 0
        assertTrue(counting.matches("an", "Anna"))
        assertFalse(counting.matches("an", "Denys"))
        assertTrue("only the query was converted: $calls", calls <= 2)
    }

    private companion object {
        val CYRILLIC = mapOf('д' to "d", 'е' to "e", 'н' to "n", 'и' to "i", 'с' to "s")
    }
}
