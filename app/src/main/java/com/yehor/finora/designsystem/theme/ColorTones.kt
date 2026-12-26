package com.yehor.finora.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp

/** How a style draws a stored category or account colour. The stored value never changes. */
@Immutable
fun interface ColorTones {
    fun of(argb: Long): Color
}

/** The colour itself: light Finora. */
internal val StoredTones = ColorTones { Color(it) }

/** Moved toward white, so saturated or dark palette entries stay visible: dark Finora. */
internal val LiftedTones = ColorTones { lerp(Color(it), Color.White, 0.25f) }

internal class QuietTone(val dark: Color, val light: Color)

/**
 * Clean but quieter counterparts of `ColorPalette`, each of the same hue. Any two can be told apart, and each has 3:1 on a
 * card, except amber in light (2.6:1): colour is never the only sign of a category.
 */
internal val QuietTones: Map<Long, QuietTone> = mapOf(
    0xFFDC2626L to QuietTone(Color(0xFFE2532F), Color(0xFFCC4322)),
    0xFFE5533DL to QuietTone(Color(0xFFE38975), Color(0xFFC4664F)),
    0xFFEA6A0CL to QuietTone(Color(0xFFE18947), Color(0xFFB56A22)),
    0xFFD97706L to QuietTone(Color(0xFFD8AB3E), Color(0xFFBD8B1C)),
    0xFFB7860BL to QuietTone(Color(0xFFB19D5F), Color(0xFF8E783B)),
    0xFF779A0BL to QuietTone(Color(0xFF98A855), Color(0xFF6F7C32)),
    0xFF4D9A12L to QuietTone(Color(0xFF7CB764), Color(0xFF528839)),
    0xFF16A34AL to QuietTone(Color(0xFF46A271), Color(0xFF2C8455)),
    0xFF0E9F6EL to QuietTone(Color(0xFF63B899), Color(0xFF3C8E7C)),
    0xFF0D9488L to QuietTone(Color(0xFF4B958D), Color(0xFF2A706B)),
    0xFF0891B2L to QuietTone(Color(0xFF6BB9C8), Color(0xFF358395)),
    0xFF0A8FD8L to QuietTone(Color(0xFF539BC5), Color(0xFF30769F)),
    0xFF1E88E5L to QuietTone(Color(0xFF81AFDF), Color(0xFF5283BA)),
    0xFF2563EBL to QuietTone(Color(0xFF4C7CCB), Color(0xFF355FAE)),
    0xFF4F46E5L to QuietTone(Color(0xFF6871C3), Color(0xFF484D9F)),
    0xFF6B5CE7L to QuietTone(Color(0xFF9791D9), Color(0xFF7167B9)),
    0xFF7C3AEDL to QuietTone(Color(0xFF886DC7), Color(0xFF6648A2)),
    0xFF9C3FE0L to QuietTone(Color(0xFFAF87D2), Color(0xFF8A5CB1)),
    0xFFC026D3L to QuietTone(Color(0xFFAE67B3), Color(0xFF8D4591)),
    0xFFD1288FL to QuietTone(Color(0xFFD184B8), Color(0xFFB0609F)),
    0xFFDB2777L to QuietTone(Color(0xFFC9749C), Color(0xFFB04F7E)),
    0xFFE11D48L to QuietTone(Color(0xFFC35A6B), Color(0xFF9D384C)),
    0xFF8D5B3AL to QuietTone(Color(0xFFAB7E60), Color(0xFF855B3E)),
    0xFF6D4C41L to QuietTone(Color(0xFF86665A), Color(0xFF63453A)),
    0xFF5F8A6EL to QuietTone(Color(0xFF89A792), Color(0xFF63806C)),
    0xFF64748BL to QuietTone(Color(0xFF78889B), Color(0xFF566577)),
    0xFF71717AL to QuietTone(Color(0xFF7D7D7A), Color(0xFF858582)),
    0xFF52525BL to QuietTone(Color(0xFF6B6A68), Color(0xFF535350)),
)

internal val QuietDarkTones = ColorTones { argb -> QuietTones[argb]?.dark ?: quieter(argb, 0.58f..0.75f) }
internal val QuietLightTones = ColorTones { argb -> QuietTones[argb]?.light ?: quieter(argb, 0.45f..0.60f) }

/** A colour from outside the palette (an old or an imported one): the same hue at three quarters of the chroma. */
private fun quieter(argb: Long, lightness: ClosedFloatingPointRange<Float>): Color {
    val (l, a, b) = Color(argb).convert(ColorSpaces.Oklab)
    return Color(l.coerceIn(lightness), a * CHROMA, b * CHROMA, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

private const val CHROMA = 0.75f
