package com.yehor.finora.designsystem.component.receipt

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.yehor.finora.designsystem.component.list.RowArrow
import com.yehor.finora.designsystem.component.list.ShelfRow
import com.yehor.finora.designsystem.component.list.ShelfValue
import com.yehor.finora.designsystem.motion.PressScale
import com.yehor.finora.designsystem.motion.pressScale
import com.yehor.finora.designsystem.nothing.receipt.LocalOnReceipt
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.IconSize

/** One part of a divided bill: who has how much of it, and what else there is to say. */
class GroupPart(val name: String, val value: String, val note: (@Composable () -> Unit)? = null)

/**
 * A divided bill: [row] in a sheet; on a receipt [title], a row for every part, then [notes]. The whole group opens
 * ([onOpen]); without it there is no arrow.
 */
@Composable
fun DetailsGroup(title: String, parts: List<GroupPart>, onOpen: (() -> Unit)?, notes: @Composable () -> Unit, row: @Composable () -> Unit) {
    if (!LocalOnReceipt.current) {
        row()
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val click = if (onOpen == null) {
        Modifier
    } else {
        Modifier
            .pressScale(interaction, PressScale.ROW)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onOpen)
    }
    Column(Modifier.fillMaxWidth().then(click)) {
        Row(Modifier.fillMaxWidth().heightIn(min = FinoraSize.touch), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            if (onOpen != null) RowArrow(Modifier.size(IconSize.Small))
        }
        parts.forEach { part -> ShelfRow({}, part.name, onClick = null, trailing = { ShelfValue(part.value) }, below = part.note) }
        notes()
    }
}

/** From and To: [swap] ends the second row in a sheet and stands between the two on a receipt. */
@Composable
fun RoutePair(from: @Composable () -> Unit, swap: @Composable () -> Unit, to: @Composable (swap: (@Composable () -> Unit)?) -> Unit) {
    from()
    DetailsDivider()
    if (LocalOnReceipt.current) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { swap() }
        to(null)
    } else {
        to(swap)
    }
}
