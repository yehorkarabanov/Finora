package com.yehor.finora.designsystem.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The font of the second style has every letter and sign the app writes, and its licence comes with it. */
class FontCoverageTest {

    /** `java.awt.Font` is hidden from Android code, but the JVM that runs unit tests has it. */
    private fun firstMissing(font: File, text: String): Int {
        val type = Class.forName("java.awt.Font")
        val awt = type.getMethod("createFont", Int::class.java, File::class.java).invoke(null, type.getField("TRUETYPE_FONT").getInt(null), font)
        return type.getMethod("canDisplayUpTo", String::class.java).invoke(awt, text) as Int
    }

    @Test
    fun `geist can write everything the app writes`() {
        val text = "0123456789+−.,%≈\$€₴₽·…—«»№АЯЁаяёІЇЄҐіїєґŁŻąćęłńóśźż"
        val missing = firstMissing(File("src/main/res/font/geist.ttf"), text)
        assertEquals("no drawing for '${text.getOrNull(missing)}'", -1, missing)
    }

    @Test
    fun `the licence of geist ships with it`() =
        assertTrue("SIL OPEN FONT LICENSE" in File("src/main/assets/licenses/geist-OFL.txt").readText())
}
