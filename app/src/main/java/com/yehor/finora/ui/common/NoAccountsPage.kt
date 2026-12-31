package com.yehor.finora.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.display.FigureSize
import com.yehor.finora.designsystem.component.display.MainFigure
import com.yehor.finora.designsystem.component.widget.ActionPill
import com.yehor.finora.designsystem.component.widget.WidgetGap
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.AmountHeroStyle
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.ui.navigation.shellBottomPadding

/**
 * A tab before the first account, in a look with widgets: in the middle that there is nothing yet and a [note] what an account
 * is for, and at the bottom, where a thumb is, the two ways to begin. It scrolls when large text needs more than the screen.
 * [top] is the bar of the tab where it scrolls along, [below] a line under the words.
 */
@Composable
internal fun NoAccountsPage(
    note: String,
    onAddAccount: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
    top: @Composable () -> Unit = {},
    below: @Composable () -> Unit = {},
) =
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(bottom = shellBottomPadding + FinoraSpacing.lg),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // There even when empty: the words stand between it and the pills.
            Box { top() }
            NoAccountsWords(note, below)
            Column(verticalArrangement = Arrangement.spacedBy(WidgetGap)) {
                ActionPill(AppIcons.Add, stringResource(R.string.dashboard_first_account_action), onAddAccount)
                ActionPill(AppIcons.Archive, stringResource(R.string.data_restore_title), onRestore, primary = false)
            }
        }
    }

@Composable
private fun NoAccountsWords(note: String, below: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xxl),
    Arrangement.spacedBy(FinoraSpacing.sm),
    Alignment.CenterHorizontally,
) {
    val scheme = MaterialTheme.colorScheme
    // As many accounts as there are; the title says it to a screen reader.
    Box(Modifier.clearAndSetSemantics {}.padding(bottom = FinoraSpacing.sm)) { MainFigure("0", FigureSize.Hero, AmountHeroStyle, scheme.onSurface) }
    Text(
        stringResource(R.string.accounts_empty_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = scheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Text(
        note,
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    below()
}
