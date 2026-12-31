package com.yehor.finora.designsystem.component.list

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.designsystem.motion.FinoraMotion
import com.yehor.finora.designsystem.motion.rememberReduceMotion
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.pageGap

/** Where a part of a [PartingCard] begins and ends a card: at the ends of the list and on both sides of an open part. */
internal data class PartLook(val starts: Boolean, val ends: Boolean)

internal fun partLooks(open: List<Boolean>): List<PartLook> = open.indices.map { index ->
    PartLook(
        starts = index == 0 || open[index] || open[index - 1],
        ends = index == open.lastIndex || open[index] || open[index + 1],
    )
}

/**
 * One card of [parts], each with rows that open in it, and a line between two parts. In a look with joined rows a part that
 * is [open] leaves the card and is one of its own, and what is before and after it stays together; shut, it comes back.
 * [divider] is how far the line is from the edges.
 */
@Composable
fun <T> PartingCard(
    parts: List<T>,
    key: (T) -> Any,
    open: (T) -> Boolean,
    modifier: Modifier = Modifier,
    divider: Dp = ListRowInset,
    content: @Composable ColumnScope.(T) -> Unit,
) {
    if (!LocalFinoraStyle.current.traits.joinedRows) {
        GroupedCard(modifier) {
            parts.forEachIndexed { index, part ->
                if (index > 0) FinoraDivider(start = divider, end = divider)
                key(key(part)) { content(part) }
            }
        }
        return
    }
    val looks = partLooks(parts.map(open))
    Column(modifier) {
        parts.forEachIndexed { index, part ->
            key(key(part)) { Part(looks[index], first = index == 0, divider) { content(part) } }
        }
    }
}

@Composable
private fun Part(look: PartLook, first: Boolean, divider: Dp, content: @Composable ColumnScope.() -> Unit) {
    val reduceMotion = rememberReduceMotion()
    @Composable
    fun moving(to: Dp): Dp = animateDpAsState(to, if (reduceMotion) snap() else FinoraMotion.settle(), label = "part").value
    val top = moving(if (look.starts) SliceOuterRadius else 0.dp)
    val bottom = moving(if (look.ends) SliceOuterRadius else 0.dp)
    val gap = moving(if (look.starts && !first) pageGap else 0.dp)
    val line by animateFloatAsState(if (look.ends) 0f else 1f, if (reduceMotion) snap() else FinoraMotion.fade(), label = "line")
    Box(Modifier.padding(top = gap).cardSurface(sliceShape(top, bottom), whole = look.starts && look.ends)) {
        CompositionLocalProvider(LocalOnSheet provides true, LocalBareRows provides false) {
            Column(content = content)
            // Over the rows: it comes and goes without moving them.
            FinoraDivider(Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = line }, start = divider, end = divider)
        }
    }
}
