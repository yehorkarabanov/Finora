package com.yehor.finora.designsystem.component.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.designsystem.theme.hairline

private val DialogShape: Shape @Composable @ReadOnlyComposable get() = FinoraShape.sheet

/**
 * Window for every Finora dialog: a platform [Dialog] around [DialogSurface]. Back and an outside tap
 * call [onDismiss] unless [properties] turns them off. It never opens over the app lock ([rememberMayOpen]). Put titles and actions in [content];
 * [FinoraAlert] is the ready-made confirmation.
 */
@Composable
fun FinoraDialogFrame(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!rememberMayOpen()) return
    Dialog(onDismissRequest = onDismiss, properties = properties) {
        DialogSurface(modifier, content)
    }
}

/** The dialog card: 28dp corners, `surfaceContainer`, hairline outline, 24dp padding. */
@Composable
internal fun DialogSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(DialogShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(hairline(), DialogShape)
            .padding(FinoraSpacing.xxl),
    ) {
        CompositionLocalProvider(LocalOnSheet provides true) { content() }
    }
}
