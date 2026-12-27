package com.yehor.finora.ui.guide

import android.content.res.Configuration
import android.util.Log
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Everything Nora says, in every language and on narrow and wide phones: no line ends with a word that belongs to the next. */
class GuideLineBreaksTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** The names of buttons in the texts are replaced by one of a usual length. */
    private fun words(language: String): List<String> {
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
        fun ids(group: Class<*>) = group.fields.filter { it.name.startsWith("guide_") || it.name.startsWith("nora_") }.map { it.getInt(null) }
        return (ids(R.string::class.java).map(localized::getString) + ids(R.array::class.java).flatMap { localized.resources.getStringArray(it).toList() })
            .map { it.replace(Regex("""%\d?\$?[sd]"""), if (language == "en") "Accounts" else "Главная") }
    }

    private class Hanging(val line: String, val next: String) {
        override fun toString() = "$line | $next"
    }

    private fun TextMeasurer.hanging(text: String, style: TextStyle, width: Int): List<Hanging> {
        val layout = measure(text, style, constraints = Constraints(maxWidth = width))
        return (0 until layout.lineCount - 1).mapNotNull { i ->
            val line = text.substring(layout.getLineStart(i), layout.getLineEnd(i))
            val next = text.substring(layout.getLineEnd(i))
            val last = line.trimEnd().substringAfterLast(' ').substringAfterLast('\u00A0').trimStart('«', '“', '(')
            // A particle belongs to the word before it, so a line may end with one.
            val left = !line.endsWith('\n') && last.length in 1..2 && last.all(Char::isLetter) && last.lowercase() !in setOf("бы", "би", "б", "же", "ж", "ли")
            Hanging(line.trim(), next.trim().substringBefore(' ')).takeIf { left || next.startsWith("— ") }
        }
    }

    @Test
    fun noShortWordIsLeftAtTheEndOfALine() {
        lateinit var measurer: TextMeasurer
        lateinit var plain: TextStyle
        rule.setContent {
            PreviewTheme(dark = false) {
                measurer = rememberTextMeasurer()
                plain = MaterialTheme.typography.bodyMedium
            }
        }
        rule.waitForIdle()
        val density = Density(context)
        for (language in listOf("ru", "uk", "en")) {
            val words = words(language)
            assertTrue("nothing found for $language", words.size > 200)
            // Inside the bubble of a phone 320, 360 and 411 dp wide, and beside her face on a card.
            for (width in listOf(196, 248, 288, 339)) {
                val px = (width * density.density).toInt()
                val before = words.sumOf { measurer.hanging(it, plain, px).size }
                val after = words.flatMap { measurer.hanging(withShortWordsKept(it, 24), plain.forWords(), px) }
                Log.i("GuideLineBreaks", "$language $width: $before before, ${after.size} now")
                assertEquals("$language, $width dp", emptyList<String>(), after.map { it.toString() })
            }
        }
    }
}
