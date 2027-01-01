package com.yehor.finora.data.update

import com.yehor.finora.domain.model.StyleId
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectLinksTest {

    @Test
    fun `release page uses the v tag`() {
        assertEquals("https://github.com/yehorkarabanov/Finora/releases/tag/v1.4.0", ProjectLinks.releasePage("1.4.0"))
    }

    @Test
    fun `bug report prefills the form fields by id, percent-encoded`() {
        val url = ProjectLinks.bugReport("1.3.0", "Android 16 (API 36)", "Google Pixel 8", StyleId.NOTHING)
        assertEquals(
            "https://github.com/yehorkarabanov/Finora/issues/new?template=bug_report.yml&app-version=1.3.0" +
                "&android-version=Android%2016%20%28API%2036%29&device=Google%20Pixel%208&style=Nothing",
            url,
        )
    }

    /** GitHub fills in a dropdown only with the exact words of one of its options. */
    @Test
    fun `the forms have every style as an option`() {
        listOf("bug_report.yml", "suggestion.yml").forEach { form ->
            val text = listOf("../.github", ".github").map { File(it, "ISSUE_TEMPLATE/$form") }.first { it.exists() }.readText()
            StyleId.entries.forEach { style ->
                val option = ProjectLinks.suggestion(style).substringAfter("style=")
                assertTrue("$form: $option", Regex("(?m)^ +- $option$").containsMatchIn(text.replace("\r", "")))
            }
        }
    }

    @Test
    fun `suggestion and chooser`() {
        assertEquals("https://github.com/yehorkarabanov/Finora/issues/new?template=suggestion.yml&style=Finora", ProjectLinks.suggestion(StyleId.FINORA))
        assertEquals("https://github.com/yehorkarabanov/Finora/issues/new/choose", ProjectLinks.chooseIssue())
    }
}
