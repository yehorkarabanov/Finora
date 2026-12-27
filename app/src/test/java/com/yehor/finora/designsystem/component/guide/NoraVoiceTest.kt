package com.yehor.finora.designsystem.component.guide

import com.yehor.finora.designsystem.component.guide.NoraMouth.ROUND
import com.yehor.finora.designsystem.component.guide.NoraMouth.SHUT
import com.yehor.finora.designsystem.component.guide.NoraMouth.SMALL
import com.yehor.finora.designsystem.component.guide.NoraMouth.WIDE
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the letters move Nora's mouth. */
class NoraVoiceTest {

    /** Each frame's letters with the shape of her mouth. */
    private fun said(text: String): List<Pair<String, NoraMouth>> {
        val frames = spokenFrames(text)
        val starts = listOf(0) + frames.map { it.end }
        return frames.mapIndexed { index, frame -> text.substring(starts[index], frame.end) to frame.mouth }
    }

    /** The letters after which she pauses, and for how long; the last frame only waits for its full length. */
    private fun pauses(text: String): List<Pair<Int, Long>> =
        spokenFrames(text).dropLast(1).filter { it.pauseMs > 0 }.map { it.end to it.pauseMs }

    @Test
    fun `a Russian sentence`() = assertEquals(
        listOf(
            "Привет" to SMALL, "," to SHUT, " я Нор" to ROUND, "а." to SHUT,
            " Покаж" to WIDE, "у," to SHUT, " где ч" to SMALL, "то." to SHUT,
        ),
        said("Привет, я Нора. Покажу, где что."),
    )

    @Test
    fun `an English sentence`() = assertEquals(
        listOf("Tap Ex" to SMALL, "pense," to SHUT, " then " to SMALL, "type 3" to SHUT, ".50." to SHUT),
        said("Tap Expense, then type 3.50."),
    )

    @Test
    fun `the last vowel of a frame gives the shape`() {
        val words = mapOf(
            WIDE to listOf("карта ", "СЕМЬЯ ", " поэт ", "dollar"),
            ROUND to listOf("вагон ", "ЗАЁМ 5", "минуту", "салют ", "photo ", "REFUND"),
            SMALL to listOf("монете", "рубли ", "ПЛАНЫ ", "записі", "твої  ", "борг є", "limits", "agreed", "money "),
            SHUT to listOf("42 000", "3,50 $", "вздрг "),
        )
        words.forEach { (shape, frames) -> frames.forEach { assertEquals(it, it to shape, said("$it.").first()) } }
    }

    @Test
    fun `the same shape twice is varied`() {
        assertEquals(listOf(WIDE, SMALL, WIDE, SHUT), spokenFrames("банана".repeat(3) + ".").map { it.mouth })
        assertEquals(listOf(ROUND, SMALL, ROUND, SHUT), spokenFrames("колобо".repeat(3) + ".").map { it.mouth })
        assertEquals(listOf(SMALL, SHUT, SMALL, SHUT), spokenFrames("вечере".repeat(3) + ".").map { it.mouth })
        assertEquals(listOf(SHUT, SMALL, SHUT, SHUT), spokenFrames("123456".repeat(3) + ".").map { it.mouth })
    }

    @Test
    fun `she pauses at the end of a sentence and, shorter, at a comma, a colon or a dash`() {
        assertEquals(listOf(3 to 140L), pauses("Да. Нет."))
        assertEquals(listOf(3 to 140L, 7 to 140L, 13 to 140L), pauses("Да! Ну? Ну... Да"))
        assertEquals(listOf(5 to 140L), pauses("«Да.» Нет"))
        assertEquals(listOf(3 to 60L, 7 to 60L, 12 to 60L), pauses("Да, ну: да — нет"))
    }

    @Test
    fun `no pause inside a number, a word or after the last letter`() =
        listOf("3,50", "1.5", "Mr.Ng", "12:30", "…ну да", "Да.", "по-русски").forEach { assertEquals(it, emptyList<Any>(), pauses(it)) }

    @Test
    fun `nothing to say, nothing to show`() = assertEquals(emptyList<SpokenFrame>(), spokenFrames(""))

    /** Everything she says in the app, in every language. */
    @Test
    fun `her mouth neither flickers nor freezes and ends shut`() {
        val texts = listOf("values", "values-ru", "values-uk").flatMap { folder -> listOf("strings_guide", "strings_nora").flatMap { texts("$folder/$it.xml") } }
        assertTrue("no texts found", texts.size > 100)
        texts.forEach { text ->
            val frames = spokenFrames(text)
            val lengths = frames.mapIndexed { index, frame -> (frame.end - (frames.getOrNull(index - 1)?.end ?: 0)) * LETTER_MS + frame.pauseMs }
            assertTrue("$text $lengths", lengths.all { it >= SHORTEST_FRAME_MS })
            // Only a pause may find her mouth shut already.
            frames.dropLast(1).zipWithNext().filter { (_, next) -> next.pauseMs == 0L }
                .forEach { (before, next) -> assertNotEquals("$text $frames", before.mouth, next.mouth) }
            assertEquals(text, text.length, frames.last().end)
            assertEquals(text, SHUT, frames.last().mouth)
        }
    }

    private fun texts(path: String): List<String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$path"))
        return listOf("string", "item").flatMap { tag ->
            document.getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it).textContent } }
        }
    }

    private companion object {
        const val SHORTEST_FRAME_MS = 70L
    }
}
