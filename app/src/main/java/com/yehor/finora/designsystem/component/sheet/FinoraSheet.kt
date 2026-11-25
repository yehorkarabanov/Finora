package com.yehor.finora.designsystem.component.sheet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yehor.finora.designsystem.theme.FinoraSpacing

internal val FinoraSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** The padded content column of [FinoraSheet]; the catalog draws it without the modal window. */
@Composable
internal fun FinoraSheetBody(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier
        .navigationBarsPadding()
        .padding(horizontal = FinoraSpacing.screen), content = content)
}

/** Obsidian bottom sheet: 28dp top corners, grab handle, 55% black scrim. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinoraSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = FinoraSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        FinoraSheetBody(content)
    }
}
