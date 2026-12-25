package com.yehor.finora.ui.guide

import com.yehor.finora.designsystem.component.guide.NoraMood
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.guide.NoraPersonality
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.w3c.dom.Element

class NoraLinesTest {

    private fun read(folder: String): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings_nora.xml")).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate { it.getAttribute("name") to it.textContent }
    }

    @Test
    fun `both languages have the same lines, short enough for a remark`() {
        val english = read("values")
        val russian = read("values-ru")
        assertEquals(english.keys, russian.keys)
        assertEquals(emptyList<String>(), (english.entries + russian.entries).filter { it.value.length > MAX_REMARK }.map { it.key })
    }

    @Test
    fun `the classic Nora only explains, the others have a line of their own for every moment`() {
        NoraLine.entries.forEach { assertNull(it.textFor(NoraPersonality.CLASSIC)) }
        val others = NoraPersonality.entries - NoraPersonality.CLASSIC
        val texts = others.flatMap { personality -> NoraLine.entries.map { it.textFor(personality) } }
        assertEquals(others.size * NoraLine.entries.size, texts.filterNotNull().toSet().size)
    }

    @Test
    fun `remarks belong to steps that exist`() = GuideTopic.entries.forEach { topic ->
        val steps = topic.chapter.steps.size
        (steps..steps + 5).forEach { assertNull("$topic $it", lineFor(topic, it)) }
    }

    @Test
    fun `she takes a new pose with every calm step`() = GuideTopic.entries.forEach { topic ->
        val poses = (0..4).map { poseFor(topic, it, NoraMood.CALM) }
        poses.zipWithNext { before, after -> assertNotEquals("$topic $poses", before, after) }
    }

    private companion object {
        const val MAX_REMARK = 95
    }
}
