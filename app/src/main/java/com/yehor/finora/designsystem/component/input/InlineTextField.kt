package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.yehor.finora.designsystem.theme.mark

/**
 * Bare text field for a form row that already has its own icon, label and card: no box, no padding, [hint] while empty.
 * [inputTransformation] refuses input the owner would not take, e.g. [digitsOnly].
 */
@Composable
fun InlineTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onImeAction: (() -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val state = rememberSyncedTextFieldState(value, onValueChange)
    BasicTextField(
        state = state,
        modifier = modifier,
        inputTransformation = inputTransformation,
        textStyle = textStyle.copy(color = scheme.onSurface),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = imeAction(onImeAction),
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(maxHeightInLines = maxLines),
        cursorBrush = SolidColor(MaterialTheme.mark),
        decorator = { field ->
            // Centered text wraps its words, so both stand in the middle by themselves.
            val centered = textStyle.textAlign == TextAlign.Center
            Box(if (centered) Modifier.fillMaxWidth() else Modifier, if (centered) Alignment.TopCenter else Alignment.TopStart) {
                if (state.text.isEmpty()) Text(hint, style = textStyle, color = scheme.onSurfaceVariant)
                field()
            }
        },
    )
}
