package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import com.yehor.finora.designsystem.component.button.TextAction
import com.yehor.finora.designsystem.component.button.trimTextAction
import com.yehor.finora.designsystem.component.dialog.rememberMayOpen
import com.yehor.finora.designsystem.component.layout.TouchGlowArea
import com.yehor.finora.designsystem.component.list.LocalBareRows
import com.yehor.finora.designsystem.theme.Backdrop
import com.yehor.finora.designsystem.theme.FinoraAlpha
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.LocalFinoraStyle
import com.yehor.finora.designsystem.theme.nothing.FoldLook
import com.yehor.finora.designsystem.theme.nothing.LocalOnSheet
import com.yehor.finora.designsystem.theme.nothing.foldedSheet

internal val FinoraSheetShape: Shape @Composable @ReadOnlyComposable get() = FinoraShape.sheetTop

/** The padded content column of [FinoraSheet]; the catalog draws it without the modal window. A sheet of folds is a page: its cards are glass. */
@Composable
internal fun FinoraSheetBody(content: @Composable ColumnScope.() -> Unit) {
    // A window of its own: the page's area does not see its touches, which end what lights up in here.
    TouchGlowArea(enabled = false) {
        Column(Modifier
            .navigationBarsPadding()
            .padding(horizontal = FinoraSpacing.xl)) {
            CompositionLocalProvider(LocalOnSheet provides (sheetFolds == null), LocalBareRows provides false) { content() }
        }
    }
}

/** The light of a sheet that is the page itself, in a look that has one; null where a sheet is one opaque colour. */
private val sheetFolds: FoldLook?
    @Composable @ReadOnlyComposable get() = (LocalFinoraStyle.current.backdrop as? Backdrop.Folds)?.look

private val sheetColor: Color
    @Composable @ReadOnlyComposable get() = if (sheetFolds != null) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Modifier.sheetBackground(shape: Shape): Modifier = sheetFolds?.let { foldedSheet(it, shape, BottomSheetDefaults.SheetMaxWidth) } ?: this

/** What a [FinoraSheet] is made of, without its window: for previews. */
@Composable
internal fun SheetSurface(shape: Shape = RectangleShape, content: @Composable () -> Unit) {
    Surface(shape = shape, color = sheetColor, contentColor = MaterialTheme.colorScheme.onSurface) {
        Box(Modifier.sheetBackground(shape), propagateMinConstraints = true) { content() }
    }
}

/** Obsidian bottom sheet: 28dp top corners, grab handle, [FinoraAlpha.SCRIM] scrim. Never opens over the app lock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinoraSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!rememberMayOpen()) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        shape = FinoraSheetShape,
        containerColor = sheetColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = FinoraAlpha.SCRIM),
        // The handle is the first thing in the sheet, so what it paints is behind everything else. For that it has to begin at the
        // very edge: the room for the system's bar at the top is inside it.
        dragHandle = {
            Box(Modifier.sheetBackground(FinoraSheetShape).windowInsetsPadding(BottomSheetDefaults.modalWindowInsets.only(WindowInsetsSides.Top))) {
                BottomSheetDefaults.DragHandle()
            }
        },
        contentWindowInsets = { BottomSheetDefaults.modalWindowInsets.only(WindowInsetsSides.Bottom) },
    ) {
        FinoraSheetBody(content)
    }
}

/** The action at the end of a [SheetHeader], in line with the content under it. */
@Composable
fun SheetAction(label: String, onClick: () -> Unit, icon: ImageVector? = null, quiet: Boolean = false) =
    TextAction(label, onClick, Modifier.trimTextAction(), icon = icon, quiet = quiet)
