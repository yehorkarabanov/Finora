package com.yehor.finora.designsystem.component.display

import android.icu.text.BreakIterator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance

/**
 * Someone to draw as an [Avatar]; [color] is already lifted for the theme (`finance.accent`). An [icon] stands for the
 * initial where that would say the name twice: "Я" for me.
 */
@Immutable
data class AvatarPerson(val name: String, val color: Color, val icon: ImageVector? = null)

/** The first character of a name as people see it, so an emoji or a letter with an accent stays whole. */
internal fun initialOf(name: String): String {
    val text = name.trim()
    if (text.isEmpty()) return "?"
    val characters = BreakIterator.getCharacterInstance().apply { setText(text) }
    return text.substring(0, characters.next())
}

/**
 * A person as their initial on a circle tinted with their color: for a place that shows several people at once, where
 * the same person icon would say nothing. Decorative: the name is always written beside it, or read by [AvatarStack].
 */
@Composable
fun Avatar(
    person: AvatarPerson,
    modifier: Modifier = Modifier,
    size: Dp = FinoraSize.badge,
    /** The surface behind it; the tint is mixed into it, so overlapping circles don't show through. */
    surface: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    val ink = MaterialTheme.finance.textAccent(
        person.color,
        base = surface,
        onSurface = MaterialTheme.colorScheme.onSurface,
        tintAlpha = FinoraAlpha.TINT,
    )
    Box(
        modifier.clearAndSetSemantics { }.size(size).background(person.color.copy(alpha = FinoraAlpha.TINT).compositeOver(surface), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (person.icon != null) Icon(person.icon, contentDescription = null, tint = ink, modifier = Modifier.size(size * ICON_SHARE))
        else Initial(initialOf(person.name).uppercase(LocalConfiguration.current.locales[0]), ink, large = size > FinoraSize.badgeLg)
    }
}

/**
 * [people] as overlapping avatars, the first on top, and "+N" for those beyond [max]. Read as one node: all the names,
 * or [description] when the caller says it better; empty when the names are written beside it.
 */
@Composable
fun AvatarStack(
    people: List<AvatarPerson>,
    modifier: Modifier = Modifier,
    max: Int = 5,
    size: Dp = FinoraSize.badgeSm,
    surface: Color = MaterialTheme.colorScheme.surfaceContainer,
    description: String = people.joinToString { it.name },
) {
    val shown = if (people.size > max) max - 1 else people.size
    val ring = Modifier.border(FinoraSize.ring, surface, CircleShape)
    Layout(
        content = {
            people.take(shown).forEach { Avatar(it, ring, size, surface) }
            if (people.size > shown) {
                Box(
                    ring.size(size).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Initial("+${people.size - shown}", MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        modifier = modifier.clearAndSetSemantics { if (description.isNotEmpty()) contentDescription = description },
    ) { circles, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = circles.map { it.measure(loose) }
        val step = (size - FinoraSpacing.sm).roundToPx()
        val width = if (placeables.isEmpty()) 0 else step * (placeables.size - 1) + placeables.last().width
        layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { i, circle -> circle.placeRelative(i * step, 0, zIndex = -i.toFloat()) }
        }
    }
}

/** How much of the circle an icon takes: as in a `RoundIcon` of the usual size. */
private const val ICON_SHARE = 0.56f

/** One or a few characters in a circle: scaled down at a large font scale, the circle keeps its size. */
@Composable
private fun Initial(text: String, color: Color, large: Boolean = false) {
    Text(text, Modifier.shrinkToFit(), style = MaterialTheme.typography.run { if (large) titleMedium else labelLarge }, color = color, maxLines = 1)
}
