package com.yehor.finora.designsystem.component.guide

import com.yehor.finora.R
import com.yehor.finora.domain.guide.NoraPersonality
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class NoraDrawingsTest {

    private val names = R.drawable::class.java.fields.associate { it.getInt(null) to it.name }

    /** Every drawing by the name of its picture. */
    private val drawings: Map<String, NoraDrawing> = NoraPersonality.entries
        .flatMap { personality -> NoraPose.entries.map { noraDrawing(personality, it) } }
        .associateBy { names.getValue(it.image) }

    private val avatars = NoraPersonality.entries.associateWith { names.getValue(noraAvatar(it)) }

    private fun nameOf(personality: NoraPersonality, pose: NoraPose) = "nora_${personality.name}_${pose.name}".lowercase()

    @Test
    fun `every personality greets, shows and is pleased in drawings of her own`() = NoraPersonality.entries.forEach { personality ->
        listOf(NoraPose.HELLO, NoraPose.SHOW, NoraPose.DONE).forEach {
            assertEquals(nameOf(personality, it), names[noraDrawing(personality, it).image])
        }
    }

    @Test
    fun `the classic Nora has a drawing for every pose, the others borrow the closest of their own`() =
        NoraPersonality.entries.forEach { personality ->
            NoraPose.entries.forEach { pose ->
                val own = if (personality == NoraPersonality.CLASSIC) pose else pose.standIn
                assertEquals(nameOf(personality, own), names[noraDrawing(personality, pose).image])
            }
        }

    @Test
    fun `every personality has a face of her own in the avatar`() = avatars.forEach { (personality, avatar) ->
        assertEquals(if (personality == NoraPersonality.CLASSIC) "nora_avatar" else "nora_${personality.name.lowercase()}_avatar", avatar)
    }

    /** Only where something covers her mouth or her eyes are closed in the drawing itself. */
    @Test
    fun `her mouth and her eyes move in every drawing that allows it`() {
        assertEquals(setOf("nora_shy_done", "nora_playful_done", "nora_classic_secret"), drawings.filterValues { it.mouth == null }.keys)
        assertEquals(setOf("nora_classic_done", "nora_deredere_done", "nora_tsundere_show"), drawings.filterValues { it.eyes == null }.keys)
    }

    @Test
    fun `a drawing has its own patches`() = drawings.forEach { (name, drawing) ->
        drawing.mouth?.let { assertEquals("${name}_mouth", names[it]) }
        drawing.eyes?.let { assertEquals("${name}_eyes", names[it]) }
    }

    @Test
    fun `no picture of her lies unused`() {
        val used = drawings.values.flatMap { listOfNotNull(it.image, it.mouth, it.eyes) }.map { names[it] } + avatars.values
        assertEquals(used.toSet(), pictures.keys)
    }

    /** All drawings share one frame, or her head would jump from pose to pose, and every patch has one place in it. */
    @Test
    fun `drawings and patches have their size`() = (pictures - avatars.values.toSet()).forEach { (name, file) ->
        val expected = when (name.substringAfterLast('_')) {
            "mouth" -> 736 to 136
            "eyes" -> 264 to 116
            else -> 1141 to 910
        }
        assertEquals(name, expected, webpSize(file.readBytes()))
    }

    private val pictures: Map<String, File>
        get() = File("src/main/res/drawable-nodpi").listFiles { file -> file.name.startsWith("nora_") }!!.associateBy { it.nameWithoutExtension }

    /** Width and height from the header of a WebP file with transparency: extended (VP8X) or lossless (VP8L). */
    private fun webpSize(file: ByteArray): Pair<Int, Int> {
        fun number(at: Int, bytes: Int) = (0 until bytes).sumOf { (file[at + it].toInt() and 0xFF) shl (8 * it) }
        return when (val format = file.decodeToString(12, 16)) {
            "VP8X" -> number(24, 3) + 1 to number(27, 3) + 1
            "VP8L" -> number(21, 4).let { (it and 0x3FFF) + 1 to (it shr 14 and 0x3FFF) + 1 }
            else -> error("A picture without transparency: $format")
        }
    }
}
