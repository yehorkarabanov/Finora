package com.yehor.finora.designsystem.component.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.component.navigation.LocalOnDrawnPhone
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape

/** Width the drawn screen is laid out at: a common phone, so the app's own components look as they do for real. */
val PhoneScreenWidth: Dp = 360.dp

/** Height the drawn screen is laid out at. */
val PhoneScreenHeight: Dp = 740.dp

/** The dark rim around the screen. */
private val Bezel = 10.dp

/** The status bar above the drawn screen. */
val PhoneStatusBarHeight: Dp = 36.dp

/** The camera hole in the middle of the status bar. */
private val CameraHole = 12.dp

/** The battery in the status bar. */
private val BatteryWidth = 22.dp

/** The battery in the status bar. */
private val BatteryHeight = 11.dp

/** The battery's charge, inside its outline. */
private val BatteryInset = 2.dp

/** The gesture line at the bottom of the screen. */
private val GestureLineWidth = 108.dp

/** The gesture line at the bottom of the screen. */
private val GestureLineHeight = 4.dp

/** What [PhoneFrame] measures for a given room: used by callers that place something beside it. */
fun phoneFrameWidth(height: Dp): Dp = height * ((PhoneScreenWidth + Bezel * 2) / (PhoneScreenHeight + Bezel * 2))

/**
 * A phone with a live [content] on its screen, as large as the given room allows. The content is laid out at
 * [PhoneScreenWidth] x [PhoneScreenHeight] and scaled through the density, so real components keep their
 * proportions and stay sharp, whatever the phone's own font scale is.
 *
 * It is a picture: it takes no touches and a screen reader gets [description] only (nothing when null).
 */
@Composable
fun PhoneFrame(
    modifier: Modifier = Modifier,
    description: String? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val outer = LocalDensity.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val scale = minOf(
            maxWidth / (PhoneScreenWidth + Bezel * 2),
            maxHeight / (PhoneScreenHeight + Bezel * 2),
        )
        if (scale <= 0f) return@BoxWithConstraints
        CompositionLocalProvider(LocalDensity provides Density(outer.density * scale, fontScale = 1f), LocalOnDrawnPhone provides true) {
            Box(
                Modifier
                    .requiredSize(PhoneScreenWidth + Bezel * 2, PhoneScreenHeight + Bezel * 2)
                    .clip(PhoneShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, PhoneShape)
                    .border(FinoraSize.hairline, MaterialTheme.colorScheme.outlineVariant, PhoneShape)
                    .padding(Bezel)
                    .clip(ScreenShape)
                    .background(MaterialTheme.colorScheme.background, ScreenShape)
                    // The real phone's bars are not part of the picture: components must not pad for them.
                    .consumeWindowInsets(WindowInsets.safeDrawing)
                    .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
            ) {
                Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                    Box(Modifier.fillMaxSize().padding(top = PhoneStatusBarHeight), content = content)
                    StatusBar()
                    GestureLine(Modifier.align(Alignment.BottomCenter))
                    overlay()
                }
                // On top of the content, so it takes the touches the buttons below would react to. It consumes
                // nothing: a tap or a swipe on the picture still reaches whoever holds the phone.
                Box(Modifier.fillMaxSize().pointerInput(Unit) {})
            }
        }
    }
}

// The phone is a drawing: its corners are its own.

/** Outer corners of the phone: the screen's corner plus its 10dp rim. */
private val PhoneRadius = 38.dp

/** Corners of the drawn screen. */
private val ScreenRadius = 28.dp

private val PhoneShape = RoundedCornerShape(PhoneRadius)
private val ScreenShape = RoundedCornerShape(ScreenRadius)

@Composable
private fun StatusBar() {
    Row(
        Modifier
            .fillMaxWidth()
            .height(PhoneStatusBarHeight)
            .padding(horizontal = FinoraSpacing.xl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val ink = MaterialTheme.colorScheme.onSurface
        Text("9:41", style = MaterialTheme.typography.labelMedium, color = ink)
        Box(Modifier.size(CameraHole).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
        Box(
            Modifier
                .size(BatteryWidth, BatteryHeight)
                .border(FinoraSize.hairline, ink.copy(alpha = FinoraAlpha.MUTED), PillShape)
                .padding(BatteryInset),
        ) {
            Box(Modifier.fillMaxSize().clip(PillShape).background(ink))
        }
    }
}

@Composable
private fun GestureLine(modifier: Modifier) {
    Box(
        modifier
            .padding(bottom = FinoraSpacing.xs)
            .width(GestureLineWidth)
            .height(GestureLineHeight)
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = FinoraAlpha.MUTED)),
    )
}
