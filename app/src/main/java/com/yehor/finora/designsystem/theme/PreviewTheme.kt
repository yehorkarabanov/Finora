package com.yehor.finora.designsystem.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Light/dark theme for @Preview: exactly the app's brand schemes ([FinoraLightColorScheme] / [FinoraDarkColorScheme]) plus the finance colors. */
@Composable
fun PreviewTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) FinoraDarkColorScheme else FinoraLightColorScheme
    CompositionLocalProvider(LocalFinanceColors provides if (dark) DarkFinanceColors else LightFinanceColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = FinoraTypography,
            shapes = FinoraShapes,
            content = {
                CompositionLocalProvider(
                    LocalContentColor provides scheme.onSurface,
                    content = content
                )
            },
        )
    }
}
