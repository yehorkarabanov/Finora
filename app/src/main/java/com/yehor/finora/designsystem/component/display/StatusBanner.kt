package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.component.button.trimTextAction
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.component.list.GroupedCard
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize
import com.yehor.finora.designsystem.theme.lineHeight

/** Tone of a [StatusBanner]: [Neutral] for a status note, [Error] for something that needs attention. */
enum class BannerTone { Neutral, Error }

/**
 * Status or error note in a [GroupedCard]: `secondaryContainer` ([BannerTone.Neutral]) or `errorContainer`
 * ([BannerTone.Error]) with the matching on-color for text and icon. [action] ([BannerLinks] or a button)
 * sits at the end of the text row and wraps below the text when the row is too narrow.
 */
@Composable
fun StatusBanner(
    text: String,
    modifier: Modifier = Modifier,
    tone: BannerTone = BannerTone.Neutral,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (tone == BannerTone.Error) scheme.errorContainer else scheme.secondaryContainer
    val onContainer = if (tone == BannerTone.Error) scheme.onErrorContainer else scheme.onSecondaryContainer
    GroupedCard(modifier.fillMaxWidth(), color = container) {
        CompositionLocalProvider(LocalContentColor provides onContainer) {
            FlowRow(
                Modifier.fillMaxWidth().padding(FinoraSpacing.lg),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md)) {
                    if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(IconSize.Medium))
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
                action?.invoke()
            }
        }
    }
}

/** The `TextAction`s of a [StatusBanner]: their text stands in line with the banner's own, and takes no more room than text. */
@Composable
fun BannerLinks(content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    Modifier.trimTextAction().countTargetAs(lineHeight(MaterialTheme.typography.labelLarge)),
    content = content,
)
