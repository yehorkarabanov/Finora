package com.yehor.finora.ui.operations

import com.yehor.finora.designsystem.component.button.RoundIconButton
import com.yehor.finora.designsystem.icon.AppIcons
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.yehor.finora.designsystem.component.button.PrimaryButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yehor.finora.R

// Shared pieces of the per-dimension filter sheets (categories, tags).

internal val FilterRowRadius = 20.dp

/** Show a search field once a list is longer than this. */
internal const val FILTER_SEARCH_THRESHOLD = 10

/** The sheet's closing action; filters apply immediately, so this only dismisses. */
@Composable
internal fun FilterSheetDone(onDone: () -> Unit) {
    PrimaryButton(
        text = stringResource(R.string.selector_done),
        onClick = onDone,
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
    )
}

@Composable
internal fun FilterSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        trailingIcon = if (value.isNotEmpty()) {
            { RoundIconButton(AppIcons.Close, stringResource(R.string.action_remove), { onValueChange("") }) }
        } else {
            null
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
