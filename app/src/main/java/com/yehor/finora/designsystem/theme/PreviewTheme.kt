package com.yehor.finora.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import com.yehor.finora.domain.model.StyleId

/** The style of every [PreviewTheme] that names none. The pictures of the previews set it (`PreviewShotsTest`). */
val LocalPreviewStyle: ProvidableCompositionLocal<StyleId> = staticCompositionLocalOf { StyleId.FINORA }

/** Theme for `@Preview` and tests: exactly what [FinoraTheme] draws with, without the system's part. */
@Composable
fun PreviewTheme(dark: Boolean, style: StyleId = LocalPreviewStyle.current, content: @Composable () -> Unit) {
    ProvideStyle(FinoraStyle.of(style, dark), content)
}
