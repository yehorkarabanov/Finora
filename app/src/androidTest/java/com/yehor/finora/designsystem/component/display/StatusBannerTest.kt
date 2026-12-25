package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.theme.PreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatusBannerTest {

    @get:Rule
    val rule = createComposeRule()

    private fun show(width: Int, text: String, onClick: () -> Unit = {}) = rule.setContent {
        PreviewTheme(false) {
            Box(Modifier.width(width.dp)) {
                StatusBanner(text, Modifier.testTag("banner"), action = { BannerLinks { TextAction("Unarchive", onClick) } })
            }
        }
    }

    @Test
    fun actionSitsBesideShortTextAndFires() {
        var clicks = 0
        show(360, "Archived", onClick = { clicks++ })
        val text = rule.onNodeWithText("Archived").getUnclippedBoundsInRoot()
        val action = rule.onNodeWithText("Unarchive").getUnclippedBoundsInRoot()
        assertTrue("action to the right of the text", action.left >= text.right)
        val link = rule.onNodeWithText("Unarchive", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val banner = rule.onNodeWithTag("banner").getUnclippedBoundsInRoot()
        assertEquals("as far from the end as the text from the start", (text.left - banner.left).value, (banner.right - link.right).value, 1f)
        rule.onNodeWithText("Unarchive").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun actionWrapsBelowLongText() {
        show(
            240,
            "This account is archived. Restore it to add new transactions and edit existing ones.",
        )
        val text = rule.onNodeWithText("This account is archived.", substring = true).getUnclippedBoundsInRoot()
        val link = rule.onNodeWithText("Unarchive", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val banner = rule.onNodeWithTag("banner").getUnclippedBoundsInRoot()
        assertTrue("action below the text", link.top >= text.bottom)
        assertEquals("starts where the text does", text.left.value, link.left.value, 1f)
        assertEquals("as far from the bottom as the text from the top", (text.top - banner.top).value, (banner.bottom - link.bottom).value, 1f)
    }
}
