package com.yehor.finora.designsystem.component.widget

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.list.TileIconShape
import com.yehor.finora.designsystem.component.list.cardSurface
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalOnSheet

/** Lower than it is wide: ten accounts are no longer to scroll through than as a list. */
private val SquareHeight = 98.dp

/** The account's icon beside its name. */
private val SquareIcon = 28.dp

/** The line of the last weeks. */
private val ThreadWidth = 42.dp

/** No higher than the line of the balance beside it. */
private val ThreadHeight = 16.dp

/**
 * An account on a card of its own: [icon] in [tint] and [name] on one line, the [balance] under them, and what has changed
 * at the bottom with the [thread] of the last weeks at the right. The name is cut when it is too long, the balance is
 * scaled down. A screen reader says [spoken], which also names what the square leaves out.
 */
@Composable
fun AccountSquare(
    icon: ImageVector,
    tint: Color,
    name: String,
    spoken: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    change: @Composable () -> Unit,
    thread: @Composable (Modifier) -> Unit,
    balance: @Composable () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(touch, PressScale.ROW)
            .cardSurface()
            .combinedClickable(touch, ripple(), role = Role.Button, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalOnSheet provides true) {
            Column(
                Modifier
                    .clearAndSetSemantics { contentDescription = spoken }
                    .heightIn(min = SquareHeight)
                    .padding(FinoraSpacing.md),
                Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(icon, tint, size = SquareIcon, shape = TileIconShape)
                    Text(
                        name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.shrinkToFit()) { balance() }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(FinoraSpacing.xs), Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Box(Modifier.shrinkToFit()) { change() } }
                    thread(Modifier.size(ThreadWidth, ThreadHeight))
                }
            }
        }
    }
}
