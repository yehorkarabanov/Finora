package com.yehor.finora.ui.guide.scenes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yehor.finora.R
import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.component.guide.PhoneStatusBarHeight
import com.yehor.finora.designsystem.component.list.RoundIcon
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.PillShape
import com.yehor.finora.ui.guide.stage.GuideScene

/*
 * What is on the drawn phone besides Finora: its home screen, a chat, the system's own unlock prompt. Kept plain, so it
 * is taken for any phone and no particular app.
 */

/** Finora's icon on [PhoneHome]. */
internal const val APP_ICON_ANCHOR = "phone:finora"

/** The fingerprint of [UnlockPrompt]. */
internal const val FINGERPRINT_ANCHOR = "phone:fingerprint"

/** An app's icon on a phone's home screen. */
private val AppIconSize = 60.dp

/** Launchers cut an adaptive icon's 72dp out of its 108dp picture; the same proportion for [AppIconSize]. */
private val AppPictureSize = 90.dp

private const val ICONS_IN_ROW = 4
private const val ICON_ROWS = 3

/** The phone's home screen: nameless apps and, once it is [installed], Finora. */
@Composable
internal fun GuideScene.PhoneHome(installed: Boolean = true) {
    Column(
        Modifier.fillMaxSize().padding(FinoraSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xxl),
    ) {
        // The same time as in the drawn status bar.
        Text(
            "9:41",
            Modifier.fillMaxWidth().padding(top = FinoraSpacing.huge),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Push()
        repeat(ICON_ROWS) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(ICONS_IN_ROW) { column ->
                    if (row == ICON_ROWS - 1 && column == 0) FinoraIcon(installed) else OtherApp()
                }
            }
        }
        Spacer(Modifier.height(FinoraSpacing.huge))
    }
}

@Composable
private fun GuideScene.FinoraIcon(installed: Boolean) {
    AppSlot(if (installed) stringResource(R.string.app_name) else "") {
        if (installed) {
            Box(
                Modifier
                    .size(AppIconSize)
                    .clip(FinoraShape.lg)
                    .background(colorResource(R.color.ic_launcher_background))
                    .anchor(APP_ICON_ANCHOR),
                Alignment.Center,
            ) {
                Image(painterResource(R.mipmap.ic_launcher_foreground), contentDescription = null, Modifier.requiredSize(AppPictureSize))
            }
        } else {
            Spacer(Modifier.size(AppIconSize))
        }
    }
}

@Composable
private fun OtherApp() = AppSlot("") {
    Box(Modifier.size(AppIconSize).clip(FinoraShape.lg).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

@Composable
private fun AppSlot(name: String, icon: @Composable ColumnScope.() -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
        icon()
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** A message of [Chat]; [mine] is on the right. One that is not [shown] yet opens when it is. */
internal class ChatMessage(val text: String, val mine: Boolean, val shown: Boolean = true)

/** The widest a message gets, so both sides of the chat stay apart. */
private val MessageMaxWidth = 280.dp

/** Any chat app, open on the conversation [title]. */
@Composable
internal fun GuideScene.Chat(title: String, icon: ImageVector, messages: List<ChatMessage>) {
    val background = MaterialTheme.colorScheme.background
    Column(
        Modifier.fillMaxSize().drawBehind {
            // Up to the top of the screen: a sheet of the app below may have dimmed the status bar.
            val bar = PhoneStatusBarHeight.toPx()
            drawRect(background, Offset(0f, -bar), Size(size.width, size.height + bar))
        },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = FinoraSpacing.md, end = FinoraSpacing.xl, top = FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        ) {
            RoundIconButton(AppIcons.Back, null, {}, contained = false)
            RoundIcon(icon, MaterialTheme.colorScheme.tertiary)
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Push()
        Column(Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.lg)) {
            messages.forEach { Appear(it.shown, Modifier.fillMaxWidth()) { Message(it) } }
        }
        // Where the next message would be written.
        Row(
            Modifier.fillMaxWidth().padding(FinoraSpacing.lg).padding(bottom = FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        ) {
            Spacer(Modifier.weight(1f).height(FinoraSize.touch).clip(PillShape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
            RoundIcon(AppIcons.Expense, MaterialTheme.colorScheme.tertiary, size = FinoraSize.touch)
        }
    }
}

@Composable
private fun Message(message: ChatMessage) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(top = FinoraSpacing.sm), if (message.mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            message.text,
            Modifier
                .widthIn(max = MessageMaxWidth)
                .clip(FinoraShape.lg)
                .background(if (message.mine) scheme.tertiary.copy(alpha = FinoraAlpha.TINT) else scheme.surfaceContainerHigh)
                .padding(horizontal = FinoraSpacing.lg, vertical = FinoraSpacing.md),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
        )
    }
}

/** Android's own question who is holding the phone, with its [title] from the app and [text] under it. */
@Composable
internal fun GuideScene.UnlockPrompt(open: Boolean, title: String, text: String) {
    SceneSheet(open) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Fingerprint(FingerprintSize, Modifier.padding(top = FinoraSpacing.xxl, bottom = FinoraSpacing.sm).anchor(FINGERPRINT_ANCHOR))
        }
    }
}

/** The fingerprint on [UnlockPrompt]: as large as a fingertip. */
private val FingerprintSize = 72.dp

/** How thick its lines are. */
private val FingerprintLine = 4.dp

/** The lines of a fingerprint from the inside out: how far from the middle, and how far down the left and the right end go. */
private val Ridges = listOf(Triple(0.07f, 0.3f, 0.3f), Triple(0.19f, 0.36f, 0.22f), Triple(0.31f, 0.3f, 0.12f), Triple(0.43f, 0.08f, 0f))

/** Where the middle of the lines is, as a part of the height. */
private const val RIDGE_CENTER = 0.5f

@Composable
private fun Fingerprint(size: Dp, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    Canvas(modifier.size(size)) {
        val center = Offset(this.size.width / 2, this.size.height * RIDGE_CENTER)
        Ridges.forEach { (radius, left, right) ->
            val r = radius * this.size.width
            val line = Path().apply {
                moveTo(center.x - r, center.y + left * this@Canvas.size.height)
                lineTo(center.x - r, center.y)
                arcTo(Rect(center, r), startAngleDegrees = 180f, sweepAngleDegrees = 180f, forceMoveTo = false)
                lineTo(center.x + r, center.y + right * this@Canvas.size.height)
            }
            drawPath(line, ink, style = Stroke(FingerprintLine.toPx(), cap = StrokeCap.Round))
        }
    }
}
