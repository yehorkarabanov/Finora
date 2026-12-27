package com.yehor.finora.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/** What the few screens with a layout of their own in each look are made of. */
sealed interface LayoutLook {
    /** Cards of rows. */
    data object Rows : LayoutLook

    /** One large thing at the top, and squares. */
    data object Widgets : LayoutLook
}

/** Whether this look has layouts of its own for the few screens that may ask; a test lists them. */
@Suppress("UnusedReceiverParameter")
val MaterialTheme.widgets: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalFinoraStyle.current.layouts == LayoutLook.Widgets
