package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.yehor.finora.designsystem.component.button.PrimaryButton
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.component.widget.ActionPill
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.dots.DotTick
import com.yehor.finora.designsystem.nothing.dots.Salute
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.designsystem.theme.hasDots

/** What stands over the words of an [EmptyState]. */
enum class EmptyArt {
    /** The icon in a circle. */
    Icon,

    /** A [Salute] where the look has dots, else the icon. */
    Salute,

    /** A [DotTick] where the look has dots, else the icon: nothing is left to do here. */
    Tick,
}

/**
 * Empty screen or list area: fills the space and centers a 64dp mint [RoundIcon] (or another [art]), a [title] (a heading), a
 * [body] and, when both [actionLabel] and [onAction] are set, a [PrimaryButton] sized to its text. In a look
 * with dots the action is an [ActionPill] with an [actionIcon] at the bottom, where a thumb is. [inset] is around all of it.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    art: EmptyArt = EmptyArt.Icon,
    actionIcon: ImageVector = AppIcons.Add,
    inset: PaddingValues = PaddingValues(FinoraSpacing.xl),
) {
    val label = actionLabel.takeIf { onAction != null }
    if (hasDots() && label != null && onAction != null) {
        Column(modifier.fillMaxSize().padding(inset)) {
            EmptyWords(icon, title, body, art, Modifier.weight(1f).padding(bottom = FinoraSpacing.lg))
            ActionPill(actionIcon, label, onAction)
        }
        return
    }
    EmptyWords(icon, title, body, art, modifier.fillMaxSize().padding(inset)) {
        if (label != null && onAction != null) PrimaryButton(label, onAction, fillWidth = false)
    }
}

@Composable
private fun EmptyWords(icon: ImageVector, title: String, body: String, art: EmptyArt, modifier: Modifier, below: @Composable () -> Unit = {}) {
    if (art == EmptyArt.Tick && hasDots()) {
        TickedWords(title, body, modifier, below)
        return
    }
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md, Alignment.CenterVertically),
    ) {
        // The drawing takes what the words leave of a low screen.
        if (art == EmptyArt.Salute && hasDots()) Salute(Modifier.weight(1f, fill = false))
        else RoundIcon(icon, MaterialTheme.colorScheme.primary, size = FinoraSize.badgeXl)
        TitleAndBody(title, body)
        below()
    }
}

/** The dots of the tick have one size, as those of the page, so what does not fit is scrolled. */
@Composable
private fun TickedWords(title: String, body: String, modifier: Modifier, below: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.md, Alignment.CenterVertically),
        ) {
            DotTick(scrolled = { scroll.value })
            TitleAndBody(title, body)
            below()
        }
    }
}

@Composable
private fun TitleAndBody(title: String, body: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/**
 * One-line empty note in a [GroupedCard], for an empty section or a search without results: optional 20dp
 * [icon], [text] and, when both [actionLabel] and [onAction] are set, a [TextAction] below.
 */
@Composable
fun EmptyCard(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    // On a sheet of a look with dots nothing stands on a card.
    if (hasDots() && LocalOnSheet.current) {
        EmptyWords(text, icon, actionLabel, onAction, modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.xs, vertical = FinoraSpacing.md))
    } else {
        GroupedCard(modifier.fillMaxWidth()) { EmptyWords(text, icon, actionLabel, onAction, Modifier.fillMaxWidth().padding(FinoraSpacing.lg)) }
    }
}

@Composable
private fun EmptyWords(text: String, icon: ImageVector?, actionLabel: String?, onAction: (() -> Unit)?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.Medium),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionLabel != null && onAction != null) TextAction(actionLabel, onAction)
    }
}
