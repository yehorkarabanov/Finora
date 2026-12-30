package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.LocalBareRows
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

private const val MOST_IN_A_ROW = 5
private const val FEWEST_COLUMNS = 4

/**
 * [PersonFace]s in columns of the same width, five in a row, or four where there are no more of them; fewer with a large text, so a
 * name keeps room. The last row starts at the left as the first one does.
 */
@Composable
fun FaceGrid(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout({ CompositionLocalProvider(LocalBareRows provides false, content = content) }, modifier.fillMaxWidth()) { faces, constraints ->
    // A target of 48dp, as much larger as the text is.
    val fits = constraints.maxWidth / (FinoraSize.touch.toPx() * fontScale.coerceAtLeast(1f)).toInt()
    val columns = faces.size.coerceIn(FEWEST_COLUMNS, MOST_IN_A_ROW).coerceAtMost(fits.coerceAtLeast(1))
    val cell = constraints.maxWidth / columns
    val rows = faces.map { it.measure(Constraints.fixedWidth(cell)) }.chunked(columns)
    val gap = FinoraSpacing.sm.roundToPx()
    layout(constraints.maxWidth, rows.sumOf { row -> row.maxOf { it.height } } + gap * (rows.size - 1).coerceAtLeast(0)) {
        var y = 0
        rows.forEach { row ->
            row.forEachIndexed { i, face -> face.placeRelative(i * cell, y) }
            y += row.maxOf { it.height } + gap
        }
    }
}

/**
 * Somebody as their [Avatar] with the name under it, and under that a [value], what they have a part of. With [takesPart] a tap takes them
 * in or out, and whoever is out is dimmed, with a dash for the value; null is for a face that only opens something.
 */
@Composable
fun PersonFace(
    person: AvatarPerson,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    takesPart: Boolean? = null,
    onClickLabel: String? = null,
    size: Dp = FinoraSize.badge,
    /** One of several to choose from: the chosen one has a ring. Null where nobody is chosen. */
    chosen: Boolean? = null,
) = Face(
    person.name, onClick,
    modifier.semantics { (takesPart ?: chosen)?.let { selected = it } },
    value = value, out = takesPart == false, onClickLabel = onClickLabel,
) { Avatar(person, if (chosen == true) Modifier.border(FinoraSize.ring, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier, size) }

/** The last of the faces: a plus that adds somebody. */
@Composable
fun AddFace(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = FinoraSize.badge) = Face(label, onClick, modifier) {
    RoundIcon(AppIcons.Add, MaterialTheme.colorScheme.onSurface, size = size)
}

@Composable
private fun Face(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    out: Boolean = false,
    onClickLabel: String? = null,
    circle: @Composable () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val small = MaterialTheme.typography.bodySmall
    Column(
        modifier
            .pressScale(touch)
            .clip(FinoraShape.md)
            .clickable(touch, ripple(), onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .padding(vertical = FinoraSpacing.xs)
            .alpha(if (out) FinoraAlpha.DISABLED else 1f),
        Arrangement.spacedBy(FinoraSpacing.xs),
        Alignment.CenterHorizontally,
    ) {
        circle()
        Text(label, style = small, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        when {
            out -> Text("—", Modifier.clearAndSetSemantics { }, style = small, color = scheme.onSurfaceVariant)
            value != null -> Text(value, Modifier.shrinkToFit(), style = small, color = scheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
