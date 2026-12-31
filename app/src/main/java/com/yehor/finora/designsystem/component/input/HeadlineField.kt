package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import com.yehor.finora.designsystem.theme.Dimens

/** A name as large as a title, in the middle of the page, on up to two lines: the field of a form about one thing. */
@Composable
fun HeadlineField(value: String, onValueChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onImeAction: (() -> Unit)? = null) = InlineTextField(
    value = value,
    onValueChange = onValueChange,
    hint = hint,
    modifier = modifier.fillMaxWidth(),
    singleLine = false,
    maxLines = 2,
    textStyle = MaterialTheme.typography.headlineMedium.copy(fontSize = Dimens.Input.HeadlineTextSize, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    onImeAction = onImeAction,
    inputTransformation = OneParagraph,
)

/** A name has no line breaks of its own, not even a pasted one. */
private val OneParagraph = InputTransformation {
    (length - 1 downTo 0).filter { charAt(it) == '\n' }.forEach { replace(it, it + 1, " ") }
}
