package com.yehor.finora.ui.guide

import com.yehor.finora.R
import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import com.yehor.finora.ui.guide.scenes.WelcomeChapter
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.w3c.dom.Element

class NoraLinesTest {

    private val talkative = NoraPersonality.entries - NoraPersonality.CLASSIC

    /** The welcome has no topic. */
    private val topics: List<GuideTopic?> = GuideTopic.entries + null

    private fun Element.children(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

    private fun read(folder: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings_nora.xml")).documentElement

    private fun Element.strings(): Map<String, String> = children("string").associate { it.getAttribute("name") to it.textContent }

    private fun Element.arrays(): Map<String, List<String>> =
        children("string-array").associate { array -> array.getAttribute("name") to array.children("item").map { it.textContent } }

    private fun NoraPersonality.arrayName(topic: GuideTopic?) = "nora_${name.lowercase()}_${topic?.name?.lowercase() ?: "welcome"}"

    @Test
    fun `every language has the same lines, short enough for a remark`() {
        val english = read("values")
        LANGUAGES.forEach { language ->
            assertEquals(language, english.strings().keys, read(language).strings().keys)
            assertEquals(language, english.arrays().keys, read(language).arrays().keys)
        }
        val all = LANGUAGES.map(::read).flatMap { it.strings().values + it.arrays().values.flatten() }
        assertEquals(emptyList<String>(), all.filter { it.length > MAX_REMARK || it.isBlank() })
    }

    @Test
    fun `every personality has a remark of its own for every step`() = LANGUAGES.forEach { language ->
        val arrays = read(language).arrays()
        val expected = talkative.flatMap { personality ->
            topics.map { personality.arrayName(it) to (it?.chapter ?: WelcomeChapter).steps.size }
        }.toMap()
        assertEquals(language, expected, arrays.mapValues { it.value.size })
    }

    @Test
    fun `nobody says the same thing twice`() = LANGUAGES.forEach { language ->
        val resources = read(language)
        val lines = resources.strings().values + resources.arrays().values.flatten()
        assertEquals(language, emptySet<String>(), lines.groupingBy { it }.eachCount().filterValues { it > 1 }.keys)
    }

    @Test
    fun `every remark is said by the right Nora in the right place`() {
        talkative.forEach { personality ->
            NoraLine.entries.forEach { line ->
                val name = "nora_${personality.name.lowercase()}_${line.name.lowercase()}"
                assertEquals(name, R.string::class.java.getField(name).getInt(null), line.textFor(personality))
            }
            topics.forEach { topic ->
                val name = personality.arrayName(topic)
                assertEquals(name, R.array::class.java.getField(name).getInt(null), personality.remarksFor(topic))
            }
        }
    }

    @Test
    fun `the classic Nora only explains`() {
        NoraLine.entries.forEach { assertNull(it.textFor(NoraPersonality.CLASSIC)) }
        topics.forEach { assertNull(NoraPersonality.CLASSIC.remarksFor(it)) }
    }

    @Test
    fun `she takes a new pose with every calm step`() = GuideTopic.entries.forEach { topic ->
        val poses = (0..4).map { poseFor(topic, it, NoraMood.CALM) }
        poses.zipWithNext { before, after -> assertNotEquals("$topic $poses", before, after) }
    }

    private companion object {
        const val MAX_REMARK = 95
        val LANGUAGES = listOf("values", "values-ru", "values-uk")
    }
}
