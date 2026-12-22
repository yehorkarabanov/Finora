package com.yehor.finora.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class UiScaleMatchersTest {

    @Test
    fun `raw sizes`() {
        assertEquals(listOf("1: Modifier.size(36.dp)"), rawSizes("Modifier.size(36.dp)"))
        assertEquals(1, rawSizes("fontSize = 14.sp").size)
        assertEquals(1, rawSizes("x(1.5.dp)").size)
        assertEquals(emptyList<String>(), rawSizes("padding(0.dp)"))
        assertEquals(emptyList<String>(), rawSizes("size(FinoraSize.badge)"))
        assertEquals(emptyList<String>(), rawSizes("// was 36.dp\n * a 36.dp circle"))
    }

    @Test
    fun `a commented top-level constant is allowed`() {
        assertEquals(emptyList<String>(), rawSizes("/** Fits six rows. */\nprivate val MapHeight = 184.dp"))
        assertEquals(emptyList<String>(), rawSizes("// Fits six rows.\ninternal val MapHeight: Dp = 184.dp"))
        assertEquals("no comment", 1, rawSizes("\nprivate val MapHeight = 184.dp").size)
        assertEquals("not top-level", 1, rawSizes("// Fits six rows.\n    val mapHeight = 184.dp").size)
    }

    @Test
    fun `text overrides`() {
        listOf(
            "letterSpacing = 1.sp",
            "style.copy(fontSize = x)",
            "fontFamily = SpaceGrotesk",
            "fontFeatureSettings = \"tnum\"",
            "fontWeight = FontWeight.Bold",
            "FontWeight.Medium",
        ).forEach { assertEquals(it, 1, textOverrides(it).size) }
        assertEquals(emptyList<String>(), textOverrides("fontWeight = FontWeight.SemiBold"))
    }

    @Test
    fun `raw alphas`() {
        listOf("c.copy(alpha = 0.38f)", "Modifier.alpha(0.5f)", "alpha(if (on) 1f else .4f)")
            .forEach { assertEquals(it, 1, rawAlphas(it).size) }
        assertEquals(emptyList<String>(), rawAlphas("Modifier.alpha(if (on) 1f else 0f)"))
        assertEquals(emptyList<String>(), rawAlphas("alpha(FinoraAlpha.DISABLED)"))
        assertEquals("a number after the call", emptyList<String>(), rawAlphas("alpha(x).weight(0.5f)"))
    }

    @Test
    fun `raw radii`() = assertEquals(1, rawRadii("clip(RoundedCornerShape(12.dp))").size)

    @Test
    fun `previews are skipped`() {
        val src = "fun Row() {\n    size(4.dp)\n}\n@Preview\nprivate fun RowPreview() {\n    size(5.dp)\n}"
        assertEquals(listOf("2: size(4.dp)"), rawSizes(withoutPreviews(src)))
    }

    @Test
    fun `code after a one-line preview is still checked`() {
        val src = "private fun RowPreview() = Row(5.dp)\n\nfun Row() {\n    size(4.dp)\n}"
        assertEquals(listOf("4: size(4.dp)"), rawSizes(withoutPreviews(src)))
        val wrapped = "private fun RowPreview(\n    dark: Boolean,\n) {\n    size(5.dp)\n}\nfun Row() = size(4.dp)"
        assertEquals(listOf("6: fun Row() = size(4.dp)"), rawSizes(withoutPreviews(wrapped)))
    }
}
