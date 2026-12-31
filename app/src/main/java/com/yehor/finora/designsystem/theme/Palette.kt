package com.yehor.finora.designsystem.theme

import androidx.compose.ui.graphics.Color

/*
 * Every colour of the app by name, and the only file with their numbers: what `globals.css` is to a web page. The steps go from
 * light, 50, to dark, 950. A name says what the colour is, not what it is for: that is said by the style, which gives the
 * colours their roles (`finora/Finora.kt`, `nothing/Nothing.kt`). Screens and components read the roles, never this file.
 *
 * Before a new colour, look for the nearest step here.
 */
internal object Palette {
    /** Neutral greys: the pages, surfaces and text of Finora. */
    object Gray {
        val s50 = Color(0xFFF8F8F9)
        val s100 = Color(0xFFF2F2F3)
        val s150 = Color(0xFFECECED)
        val s200 = Color(0xFFE6E6E7)
        val s250 = Color(0xFFE3E2E3)
        val s300 = Color(0xFFE0E0E1)
        val s400 = Color(0xFFB7B8BD)
        val s600 = Color(0xFF47494D)
        val s700 = Color(0xFF343536)
        val s750 = Color(0xFF292A2B)
        val s800 = Color(0xFF1F2021)
        val s850 = Color(0xFF1B1C1D)
        val s900 = Color(0xFF121314)
        val s950 = Color(0xFF0D0E0F)
    }

    /** Greys with a touch of green: secondary text and outlines of Finora. */
    object Sage {
        val s300 = Color(0xFFBACBBE)
        val s500 = Color(0xFF849589)
        val s600 = Color(0xFF6B7B70)
        val s800 = Color(0xFF3B4A41)
    }

    /** Cool greys: warnings of Finora that are not errors. */
    object Slate {
        val s200 = Color(0xFFDFE5F4)
        val s600 = Color(0xFF585E6B)
    }

    /** The accent of Finora, and money coming in. */
    object Mint {
        val s200 = Color(0xFFC6F7DD)
        val s300 = Color(0xFF6DFFBA)
        val s400 = Color(0xFF4DFFB2)
        val s500 = Color(0xFF00E599)
        val s600 = Color(0xFF00A36C)
        val s700 = Color(0xFF006C46)
        val s900 = Color(0xFF003822)
        val s950 = Color(0xFF0B3324)
    }

    /** Errors of Finora, and money going out. */
    object Red {
        val s100 = Color(0xFFFFDAD6)
        val s200 = Color(0xFFFFB4AB)
        val s400 = Color(0xFFFF7A6B)
        val s600 = Color(0xFFBA1A1A)
        val s800 = Color(0xFF93000A)
        val s850 = Color(0xFF690005)
        val s900 = Color(0xFF3F1D1B)
        val s950 = Color(0xFF410002)
    }

    /** Warm greys: the light theme of Nothing, and its text. */
    object Stone {
        val s50 = Color(0xFFF6F6F4)
        val s100 = Color(0xFFEDEDEB)
        val s150 = Color(0xFFEBEBE9)
        val s200 = Color(0xFFDEDEDB)
        val s300 = Color(0xFFC4C4C1)
        val s400 = Color(0xFFA6A6A4)
        val s500 = Color(0xFF8A8A87)
        val s600 = Color(0xFF6F6F6C)
        val s700 = Color(0xFF555552)
        val s750 = Color(0xFF4E4E4E)
        val s800 = Color(0xFF464643)
        val s900 = Color(0xFF141414)
        val s950 = Color(0xFF0D0D0D)
    }

    /** Almost black: the dark theme of Nothing. */
    object Graphite {
        val s500 = Color(0xFF3A3A3C)
        val s600 = Color(0xFF303034)
        val s700 = Color(0xFF242428)
        val s800 = Color(0xFF19191C)
        val s950 = Color(0xFF070708)
    }

    /** The red of Nothing: errors, expenses and the mark of now. */
    object Vermilion {
        val s100 = Color(0xFFF1D9D2)
        val s400 = Color(0xFFF45D3C)
        val s600 = Color(0xFFB53620)
        val s950 = Color(0xFF2A1512)
    }

    /** The green of Nothing: money coming in. */
    object Fern {
        val s400 = Color(0xFF6CC39B)
        val s700 = Color(0xFF1F6848)
    }

    /** Light on the cloth behind the pages of Nothing. */
    object Silver {
        val s100 = Color(0xFFE4E8F0)
        val s200 = Color(0xFFD6DAE4)
        val s300 = Color(0xFFC8CCD6)
        val s400 = Color(0xFFC4C8D2)
        val s600 = Color(0xFF787C84)
        val s700 = Color(0xFF6E7178)
    }

