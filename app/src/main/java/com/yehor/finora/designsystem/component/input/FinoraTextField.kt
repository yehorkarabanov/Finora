package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import com.yehor.finora.designsystem.theme.FinoraShape
import com.yehor.finora.designsystem.theme.mark

/**
 * Boxed text field with a floating [label], for a field that stands on its own (a filter range, a name in a sheet).
 * [error] turns it red and is shown under it; [reserveErrorLine] keeps that line empty, so what follows never jumps. Inside a form row use [InlineTextField].
 */
@Composable
fun FinoraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    /** An example, shown while the field is focused and empty; [label] stays the field's name. */
    placeholder: String? = null,
    error: String? = null,
    reserveErrorLine: Boolean = false,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onImeAction: (() -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
) {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    TextField(
        state = rememberSyncedTextFieldState(value, onValueChange),
        modifier = if (error != null) modifier.semantics { error(error) } else modifier,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = when {
            error != null -> ({ Text(error) })
            // A space, not an empty text: that one is a pixel shorter on some densities.
            reserveErrorLine -> ({ Text(" ", Modifier.clearAndSetSemantics {}) })
            else -> null
        },
        isError = error != null,
        inputTransformation = inputTransformation,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = imeAction(onImeAction),
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.Default,
        shape = FinoraShape.lg,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container,
            cursorColor = MaterialTheme.mark,
            unfocusedContainerColor = container,
            errorContainerColor = container,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
}
