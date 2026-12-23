package com.yehor.finora.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler

/** Opens a URL in the browser; does nothing if the device has no app for it. */
@Composable
fun rememberUrlOpener(): (String) -> Unit {
    val handler = LocalUriHandler.current
    return { url -> runCatching { handler.openUri(url) } }
}
