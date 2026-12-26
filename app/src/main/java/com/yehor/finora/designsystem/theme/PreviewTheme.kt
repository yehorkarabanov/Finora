package com.yehor.finora.designsystem.theme

import androidx.compose.runtime.Composable

/** Theme for `@Preview` and tests: exactly what [FinoraTheme] draws with, without the system's part. */
@Composable
fun PreviewTheme(dark: Boolean, style: StyleId = StyleId.FINORA, content: @Composable () -> Unit) {
    ProvideStyle(FinoraStyle.of(style, dark), content)
}
