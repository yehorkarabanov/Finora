package com.yehor.finora.designsystem.component.guide

import com.yehor.finora.R
import com.yehor.finora.domain.guide.NoraPersonality
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoraDrawingsTest {

    @Test
    fun `every personality has a drawing for every pose, her own or a stand-in`() =
        NoraPersonality.entries.forEach { personality -> NoraPose.entries.forEach { noraDrawing(personality, it) } }

    @Test
    fun `the classic Nora has each pose of her own`() {
        val images = NoraPose.entries.map { noraDrawing(NoraPersonality.CLASSIC, it).image }
        assertEquals(images.size, images.toSet().size)
    }

    @Test
    fun `a personality with drawings never falls back to the classic face`() {
        val classic = NoraPose.entries.map { noraDrawing(NoraPersonality.CLASSIC, it).image }
        (DrawnPersonalities - NoraPersonality.CLASSIC).forEach { personality ->
            NoraPose.entries.forEach { assertTrue("$personality $it", noraDrawing(personality, it).image !in classic) }
            assertNotEquals(R.drawable.nora_avatar, noraAvatar(personality))
        }
    }

    @Test
    fun `one without drawings looks like the classic Nora`() {
        val waiting = NoraPersonality.entries - DrawnPersonalities
        waiting.forEach { assertEquals(noraDrawing(NoraPersonality.CLASSIC, NoraPose.SHOW), noraDrawing(it, NoraPose.SHOW)) }
    }

    /** All drawings share one frame, or her head would jump from pose to pose. The size is in the WebP header (VP8X). */
    @Test
    fun `all drawings have the same size`() {
        val files = File("src/main/res/drawable-nodpi").listFiles { f -> Regex("nora_(classic|tsundere|shy|deredere|playful)_(?!avatar).*").matches(f.name) }!!
        assertTrue(files.isNotEmpty())
        val sizes = files.associate { it.name to it.readBytes().copyOfRange(24, 30).toList() }
        assertEquals("$sizes", 1, sizes.values.toSet().size)
    }
}
