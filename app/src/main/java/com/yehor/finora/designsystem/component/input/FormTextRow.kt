package com.yehor.finora.designsystem.component.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.yehor.finora.designsystem.component.layout.countTargetAs
import com.yehor.finora.designsystem.theme.FinoraSize
import com.yehor.finora.designsystem.theme.FinoraSpacing

/**
 * A card row with a leading [icon], a muted [label] and an inline text field; [notes] holds the
 * validation lines below the field.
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
    notes: @Composable ColumnScope.() -> Unit = {},
) {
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
