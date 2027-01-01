package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.Page
import com.yehor.finora.designsystem.component.sheet.FinoraSheetBody
import com.yehor.finora.designsystem.component.sheet.SheetSurface
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.PreviewTheme
import com.yehor.finora.domain.model.StyleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/** What a card is drawn on: the folds of the page show through it, also on a sheet, which is made of them too; a sheet of the first look is one colour. */
class CardSurfaceTest {

    @get:Rule
    val rule = createComposeRule()

    /** Where the card is, in dp from the top of the window. */
    private var top by mutableIntStateOf(0)
    private var compositions = 0

    @Test
    fun theFoldsShowThroughACard() {
        show(StyleId.NOTHING) { Page(Modifier.fillMaxSize()) { Card() } }
        assertNotEquals(colorAt(0), colorAt(300))
    }

    /** It is looked at through the card, so it stays where it is while the card goes by. */
    @Test
    fun aMovedCardIsDrawnAgainWithoutBeingComposed() {
        show(StyleId.NOTHING) { Page(Modifier.fillMaxSize()) { Card() } }
        val first = colorAt(0)
        val composed = compositions
        val there = colorAt(300)
        assertEquals(composed, compositions)
        assertNotEquals(first, there)
        assertEquals(first, colorAt(0))
    }

    /** A page that slides in is moved by its layer, which tells nobody where it came to rest. */
    @Test
    fun aCardMovedByItsLayerIsDrawnWhereItIs() {
        show(StyleId.NOTHING) {
            Page(Modifier.fillMaxSize()) {
                Box(Modifier.graphicsLayer { translationY = top * density }) { GroupedCard(Modifier.testTag(CARD).size(200.dp, 60.dp)) {} }
            }
        }
        val first = colorAt(0)
        assertNotEquals(first, colorAt(300))
        assertEquals(first, colorAt(0))
    }

    @Test
    fun theFoldsShowThroughACardOnASheet() {
        show(StyleId.NOTHING) { SheetSurface { Box(Modifier.fillMaxSize()) { FinoraSheetBody { Card() } } } }
        assertNotEquals(colorAt(0), colorAt(300))
    }

    @Test
    fun aCardOnASheetOfTheFirstLookHasOneColour() {
        show(StyleId.FINORA) { SheetSurface { Box(Modifier.fillMaxSize()) { FinoraSheetBody { Card() } } } }
        assertEquals(colorAt(0), colorAt(300))
    }

    @Test
    fun aCardOfTheFirstLookHasOneColour() {
        show(StyleId.FINORA) { Page(Modifier.fillMaxSize()) { Card() } }
        assertEquals(colorAt(0), colorAt(300))
    }

    @Test
    fun aSelectedCardOfTheFirstLookHasItsRing() = assertRing(StyleId.FINORA)

    @Test
    fun aSelectedGlassCardHasItsRing() = assertRing(StyleId.NOTHING)

    /** What is chosen there is soft grey, without a border. */
    @Test
    fun aChosenGlassTileHasNoRing() {
        show(StyleId.NOTHING) {
            Page(Modifier.fillMaxSize()) { ActionTile(AppIcons.Account, "", onClick = {}, Modifier.testTag(CARD).width(100.dp), selected = true) }
        }
        val pixels = rule.onNodeWithTag(CARD).captureToImage().toPixelMap()
        val (edge, inside) = pixels[pixels.width / 2, 0].luminance() to pixels[pixels.width / 2, 6].luminance()
        assertEquals(inside, edge, 0.05f)
    }

    private fun assertRing(style: StyleId) {
        show(style) {
            Page(Modifier.fillMaxSize()) {
                Box(Modifier.testTag(CARD).size(200.dp, 60.dp).cardSurface(RoundedCornerShape(20.dp), ring = BorderStroke(4.dp, Color.Red)))
            }
        }
        val pixels = rule.onNodeWithTag(CARD).captureToImage().toPixelMap()
        assertEquals(Color.Red, pixels[pixels.width / 2, 2])
        assertNotEquals(Color.Red, pixels[pixels.width / 2, pixels.height / 2])
    }

    @Composable
    private fun Card() {
        compositions++
        GroupedCard(Modifier.offset { IntOffset(0, top.dp.roundToPx()) }.testTag(CARD).size(200.dp, 60.dp)) { Box(Modifier.height(60.dp)) }
    }

    private fun show(style: StyleId, content: @Composable () -> Unit) {
        rule.setContent { PreviewTheme(dark = true, style = style, content = content) }
    }

    /** The colour of the middle of the card, once it is at [top]. */
    private fun colorAt(top: Int): Color {
        this.top = top
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag(CARD).captureToImage().toPixelMap()
        return pixels[pixels.width / 2, pixels.height / 2]
    }

    private companion object {
        const val CARD = "card"
    }
}
