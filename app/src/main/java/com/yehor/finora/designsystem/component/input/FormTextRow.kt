package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.icon.AppIcons
import com.yehor.finora.designsystem.nothing.receipt.LocalOnReceipt
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing
import com.yehor.finora.designsystem.theme.IconSize

/**
 * A card row with a leading [icon], a muted [label] and an inline text field; [notes] holds the
 * validation lines below the field. On a receipt the field is what the receipt is headed with: the picture and the line of
 * its [head], a pencil at the end, and the [label] only while it is empty.
 */
@Composable
fun FormTextRow(
    icon: @Composable () -> Unit,
    label: String?,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Sentences,
        imeAction = ImeAction.Done,
    ),
    trailing: (@Composable () -> Unit)? = null,
    head: FieldHead? = null,
    /** See [InlineTextField]. */
    inputTransformation: InputTransformation? = null,
    notes: @Composable ColumnScope.() -> Unit = {},
) {
    if (LocalOnReceipt.current) {
        PrintedField(label, head, modifier, trailing, notes) {
            InlineTextField(
                value = value,
                onValueChange = onValueChange,
                // There is no label: the empty field says what belongs in it.
                hint = label ?: hint,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = MaterialTheme.typography.titleMedium,
                keyboardOptions = keyboardOptions,
                inputTransformation = inputTransformation,
                modifier = it,
            )
        }
        return
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.md, vertical = FinoraSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            if (label != null) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            InlineTextField(
                value = value,
                onValueChange = onValueChange,
                hint = hint,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = textStyle,
                keyboardOptions = keyboardOptions,
                inputTransformation = inputTransformation,
                modifier = Modifier.fillMaxWidth().padding(top = FinoraSpacing.xs),
            )
            notes()
        }
        if (trailing != null) {
            Row(
                Modifier.countTargetAs(FinoraSize.badge),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) { trailing() }
        }
    }
}

/** What stands with the text at the head of a receipt: a round [icon] before it and a [line] under it, like "Every month". */
@Immutable
class FieldHead(val line: String, val icon: @Composable () -> Unit)

@Composable
private fun PrintedField(
    label: String?,
    head: FieldHead?,
    modifier: Modifier,
    trailing: (@Composable () -> Unit)?,
    notes: @Composable ColumnScope.() -> Unit,
    field: @Composable (Modifier) -> Unit,
) {
    val focus = remember { FocusRequester() }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = FinoraSize.touch)
            // The picture, the pencil and the room around the text belong to the field as well.
            .clickable(interactionSource = null, indication = null) { focus.requestFocus() },
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        head?.icon?.invoke()
        Column(Modifier.weight(1f)) {
            field(Modifier.fillMaxWidth().focusRequester(focus))
            if (head != null) Text(head.line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            notes()
        }
        trailing?.invoke()
        Icon(AppIcons.Edit, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(IconSize.Small))
    }
}
