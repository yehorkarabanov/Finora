package com.yehor.finora.ui.guide

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** What Nora says has to exist, fit and carry the same labels in every language. */
class GuideStringsTest {

    private val english = read("values")
    private val translations = listOf("values-ru", "values-uk").associateWith(::read)

    private fun read(folder: String): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings_guide.xml")).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associate { it.getAttribute("name") to it.textContent }
    }

    @Test
    fun `every language says the same things`() = translations.forEach { (folder, strings) -> assertEquals(folder, english.keys, strings.keys) }

    @Test
    fun `placeholders match`() {
        val placeholder = Regex("""%\d\${'$'}[sd]""")
        fun marks(text: String) = placeholder.findAll(text).map { it.value }.toSet()
        translations.forEach { (folder, strings) ->
            assertEquals(folder, emptyList<String>(), english.keys.filter { marks(english.getValue(it)) != marks(strings[it].orEmpty()) })
        }
    }

    @Test
    fun `a step is short enough to read in one go`() {
        val tooLong = (translations + ("values" to english)).flatMap { (folder, strings) ->
            strings.filterKeys { Regex("""guide_\w+_\d_text(_google|_actions)?""").matches(it) }.filterValues { it.length > MAX_TEXT }.keys.map { "$folder:$it" }
        }
        assertEquals(emptyList<String>(), tooLong)
    }

    @Test
    fun `a title fits one line`() {
        val titles = (translations + ("values" to english))
            .flatMap { (folder, strings) -> strings.map { (name, text) -> "$folder:$name" to text } }.toMap()
            .filterKeys { Regex(""".*guide_\w+_\d_title""").matches(it) }
        assertTrue("no titles found", titles.isNotEmpty())
        assertEquals(emptyList<String>(), titles.filterValues { it.length > MAX_TITLE }.keys.toList())
    }

    private companion object {
        const val MAX_TEXT = 145
        const val MAX_TITLE = 28
    }
}