    /** Milky mother-of-pearl: the light theme of Nothing. The two shades are laid on thinly. */
    object Nacre {
        val page = Color(0xFFEAE8EA)
        val lilac = Color(0xFFC4BAD4)
        val rose = Color(0xFFE2BFCC)
    }

    /**
     * A colour of a category or an account. [stored] is in people's data: never change one, only add. [dark] and [light] are its
     * clean but quieter counterparts of the same hue, for a dark and a light page. Any two can be told apart, and each has 3:1
     * on a card, except amber in light (2.6:1): colour is never the only sign of a category.
     */
    class Tone(val stored: Long, val dark: Color, val light: Color)

    object Tones {
        val red = Tone(0xFFDC2626, dark = Color(0xFFE2532F), light = Color(0xFFCC4322))
        val coral = Tone(0xFFE5533D, dark = Color(0xFFE38975), light = Color(0xFFC4664F))
        val orange = Tone(0xFFEA6A0C, dark = Color(0xFFE18947), light = Color(0xFFB56A22))
        val amber = Tone(0xFFD97706, dark = Color(0xFFD8AB3E), light = Color(0xFFBD8B1C))
        val gold = Tone(0xFFB7860B, dark = Color(0xFFB19D5F), light = Color(0xFF8E783B))
        val olive = Tone(0xFF779A0B, dark = Color(0xFF98A855), light = Color(0xFF6F7C32))
        val lime = Tone(0xFF4D9A12, dark = Color(0xFF7CB764), light = Color(0xFF528839))
        val green = Tone(0xFF16A34A, dark = Color(0xFF46A271), light = Color(0xFF2C8455))
        val emerald = Tone(0xFF0E9F6E, dark = Color(0xFF63B899), light = Color(0xFF3C8E7C))
        val teal = Tone(0xFF0D9488, dark = Color(0xFF4B958D), light = Color(0xFF2A706B))
        val cyan = Tone(0xFF0891B2, dark = Color(0xFF6BB9C8), light = Color(0xFF358395))
        val sky = Tone(0xFF0A8FD8, dark = Color(0xFF539BC5), light = Color(0xFF30769F))
        val azure = Tone(0xFF1E88E5, dark = Color(0xFF81AFDF), light = Color(0xFF5283BA))
        val blue = Tone(0xFF2563EB, dark = Color(0xFF4C7CCB), light = Color(0xFF355FAE))
        val indigo = Tone(0xFF4F46E5, dark = Color(0xFF6871C3), light = Color(0xFF484D9F))
        val brandViolet = Tone(0xFF6B5CE7, dark = Color(0xFF9791D9), light = Color(0xFF7167B9))
        val violet = Tone(0xFF7C3AED, dark = Color(0xFF886DC7), light = Color(0xFF6648A2))
        val purple = Tone(0xFF9C3FE0, dark = Color(0xFFAF87D2), light = Color(0xFF8A5CB1))
        val fuchsia = Tone(0xFFC026D3, dark = Color(0xFFAE67B3), light = Color(0xFF8D4591))
        val magenta = Tone(0xFFD1288F, dark = Color(0xFFD184B8), light = Color(0xFFB0609F))
        val pink = Tone(0xFFDB2777, dark = Color(0xFFC9749C), light = Color(0xFFB04F7E))
        val rose = Tone(0xFFE11D48, dark = Color(0xFFC35A6B), light = Color(0xFF9D384C))
        val sienna = Tone(0xFF8D5B3A, dark = Color(0xFFAB7E60), light = Color(0xFF855B3E))
        val cocoa = Tone(0xFF6D4C41, dark = Color(0xFF86665A), light = Color(0xFF63453A))
        val sage = Tone(0xFF5F8A6E, dark = Color(0xFF89A792), light = Color(0xFF63806C))
        val slate = Tone(0xFF64748B, dark = Color(0xFF78889B), light = Color(0xFF566577))
        val grey = Tone(0xFF71717A, dark = Color(0xFF7D7D7A), light = Color(0xFF858582))
        val charcoal = Tone(0xFF52525B, dark = Color(0xFF6B6A68), light = Color(0xFF535350))

        /** All of them by hue, in the order people pick from. */
        val all = listOf(
            red, coral, orange, amber, gold, olive, lime, green, emerald, teal, cyan, sky, azure, blue, indigo,
            brandViolet, violet, purple, fuchsia, magenta, pink, rose, sienna, cocoa, sage, slate, grey, charcoal,
        )
    }
}
