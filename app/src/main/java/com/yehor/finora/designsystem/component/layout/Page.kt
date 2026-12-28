package com.yehor.finora.designsystem.component.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.designsystem.theme.nothing.foldedPage

/** A whole page over another one: draws the backdrop and stops touches, so nothing below it can be pressed. */
@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    when (LocalFinoraStyle.current.backdrop) {
        Backdrop.Plain -> Surface(modifier, color = MaterialTheme.colorScheme.background, content = content)
        // A full-screen window can open from a sheet; its cards lie on a page again.
        is Backdrop.Folds -> CompositionLocalProvider(LocalOnSheet provides false) {
            Surface(modifier.pageBackground(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground, content = content)
        }
    }
}

/**
 * The backdrop only: for a Box or a Column that must let touches through to what is below, and for a sticky header that
 * covers the rows under it. A page that opens over another one is a [Page].
 */
@Composable
fun Modifier.pageBackground(): Modifier = when (val backdrop = LocalFinoraStyle.current.backdrop) {
    Backdrop.Plain -> background(MaterialTheme.colorScheme.background)
    is Backdrop.Folds -> foldedPage(backdrop.look)
}

/**
 * Content fading into the page towards the bottom, under a floating bar, so the bar's edge stays readable over a busy row.
 * A bar that blurs what is behind it needs none.
 */
@Composable
fun Modifier.fadeIntoPage(): Modifier = when (LocalFinoraStyle.current.backdrop) {
    Backdrop.Plain -> background(
        Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = FinoraAlpha.MUTED))),
    )

    is Backdrop.Folds -> this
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

        is Backdrop.Folds -> Scaffold(
            modifier = modifier.pageBackground(),
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}
