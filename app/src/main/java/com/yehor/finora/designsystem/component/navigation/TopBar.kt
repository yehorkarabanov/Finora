package com.yehor.finora.designsystem.component.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.layout.shrinkToFit
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.pageMargin

/**
 * How far the ends of a top bar stand out of the content's margin: the targets of its buttons are wider than what is drawn.
 * For a bar that scrolls with a list (`Modifier.bleed`); [TopBar] has its own margins.
 */
internal val TopBarBleed: Dp
    @Composable
    @ReadOnlyComposable
    get() = pageMargin - FinoraSpacing.md

/**
 * Top bar of the screens reached from the More sheet: round back button, Space Grotesk title, round [actions].
 * With [wholeTitle] a title that does not fit beside many buttons is scaled down and not cut: for the name of a screen.
 * Consumes the status-bar inset, so place it in a Scaffold `topBar` slot (or at the top of an inset-free layout).
 */
@Composable
fun TopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    wholeTitle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        // Scaffold leaves the top inset to its topBar (edge-to-edge), so the bar clears the status bar itself.
        modifier.statusBarsPadding().padding(start = FinoraSpacing.md, end = FinoraSpacing.md, top = FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(AppIcons.Back, stringResource(R.string.navigate_back), onBack)
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = FinoraSpacing.sm)
                .then(if (wholeTitle) Modifier.wrapContentWidth(Alignment.Start).shrinkToFit() else Modifier)
                .semantics { heading() },
        )
        actions()
    }
}
