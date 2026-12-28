package com.yehor.finora.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import com.yehor.finora.domain.model.StyleId

/** The style of every [PreviewTheme] that names none. The pictures of the previews set it (`PreviewShotsTest`). */
val LocalPreviewStyle: ProvidableCompositionLocal<StyleId> = staticCompositionLocalOf { StyleId.FINORA }

/** Dark or light for every [PreviewTheme], whatever it names itself. The catalog of screens shows one preview in both. */
val LocalPreviewDark: ProvidableCompositionLocal<Boolean?> = staticCompositionLocalOf { null }

/** Theme for `@Preview` and tests: exactly what [FinoraTheme] draws with, without the system's part. */
@Composable
fun PreviewTheme(dark: Boolean, style: StyleId = LocalPreviewStyle.current, content: @Composable () -> Unit) {
    ProvideStyle(FinoraStyle.of(style, LocalPreviewDark.current ?: dark), content)
}
