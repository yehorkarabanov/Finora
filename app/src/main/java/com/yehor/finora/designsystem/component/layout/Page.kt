package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.LocalFinoraStyle

/** A whole page over another one: draws the backdrop and stops touches, so nothing below it can be pressed. */
@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    when (LocalFinoraStyle.current.backdrop) {
        Backdrop.Plain -> Surface(modifier, color = MaterialTheme.colorScheme.background, content = content)
    }
}

/**
 * The backdrop only: for a Box or a Column that must let touches through to what is below, and for a sticky header that
 * covers the rows under it. A page that opens over another one is a [Page].
 */
@Composable
fun Modifier.pageBackground(): Modifier = when (LocalFinoraStyle.current.backdrop) {
    Backdrop.Plain -> background(MaterialTheme.colorScheme.background)
}

/** A screen with a top bar: Material's `Scaffold` on the page backdrop. */
@Composable
fun PageScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    when (LocalFinoraStyle.current.backdrop) {
        Backdrop.Plain -> Scaffold(
            modifier = modifier,
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            containerColor = MaterialTheme.colorScheme.background,
            content = content,
        )
    }
}
