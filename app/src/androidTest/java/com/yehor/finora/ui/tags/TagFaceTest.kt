package com.yehor.finora.ui.tags

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.R
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.ui.common.ColorPalette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TagFaceTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var name by mutableStateOf("")
    private var color by mutableStateOf<Long?>(ColorPalette.colors[2])
    private var typing by mutableStateOf(false)
    private var saves = 0

    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)

    private fun show() = rule.setContent {
        PreviewTheme(dark = true, style = StyleId.NOTHING) {
            Column { TagFace(TagDialogState(), name, color, { name = it }, { color = it }, { saves++ }, typing = typing) }
        }
    }

    @Test
    fun theColourCanBeTakenAwayInBothPalettes() {
        show()
        rule.onNodeWithContentDescription(text(R.string.picker_color_item, 3)).assertIsSelected()
        rule.onNodeWithText(text(R.string.tag_form_no_color)).performClick()
        rule.runOnIdle { assertEquals(null, color); color = ColorPalette.colors[1]; typing = true }
        rule.onNodeWithContentDescription(text(R.string.picker_color_item, 2)).assertIsSelected()
        rule.onNodeWithContentDescription(text(R.string.tag_form_no_color)).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(null, color) }
    }

    @Test
    fun aTagNeedsAName() {
        show()
        rule.onNodeWithText(text(R.string.tag_face_create)).assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("trip")
        rule.onNode(hasSetTextAction()).performImeAction()
        rule.runOnIdle { assertEquals("trip" to 1, name to saves) }
    }
}
