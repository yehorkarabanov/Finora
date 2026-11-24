package com.yehor.finora.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.yehor.finora.domain.model.ThemeMode

/**
 * App theme. Uses the fixed brand schemes from `Color.kt`; [dynamicColor] opts into wallpaper
 * (Material You) colors instead. Finance colors are always the static ones.
 */
@Composable
fun FinoraTheme(themeMode: ThemeMode, dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = when {
        // minSdk is 33, so dynamic color is always available.
        dynamicColor -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> FinoraDarkColorScheme
        else -> FinoraLightColorScheme
    }
    SystemBarIcons(dark)
    CompositionLocalProvider(LocalFinanceColors provides if (dark) DarkFinanceColors else LightFinanceColors) {
        MaterialTheme(colorScheme = colors, typography = FinoraTypography, shapes = FinoraShapes) {
            // Default text/icon colour for anything outside a Surface (Typography sets no colour).
            CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
        }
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
