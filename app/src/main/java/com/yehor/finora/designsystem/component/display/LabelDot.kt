package com.yehor.finora.designsystem.component.display

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.mark

/** Large enough for whole units to be exact. */
private const val MEASURED_AT = 1000

/** How tall a capital is, as a share of the size of its font. */
@Composable
private fun capHeight(style: TextStyle): Float {
    val typeface by LocalFontFamilyResolver.current.resolve(style.fontFamily, style.fontWeight ?: FontWeight.Normal)
    return remember(typeface) {
        val paint = Paint()
        paint.typeface = typeface as? Typeface
        paint.textSize = MEASURED_AT.toFloat()
        Rect().also { paint.getTextBounds("H", 0, 1, it) }.height() / MEASURED_AT.toFloat()
    }
}

/**
 * A dot before a text in [style], exactly at the middle of its capitals and digits: the middle of the line is not theirs, a font has
 * more room above them than below. It gives the text the [color] of what it names. Silent: the words say it. For the text itself, or
 * for what draws nothing but the text. A [ring] is for what is none of the others.
 */
@Composable
fun Modifier.labelDot(color: Color, style: TextStyle, gap: Dp = FinoraSpacing.sm, size: Dp = FinoraSize.dot, ring: Boolean = false): Modifier {
    val cap = capHeight(style)
    var baseline by remember { mutableFloatStateOf(Float.NaN) }
    return this
        .drawBehind {
            if (baseline.isNaN()) return@drawBehind
            val radius = size.toPx() / 2
            val center = Offset(radius, baseline - style.fontSize.toPx() * cap / 2)
            val line = FinoraSize.dotRing.toPx()
            if (ring) drawCircle(color, radius - line / 2, center, style = Stroke(line)) else drawCircle(color, radius, center)
        }
        .layout { measurable, constraints ->
            val indent = (size + gap).roundToPx()
            val text = measurable.measure(constraints.offset(horizontal = -indent))
            val line = text[FirstBaseline]
            baseline = if (line == AlignmentLine.Unspecified) Float.NaN else line.toFloat()
            layout(text.width + indent, text.height) { text.place(indent, 0) }
        }
}

/** The red [labelDot] of a text that waits for the user; there is none in a look without dots. */
@Composable
fun Modifier.newMark(style: TextStyle): Modifier = if (hasDots()) labelDot(MaterialTheme.mark, style) else this
