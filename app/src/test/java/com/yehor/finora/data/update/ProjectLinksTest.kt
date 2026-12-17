package com.yehor.finora.data.update

import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectLinksTest {

    @Test
    fun `release page uses the v tag`() {
        assertEquals("https://github.com/yehorkarabanov/Finora/releases/tag/v1.4.0", ProjectLinks.releasePage("1.4.0"))
    }

    @Test
    fun `bug report prefills the form fields by id, percent-encoded`() {
        val url = ProjectLinks.bugReport("1.3.0", "Android 16 (API 36)", "Google Pixel 8")
        assertEquals(
            "https://github.com/yehorkarabanov/Finora/issues/new?template=bug_report.yml&app-version=1.3.0" +
                "&android-version=Android%2016%20%28API%2036%29&device=Google%20Pixel%208",
            url,
        )
    }

    @Test
    fun `suggestion and chooser`() {
        assertEquals("https://github.com/yehorkarabanov/Finora/issues/new?template=suggestion.yml", ProjectLinks.suggestion())
        assertEquals("https://github.com/yehorkarabanov/Finora/issues/new/choose", ProjectLinks.chooseIssue())
    }
}
