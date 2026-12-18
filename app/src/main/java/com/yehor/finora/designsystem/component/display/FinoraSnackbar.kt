package com.yehor.finora.designsystem.component.display

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.finance
import com.yehor.finora.designsystem.theme.hairline

/**
 * App snackbar host. M3's default snackbar uses the inverse surface (light in dark theme, dark in
 * light theme); Finora keeps it on the theme's own layered surface with a hairline, and the action
 * ("Undo") in mint `primary`, so it reads like the rest of the app in both themes.
 */
@Composable
fun FinoraSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data -> FinoraSnackbar(data) }
}

/** One snackbar: `surfaceContainerHigh` / `onSurface`, 16dp corners, hairline, `primary` action. */
@Composable
fun FinoraSnackbar(data: SnackbarData, modifier: Modifier = Modifier) {
    FinoraSnackbar(
        message = data.visuals.message,
        actionLabel = data.visuals.actionLabel,
        onAction = data::performAction,
        modifier = modifier,
    )
}

/** Stateless form, also used by the component catalog. */
@Composable
fun FinoraSnackbar(
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = FinoraShape.lg
    Snackbar(
        modifier = modifier
            .padding(FinoraSpacing.md)
            .border(hairline(MaterialTheme.finance.isDark), shape),
        action = actionLabel?.let { label ->
            {
                TextButton(onClick = onAction) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                }
            }
        },
        shape = shape,
        containerColor = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        actionContentColor = colors.primary,
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}
