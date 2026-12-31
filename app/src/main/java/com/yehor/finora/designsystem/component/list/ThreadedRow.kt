package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.hasDots
import com.yehor.finora.designsystem.theme.nothing.Dots
import kotlin.math.roundToInt

/** How much further in a child stands than its parent. */
private val Indent = FinoraSpacing.lg

/**
 * For the rows of an open tree, given by their [levels] (0 has no parent): which threads each row has, from the outermost to
 * its own parent's, and whether that thread goes on under the row.
 */
fun threadsOf(levels: List<Int>): List<List<Boolean>> = levels.mapIndexed { row, level ->
    val after = levels.subList(row + 1, levels.size)
    (1..level).map { thread -> after.firstOrNull { it <= thread } == thread }
}

/**
 * A row of a tree. Its place in the tree is an indent, or, in a look with dots, a thread that comes from the middle of its
 * parent's icon and bends to its own. [threads] are its own from [threadsOf]; there are as many as it has ancestors.
 * [open] begins the thread of its children. [badge] is how large the icon of a level is. A row that is
 * not [tied] has no thread, only its place.
 */
@Composable
fun ThreadedRow(
    threads: List<Boolean>,
    modifier: Modifier = Modifier,
    open: Boolean = false,
    tied: Boolean = true,
    badge: (Int) -> Dp = { FinoraSize.badge },
    content: @Composable () -> Unit,
) {
    val level = threads.size
    if (LocalBareRows.current) {
        BareBranch(threads, modifier, content)
        return
    }
    if (!hasDots()) {
        Box(modifier.padding(start = Indent * level)) { content() }
        return
    }
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = Dots.Tree.ALPHA)
    fun middle(of: Int): Dp = FinoraSpacing.xxl * of + ListRowInset + badge(of) / 2
    Box(
        modifier
            .drawBehind {
                if (!tied) return@drawBehind
                val icon = size.height / 2
                threads.forEachIndexed { parent, goesOn ->
                    val x = middle(parent).toPx()
                    val own = parent == level - 1
                    thread(color, Offset(x, 0f), Offset(x, if (goesOn) size.height else if (own) icon else 0f))
                    // The bend, up to the icon.
                    if (own) thread(color, Offset(x, icon), Offset((FinoraSpacing.xxl * level + ListRowInset).toPx(), icon))
                }
                if (open) thread(color, middle(level).toPx().let { Offset(it, icon + badge(level).toPx() / 2) }, Offset(middle(level).toPx(), size.height))
            }
            .padding(start = FinoraSpacing.xxl * level),
    ) { content() }
}

/**
 * A row of a tree whose rows lie on their sheet: a child has no icon, its title is under the parent's, and a plain line goes
 * down beside the children. The last of them has a gap after it.
 */
@Composable
private fun BareBranch(threads: List<Boolean>, modifier: Modifier, content: @Composable () -> Unit) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = Dots.Tree.ALPHA)
    val title = rowIcon() + FinoraSpacing.md
    fun beside(parent: Int): Dp = if (parent == 0) FinoraSpacing.xs + IconSize.Default / 2 else title + FinoraSpacing.xxl * (parent - 1) + FinoraSpacing.sm
    Box(
        modifier
            .padding(bottom = if (threads.isNotEmpty() && threads.none { it }) FinoraSpacing.sm else 0.dp)
            .drawBehind {
                threads.indices.forEach { parent ->
                    val x = beside(parent).toPx()
                    drawLine(line, Offset(x, 0f), Offset(x, size.height), FinoraSize.hairline.toPx())
                }
            }
            .padding(start = if (threads.isEmpty()) 0.dp else title + FinoraSpacing.xxl * (threads.size - 1)),
    ) { content() }
}

/** Dots from [from] on, before [to]: about [Dots.Tree.Step] apart, so that rows of any height join. */
private fun DrawScope.thread(color: Color, from: Offset, to: Offset) {
    val way = to - from
    val length = way.getDistance()
    val dots = (length / Dots.Tree.Step.toPx()).roundToInt()
    repeat(dots) { drawCircle(color, Dots.Tree.Dot.toPx(), from + way * (it.toFloat() / dots)) }
}
