package com.yehor.finora.ui.guide

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** What Nora says has to exist, fit and carry the same labels in both languages. */
class GuideStringsTest {

    private val english = read("values")
    private val russian = read("values-ru")

    private fun read(folder: String): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings_guide.xml")).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate { it.getAttribute("name") to it.textContent }
    }

    @Test
    fun `both languages say the same things`() = assertEquals(english.keys, russian.keys)

    @Test
    fun `placeholders match`() {
        val placeholder = Regex("""%\d\${'$'}[sd]""")
        fun marks(text: String) = placeholder.findAll(text).map { it.value }.toSet()
        assertEquals(emptyList<String>(), english.keys.filter { marks(english.getValue(it)) != marks(russian[it].orEmpty()) })
    }

    @Test
    fun `a step is short enough to read in one go`() {
        val tooLong = listOf(english, russian).flatMap { language ->
            language.filterKeys { Regex("""guide_\w+_\d_text(_google|_actions)?""").matches(it) }.filterValues { it.length > MAX_TEXT }.keys
        }
        assertEquals(emptyList<String>(), tooLong)
    }

    @Test
    fun `a title fits one line`() {
        val titles = (english + russian.mapKeys { "ru:${it.key}" }).filterKeys { Regex(""".*guide_\w+_\d_title""").matches(it) }
        assertTrue("no titles found", titles.isNotEmpty())
        assertEquals(emptyList<String>(), titles.filterValues { it.length > MAX_TITLE }.keys.toList())
    }

    private companion object {
        const val MAX_TEXT = 145
        const val MAX_TITLE = 28
    }
}
