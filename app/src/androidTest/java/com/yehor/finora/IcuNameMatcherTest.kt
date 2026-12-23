package com.yehor.finora

import com.yehor.finora.data.search.IcuNameMatcher
import com.yehor.finora.domain.search.NameMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The transliteration rules are part of Android, so only a device can tell whether they exist and what they do. */
class IcuNameMatcherTest {
    private val source = IcuNameMatcher(Dispatchers.Default)
    private lateinit var matcher: NameMatcher

    @Before
    fun setUp() = runBlocking { matcher = source.get() }

    @Test
    fun everyRuleLoads() = assertEquals(3, IcuNameMatcher.rules().size)

    @Test
    fun namesAreFoundAcrossAlphabets() {
        listOf(
            "Денис" to "Denys",
            "Денис" to "Denis",
            "Ольга" to "Olga",
            "Sasha" to "Саша",
            "sasha" to "Саша Петренко",
            "Юлия" to "Yuliya",
            "Єгор" to "Yehor",
            "Анна" to "Anna Nowak",
            "lukasz" to "Łukasz",
            "jose" to "José",
            "ДЕН" to "Denys",
        ).forEach { (query, name) -> assertTrue("$query should find $name", matches(query, name)) }
    }

    @Test
    fun differentNamesStayDifferent() {
        assertFalse(matches("Денис", "Dennis"))
        assertFalse(matches("Анна", "Hanna"))
        assertFalse(matches("Igor", "Anna"))
    }

    @Test
    fun theMatcherIsBuiltOnce() = runBlocking { assertSame(matcher, source.get()) }

    private fun matches(query: String, name: String) = matcher.search(query)(name)
}
