package com.yehor.finora.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.yehor.finora.designsystem.motion.LocalAnimations
import com.yehor.finora.domain.model.Animations
import com.yehor.finora.domain.model.StyleId
import com.yehor.finora.domain.model.ThemeMode

/**
 * App theme: [style] in light or dark, as [themeMode] says, with as many [animations] as the user wants. The colours are the style's own (no wallpaper/Material You colors).
 */
@Composable
fun FinoraTheme(style: StyleId, themeMode: ThemeMode, animations: Animations = Animations.ALL, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    SystemBarIcons(dark)
    CompositionLocalProvider(LocalAnimations provides animations) {
        ProvideStyle(FinoraStyle.of(style, dark)) { SystemHaptics(content) }
    }
}

/** Status/navigation bar icons follow the resolved app theme, not the device night mode (bars stay transparent). */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}

/**
 * The same for a page that fills a dialog window, whose bars know nothing of the theme. Call it right in the dialog; once the
 * page is gone the icons are as they were.
 */
@Composable
internal fun DialogBarIcons() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(window, light) {
        val icons = WindowCompat.getInsetsController(window, window.decorView)
        val status = icons.isAppearanceLightStatusBars
        val navigation = icons.isAppearanceLightNavigationBars
        icons.isAppearanceLightStatusBars = light
        icons.isAppearanceLightNavigationBars = light
        onDispose {
            icons.isAppearanceLightStatusBars = status
            icons.isAppearanceLightNavigationBars = navigation
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
