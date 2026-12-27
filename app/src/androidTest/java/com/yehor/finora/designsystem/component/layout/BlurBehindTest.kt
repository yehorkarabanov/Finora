package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.CardLook
import com.yehor.finora.designsystem.theme.FinoraStyle
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.designsystem.theme.StyleId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What passes behind a bar is seen through it, but never sharp enough to be read over the bar's own text. */
class BlurBehindTest {

    @get:Rule
    val rule = createComposeRule()

    private val list = LazyListState()
    private lateinit var scope: CoroutineScope
    private lateinit var sources: BlurSources

    @Test
    fun aRowBehindABarIsBlurred() {
        show(FinoraStyle.of(StyleId.NOTHING, dark = true))
        scrollBy(ROW * 1.5f)
        assertSmoked(bar())
    }

    @Test
    fun withoutBlurABarHidesTheRow() {
        val style = FinoraStyle.of(StyleId.NOTHING, dark = true)
        show(style.copy(card = (style.card as CardLook.Glass).copy(barBlur = null)))
        scrollBy(ROW * 1.5f)
        assertSmoked(bar())
    }

    @Test
    fun theBarFollowsWhatIsBehindIt() {
        show(FinoraStyle.of(StyleId.NOTHING, dark = true))
        scrollBy(ROW * 1.5f)
        val stripes = bar().luminances()
        scrollBy(ROW * 2f)
        assertNotEquals(stripes, bar().luminances())
    }

    @Test
    fun aRowThatLeftTheListIsForgotten() {
        show(FinoraStyle.of(StyleId.NOTHING, dark = true))
        scrollBy(ROW * 1.5f)
        repeat(5) { scrollBy(ROW * 8f) }
        repeat(5) { scrollBy(-ROW * 8f) }
        val (kept, seen) = rule.runOnIdle { sources.pieces.toList() to list.layoutInfo.visibleItemsInfo.size - 1 }
        // The list keeps some rows ready on both sides of the screen, but not the 40 that went by.
        assertTrue("${kept.size} pieces for $seen rows", kept.size in seen..seen * 2)
        assertEquals("each of them once", kept.size, kept.toSet().size)
    }

    /** As in the guide: a page is behind the app's bar and has a drawn phone with a bar of its own. Drawing itself would never end. */
    @Test
    fun aBarOnAPageThatIsBehindBarsDoesNotDrawThatPage() {
        var shift by mutableIntStateOf(0)
        rule.setContent {
            PreviewTheme(dark = true, style = StyleId.NOTHING) {
                BlurScope {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().blurSource().background(Color.White)) {
                            Box(Modifier.offset { IntOffset(0, shift) }.testTag(BAR).fillMaxWidth().height(ROW.dp).barSurface())
                        }
                        Box(Modifier.testTag("app bar").align(Alignment.BottomCenter).fillMaxWidth().height(ROW.dp).barSurface())
                    }
                }
            }
        }
        bar()
        // Drawn again by itself, while the page around it is not.
        rule.runOnIdle { shift = 10 }
        bar()
        assertTrue("the app's own bar sees the page", rule.onNodeWithTag("app bar").captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }.luminance() > 0f)
    }

    /** Neither the black nor the white of the row, and no edge between them. */
    private fun assertSmoked(pixels: PixelMap) {
        val seen = pixels.luminances()
        assertTrue("brightest ${seen.max()}", seen.max() < 0.25f)
        val step = seen.zipWithNext { a, b -> kotlin.math.abs(a - b) }.max()
        assertTrue("edge $step", step < 0.03f)
    }

    /** Along the middle of the bar, away from its round ends. */
    private fun PixelMap.luminances(): List<Float> = (height until width - height).map { this[it, height / 2].luminance() }

    private fun bar(): PixelMap = rule.onNodeWithTag(BAR).captureToImage().toPixelMap()

    private fun scrollBy(dp: Float) {
        rule.runOnIdle { scope.launch { list.scrollBy(dp * rule.density.density) } }
        rule.waitForIdle()
    }

    @OptIn(ExperimentalFoundationApi::class)
    private fun show(style: FinoraStyle) = rule.setContent {
        scope = rememberCoroutineScope()
        PreviewTheme(dark = true, style = StyleId.NOTHING) {
            CompositionLocalProvider(LocalFinoraStyle provides style) {
                Page(Modifier.fillMaxSize()) {
                    BlurScope {
                        sources = LocalBlurSources.current!!
                        LazyColumn(Modifier.fillMaxSize(), state = list) {
                            stickyHeader { Box(Modifier.testTag(BAR).fillMaxWidth().height(ROW.dp).barSurface()) }
                            items(60) { index ->
                                Row(Modifier.fillMaxWidth().height(ROW.dp).blurSource()) {
                                    // The first rows are striped, the later ones plain, so the bar has something to follow.
                                    repeat(if (index < 3) 8 else 1) {
                                        Box(Modifier.weight(1f).fillMaxHeight().background(if (it % 2 == 0) Color.White else Color.Black))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val BAR = "bar"
        const val ROW = 40f
    }
}
