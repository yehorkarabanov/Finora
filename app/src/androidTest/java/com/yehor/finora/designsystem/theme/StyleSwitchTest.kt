package com.yehor.finora.designsystem.theme

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.guide.SpeechBubble
import com.yehor.finora.designsystem.component.list.GroupedCardShape
import com.yehor.finora.designsystem.component.list.sliceShape
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.icon.IconCatalog
import com.yehor.finora.designsystem.icon.MaterialSymbols
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

/** The names screens use follow the theme, also when it changes while the app is open. */
class StyleSwitchTest {

    @get:Rule
    val rule = createComposeRule()

    private val light = FinoraStyle.of(StyleId.FINORA, dark = false)
    private val dark = FinoraStyle.of(StyleId.FINORA, dark = true)

    private val other = dark.copy(
        shapes = dark.shapes.copy(xl = 10.dp, pill = RoundedCornerShape(6.dp)),
        type = dark.type.copy(amount = TextStyle(fontSize = 30.sp)),
        card = CardLook.Outlined(BorderStroke(3.dp, Color.Red)),
    )

    private var style by mutableStateOf(light)

    private fun switchTo(next: FinoraStyle) {
        rule.runOnIdle { style = next }
        rule.waitForIdle()
    }

    /** A test or a lone popup without the theme still draws. */
    @Test
    fun withoutAThemeTheLightFinoraLookIsUsed() {
        var finance: FinanceColors? = null
        var onAccent = Color.Unspecified
        var used: FinoraStyle? = null
        rule.setContent {
            finance = MaterialTheme.finance
            onAccent = MaterialTheme.onAccent
            used = LocalFinoraStyle.current
        }
        rule.runOnIdle {
            assertEquals(light.finance, finance)
            assertEquals(light.palette.onAccent, onAccent)
            assertSame(light, used)
        }
    }

    @Test
    fun everyNameFollowsTheStyle() {
        var names = emptyMap<String, Any>()
        rule.setContent {
            ProvideStyle(style) {
                names = mapOf(
                    "FinoraRadius.xl" to FinoraRadius.xl,
                    "FinoraShape.xl" to FinoraShape.xl,
                    "GroupedCardShape" to GroupedCardShape,
                    "sliceShape" to sliceShape(0, 1),
                    "PillShape" to PillShape,
                    "AmountStyle" to AmountStyle.fontSize,
                    "hairline" to hairline(),
                    "shapes.large" to MaterialTheme.shapes.large,
                )
            }
        }
        fun expected(corner: Dp, pill: RoundedCornerShape, amount: Int, line: BorderStroke) = mapOf(
            "FinoraRadius.xl" to corner,
            "FinoraShape.xl" to RoundedCornerShape(corner),
            "GroupedCardShape" to RoundedCornerShape(corner),
            "sliceShape" to RoundedCornerShape(corner),
            "PillShape" to pill,
            "AmountStyle" to amount.sp,
            "hairline" to line,
            "shapes.large" to RoundedCornerShape(corner),
        )
        rule.runOnIdle {
            assertEquals(expected(24.dp, RoundedCornerShape(50), 16, BorderStroke(1.dp, Color.Black.copy(alpha = 0.06f))), names)
        }
        switchTo(other)
        rule.runOnIdle { assertEquals(expected(10.dp, RoundedCornerShape(6.dp), 30, BorderStroke(3.dp, Color.Red)), names) }
    }

    @Test
    fun lightAndDarkSwitchWhileOpen() {
        var line: BorderStroke? = null
        rule.setContent { ProvideStyle(style) { line = hairline() } }
        rule.runOnIdle { assertEquals(BorderStroke(1.dp, Color.Black.copy(alpha = 0.06f)), line) }
        switchTo(dark)
        rule.runOnIdle { assertEquals(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), line) }
    }

    @Test
    fun aChangeOfTheLookKeepsWhatWasTyped() {
        rule.setContent { ProvideStyle(style) { HalfFilledForm() } }
        fillIn()
        switchTo(other)
        assertStillFilledIn()
    }

    /** Light or dark chosen in Settings. */
    @Test
    fun aThemeSwitchKeepsWhatWasTyped() {
        var mode by mutableStateOf(ThemeMode.LIGHT)
        rule.setContent { FinoraTheme(StyleId.FINORA, mode) { HalfFilledForm() } }
        fillIn()
        rule.runOnIdle { mode = ThemeMode.DARK }
        assertStillFilledIn()
    }

    @Composable
    private fun HalfFilledForm() {
        Column {
            var text by rememberSaveable { mutableStateOf("") }
            BasicTextField(text, { text = it }, Modifier.testTag("field"))
            LazyColumn(Modifier.height(100.dp).testTag("list"), rememberLazyListState()) {
                items(100) { Text("row $it", style = AmountStyle) }
            }
        }
    }

    private fun fillIn() {
        rule.onNodeWithTag("field").performTextInput("Lunch")
        rule.onNodeWithTag("list").performScrollToIndex(50)
    }

    private fun assertStillFilledIn() {
        rule.onNodeWithTag("field").assertTextEquals("Lunch")
        rule.onNodeWithText("row 50").assertIsDisplayed()
    }

    /** Only the corner changes, so a corner the bubble remembers from before would give the same picture. */
    @Test
    fun theBubbleFollowsTheStyle() {
        var tail by mutableStateOf<Dp?>(null)
        rule.setContent {
            ProvideStyle(style) {
                SpeechBubble(Modifier.testTag("bubble"), tailAt = tail, color = Color.Gray) { Box(Modifier.size(120.dp, 60.dp)) }
            }
        }
        listOf(null, 48.dp).forEach { at ->
            rule.runOnIdle { tail = at }
            switchTo(light)
            val before = picture("bubble")
            switchTo(light.copy(shapes = light.shapes.copy(xl = 10.dp)))
            assertFalse("tail at $at", before.sameAs(picture("bubble")))
        }
    }

    @Test
    fun theGlowFollowsThePalette() {
        rule.setContent {
            ProvideStyle(style) {
                Box(Modifier.testTag("around").padding(24.dp)) { PrimaryButton("Save", {}, fillWidth = false) }
            }
        }
        val pictures = listOf(Color.Red, Color.Transparent).map { glow ->
            switchTo(light.copy(palette = light.palette.copy(glow = glow)))
            picture("around")
        }
        assertFalse(pictures[0].sameAs(pictures[1]))
    }

    @Test
    fun iconsFollowTheStyle() {
        var drawn = emptyList<ImageVector>()
        rule.setContent { ProvideStyle(style) { drawn = listOf(AppIcons.Back, IconCatalog.get("coffee"), IconCatalog.get(null)) } }
        val icons = listOf(MaterialSymbols.ArrowBack, MaterialSymbols.LocalCafe, IconCatalog.symbol(null))
        rule.runOnIdle { assertEquals(icons.map { it.vector }, drawn) }
        switchTo(light.copy(icons = { MaterialSymbols.Add.vector }))
        rule.runOnIdle { assertEquals(List(3) { MaterialSymbols.Add.vector }, drawn) }
    }

    private fun picture(tag: String): Bitmap = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
}
