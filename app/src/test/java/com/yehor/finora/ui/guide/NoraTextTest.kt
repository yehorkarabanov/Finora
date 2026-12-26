package com.yehor.finora.ui.guide

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which words of Nora's stay together at the end of a line. `_` stands for the space that doesn't break it. */
class NoraTextTest {

    private fun assertKept(expected: String, longest: Int = 24) {
        val text = expected.replace('_', ' ')
        assertEquals(expected, withShortWordsKept(text, longest).replace('\u00A0', '_'))
    }

    @Test
    fun `a short word goes with the next one`() {
        assertKept("Деньги лежат в_кошельке, а_не_на_карте.")
        assertKept("Press a_card to_see it.")
        assertKept("Осталось 25_дней.")
    }

    @Test
    fun `the first word of a sentence is not left behind`() {
        assertKept("Готово. А_дальше подскажу. Вот_тут всё видно.")
        assertKept("«Все_счета» открываются сразу. Here_you see all.")
        assertKept("Первая строка\nТам_видно вторую.")
    }

    @Test
    fun `longer words and words with a mark break as usual`() {
        assertKept("Сначала счета, потом траты.")
        assertKept("Да, можно. Ну… ладно.")
    }

    @Test
    fun `a dash and a particle stay with the word before them`() {
        assertKept("Счёт_— это место для денег.")
        assertKept("Если_бы не_это, всё_же было_бы.")
    }

    @Test
    fun `what is too long for a line can be broken`() {
        assertKept("А предупреждение видно.", longest = 14)
        assertKept("И_не_в_то самое.", longest = 9)
    }

    @Test
    fun `the length stays the same`() {
        val text = "А  вот и\n\nвсё — конец "
        assertEquals(text.length, withShortWordsKept(text, 24).length)
    }
}
